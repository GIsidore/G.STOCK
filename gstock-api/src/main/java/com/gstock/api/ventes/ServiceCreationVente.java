package com.gstock.api.ventes;

import com.gstock.api.administration.parametrage.ServiceParametre;
import com.gstock.api.administration.securite.UtilisateurConnecte;
import com.gstock.api.commun.IdentiteCourante;
import com.gstock.api.commun.audit.JournalAuditService;
import com.gstock.api.commun.autorisation.ServiceAutorisationSurPlace;
import com.gstock.api.commun.erreur.CodeErreur;
import com.gstock.api.commun.erreur.ExceptionMetier;
import com.gstock.api.commun.validation.Decimales;
import com.gstock.api.commun.validation.Documents;
import com.gstock.api.ventes.dto.VenteCreationRequete;
import com.gstock.api.ventes.dto.VenteCreationReponse;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** RG-VTE-006 : la remise est comparée au plafond du rôle ; au-delà, autorisation sur place. */
@Service
public class ServiceCreationVente {

    private static final UUID CATEGORIE_DETAIL = UUID.fromString("00000000-0000-7000-8000-000000000021");
    private static final Set<String> MODES = Set.of("COMPTANT", "ACOMPTE_PUIS_SOLDE", "CREDIT");

    private record LigneCalculee(UUID produit, UUID depot, BigDecimal quantite, BigDecimal prix,
                                 BigDecimal remise, BigDecimal net) {
    }

    private final JdbcTemplate jdbc;
    private final ServiceParametre parametres;
    private final ServiceAutorisationSurPlace autorisations;
    private final JournalAuditService audit;

    public ServiceCreationVente(JdbcTemplate jdbc, ServiceParametre parametres,
            ServiceAutorisationSurPlace autorisations, JournalAuditService audit) {
        this.jdbc = jdbc;
        this.parametres = parametres;
        this.autorisations = autorisations;
        this.audit = audit;
    }

    @Transactional
    public VenteCreationReponse creer(VenteCreationRequete requete) {
        Documents.exigerUuidV7(requete.id(), "id");
        if (Boolean.TRUE.equals(jdbc.queryForObject(
                "SELECT EXISTS(SELECT 1 FROM vente WHERE id = ?)", Boolean.class, requete.id()))) {
            throw ExceptionMetier.de(CodeErreur.CONFLIT_DONNEES);
        }
        UtilisateurConnecte auteur = IdentiteCourante.obtenir();
        String mode = requete.modeReglement() == null ? "" : requete.modeReglement().trim();
        if (!MODES.contains(mode)) {
            throw Decimales.invalide("modeReglement", "Mode de règlement inconnu.");
        }
        BigDecimal remiseGlobale = Decimales.lire(
                requete.remiseGlobale() == null ? "0" : requete.remiseGlobale(), "remiseGlobale", 2, false);
        List<LigneCalculee> lignes = calculerLignes(requete, remiseGlobale);
        BigDecimal total = Decimales.montant(lignes.stream()
                .map(LigneCalculee::net).reduce(BigDecimal.ZERO, BigDecimal::add));
        BigDecimal remiseTotale = Decimales.montant(remiseGlobale.add(lignes.stream()
                .map(LigneCalculee::remise).reduce(BigDecimal.ZERO, BigDecimal::add)));
        String nomClient = jdbc.query("""
                SELECT nom FROM client WHERE id = ?
                """, rs -> {
                    if (!rs.next()) {
                        throw ExceptionMetier.de(CodeErreur.CLIENT_REQUIS);
                    }
                    return rs.getString(1);
                }, requete.clientId());

        BigDecimal plafond = plafondRemise(auteur);
        if (remiseTotale.compareTo(plafond) > 0) {
            if (requete.autorisation() == null) {
                throw ExceptionMetier.avecDetails(CodeErreur.REMISE_AU_DELA_DU_PLAFOND,
                        Map.of("plafond", plafond.toPlainString(), "demande", remiseTotale.toPlainString()));
            }
            String valeurs = "id=" + requete.id() + ";clientId=" + requete.clientId()
                    + ";remise=" + remiseTotale.toPlainString() + ";total=" + total.toPlainString();
            autorisations.verifier(requete.autorisation(), "VENTE_CREER_REMISE", "VENTE",
                    requete.id(), "VENTE_AUTORISER_REMISE", valeurs);
        }

        try {
            jdbc.update("""
                    INSERT INTO vente (id, statut, mode_reglement, categorie_commerciale_id,
                                       total, remise_globale, client_id, nom_client_copie)
                    VALUES (?, 'BROUILLON', ?, ?, ?, ?, ?, ?)
                    """, requete.id(), mode, CATEGORIE_DETAIL, total, remiseGlobale,
                    requete.clientId(), nomClient);
        } catch (DuplicateKeyException e) {
            throw ExceptionMetier.de(CodeErreur.CONFLIT_DONNEES);
        }
        for (LigneCalculee ligne : lignes) {
            jdbc.update("""
                    INSERT INTO ligne_vente (id, vente_id, produit_id, depot_id, quantite_saisie,
                                             facteur_conversion, quantite_base, prix_initial,
                                             remise_appliquee, net)
                    VALUES (uuidv7(), ?, ?, ?, ?, 1, ?, ?, ?, ?)
                    """, requete.id(), ligne.produit(), ligne.depot(), ligne.quantite(),
                    ligne.quantite(), ligne.prix(), ligne.remise(), ligne.net());
        }
        audit.enregistrer("VENTE_CREEE", "VENTE", requete.id(), "",
                total.toPlainString(), "Création en brouillon" + (remiseTotale.signum() > 0
                        ? " avec remise de " + remiseTotale.toPlainString() : ""));
        return new VenteCreationReponse(requete.id(), "BROUILLON", total.toPlainString(),
                remiseTotale.toPlainString());
    }

    private List<LigneCalculee> calculerLignes(VenteCreationRequete requete, BigDecimal remiseGlobale) {
        List<LigneCalculee> lignes = new ArrayList<>();
        BigDecimal brut = BigDecimal.ZERO;
        for (VenteCreationRequete.Ligne ligne : requete.lignes()) {
            BigDecimal quantite = Decimales.lire(ligne.quantite(), "quantite", 3, true);
            BigDecimal prix = Decimales.lire(ligne.prixUnitaire(), "prixUnitaire", 2, false);
            BigDecimal remise = Decimales.lire(ligne.remise() == null ? "0" : ligne.remise(),
                    "remise", 2, false);
            BigDecimal net = Decimales.montant(prix.multiply(quantite).subtract(remise));
            if (net.signum() < 0) {
                throw Decimales.invalide("remise", "La remise dépasse le montant de la ligne.");
            }
            lignes.add(new LigneCalculee(ligne.produitId(), ligne.depotId(),
                    Decimales.quantite(quantite), prix, remise, net));
            brut = brut.add(net);
        }
        if (brut.signum() == 0 || remiseGlobale.compareTo(brut) > 0) {
            throw Decimales.invalide("remiseGlobale", "La remise globale dépasse le total de la vente.");
        }
        BigDecimal restant = remiseGlobale;
        for (int i = 0; i < lignes.size(); i++) {
            LigneCalculee ligne = lignes.get(i);
            BigDecimal part = i == lignes.size() - 1 ? restant
                    : Decimales.montant(remiseGlobale.multiply(ligne.net())
                            .divide(brut, 10, RoundingMode.HALF_UP));
            BigDecimal net = Decimales.montant(ligne.net().subtract(part));
            if (net.signum() < 0) {
                throw Decimales.invalide("remiseGlobale", "La remise globale dépasse le total de la vente.");
            }
            lignes.set(i, new LigneCalculee(ligne.produit(), ligne.depot(), ligne.quantite(),
                    ligne.prix(), Decimales.montant(ligne.remise().add(part)), net));
            restant = Decimales.montant(restant.subtract(part));
        }
        return lignes;
    }

    private BigDecimal plafondRemise(UtilisateurConnecte auteur) {
        List<UUID> roles = jdbc.queryForList("""
                SELECT role_id FROM utilisateur_role WHERE utilisateur_id = ?
                """, UUID.class, auteur.id());
        BigDecimal maximum = BigDecimal.ZERO;
        for (UUID role : roles) {
            String valeur = parametres.lire("REMISE_PLAFOND_PAR_ROLE", role.toString()).orElse("0");
            try {
                maximum = maximum.max(new BigDecimal(valeur.trim()));
            } catch (NumberFormatException ignored) {
                maximum = maximum.max(BigDecimal.ZERO);
            }
        }
        return Decimales.montant(maximum);
    }
}
