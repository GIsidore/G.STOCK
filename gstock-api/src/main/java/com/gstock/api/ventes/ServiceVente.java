package com.gstock.api.ventes;

import com.gstock.api.administration.securite.UtilisateurConnecte;
import com.gstock.api.commun.IdentiteCourante;
import com.gstock.api.commun.audit.JournalAuditService;
import com.gstock.api.commun.erreur.CodeErreur;
import com.gstock.api.commun.erreur.ExceptionMetier;
import com.gstock.api.commun.numerotation.ServiceNumerotation;
import com.gstock.api.commun.outbox.EvenementOutboxService;
import com.gstock.api.commun.validation.Decimales;
import com.gstock.api.stock.ServiceStock;
import com.gstock.api.stock.ServiceStock.EtatStock;
import com.gstock.api.ventes.dto.VenteValidationReponse;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * RG-VTE-002 et RG-STK-006 : la validation reserve le stock de chaque ligne, emet la facture
 * et ne sort pas le stock (la livraison le fera). Le verrou porte sur le stock, pas sur la vente :
 * deux ventes differentes portant sur la derniere piece ne peuvent pas toutes deux reussir.
 */
@Service
public class ServiceVente {

    private record Vente(UUID id, String statut, BigDecimal total, String nomClient) {
    }

    private record Ligne(UUID id, UUID produitId, UUID depotId, BigDecimal quantite) {
    }

    private final JdbcTemplate jdbc;
    private final ServiceStock stock;
    private final ServiceNumerotation numerotation;
    private final JournalAuditService audit;
    private final EvenementOutboxService outbox;

    public ServiceVente(JdbcTemplate jdbc, ServiceStock stock, ServiceNumerotation numerotation,
                        JournalAuditService audit, EvenementOutboxService outbox) {
        this.jdbc = jdbc;
        this.stock = stock;
        this.numerotation = numerotation;
        this.audit = audit;
        this.outbox = outbox;
    }

    @Transactional
    public VenteValidationReponse valider(UUID venteId) {
        UtilisateurConnecte utilisateur = IdentiteCourante.obtenir();
        Vente vente = jdbc.query("""
                SELECT id, statut, total, nom_client_copie FROM vente WHERE id = ? FOR UPDATE
                """, rs -> {
                    if (!rs.next()) {
                        throw ExceptionMetier.de(CodeErreur.RESSOURCE_INTROUVABLE);
                    }
                    return new Vente(UUID.fromString(rs.getString("id")), rs.getString("statut"),
                            rs.getBigDecimal("total"), rs.getString("nom_client_copie"));
                }, venteId);
        if (!"BROUILLON".equals(vente.statut())) {
            throw ExceptionMetier.de(CodeErreur.TRANSITION_INTERDITE);
        }
        List<Ligne> lignes = jdbc.query("""
                SELECT id, produit_id, depot_id, quantite_base FROM ligne_vente
                WHERE vente_id = ? ORDER BY id
                """, (rs, rangee) -> new Ligne(UUID.fromString(rs.getString("id")),
                UUID.fromString(rs.getString("produit_id")),
                UUID.fromString(rs.getString("depot_id")),
                rs.getBigDecimal("quantite_base")), venteId);
        if (lignes.isEmpty()) {
            throw ExceptionMetier.de(CodeErreur.TRANSITION_INTERDITE);
        }

        for (Ligne ligne : lignes) {
            reserver(ligne);
        }

        Instant maintenant = Instant.now();
        String numeroVente = numeroVenteLibre();
        int modifiees = jdbc.update("""
                UPDATE vente SET statut = 'VALIDEE', numero = ?, date_validation = NOW(), version = version + 1
                WHERE id = ? AND statut = 'BROUILLON'
                """, numeroVente, venteId);
        if (modifiees != 1) {
            throw ExceptionMetier.de(CodeErreur.TRANSITION_INTERDITE);
        }

        String numeroFacture = emettreFacture(vente, numeroVente);
        audit.enregistrer("VALIDATION_VENTE", "VENTE", venteId, "BROUILLON", "VALIDE",
                "Validation de la vente et reservation du stock");
        outbox.enregistrer("VENTE_VALIDEE",
                "{\"venteId\":\"" + venteId + "\",\"numero\":\"" + numeroVente
                        + "\",\"auteurId\":\"" + utilisateur.id() + "\"}");
        return new VenteValidationReponse(venteId, numeroVente, "VALIDEE", numeroFacture,
                Decimales.montant(vente.total()).toPlainString());
    }

    /** Un numéro déjà porté par une vente n'est jamais réattribué, même si le compteur repart à zéro. */
    private String numeroVenteLibre() {
        for (int tentative = 0; tentative < 20; tentative++) {
            String numero = numerotation.suivant("VTE");
            if (!Boolean.TRUE.equals(jdbc.queryForObject(
                    "SELECT EXISTS(SELECT 1 FROM vente WHERE numero = ?)", Boolean.class, numero))) {
                return numero;
            }
        }
        throw ExceptionMetier.de(CodeErreur.CONFLIT_DONNEES);
    }

    private void reserver(Ligne ligne) {
        String type = jdbc.queryForList("""
                SELECT type FROM produit WHERE id = ? AND actif
                """, String.class, ligne.produitId()).stream().findFirst()
                .orElseThrow(() -> ExceptionMetier.de(CodeErreur.PRODUIT_DESACTIVE));
        if (!"STOCKABLE".equals(type)) {
            throw Decimales.invalide("produitId", "Un produit SERVICE ne peut pas etre reserve.");
        }
        EtatStock etat = stock.verrouiller(ligne.produitId(), ligne.depotId());
        stock.verifierDisponible(etat, ligne.quantite());
        jdbc.update("""
                INSERT INTO reservation (id, stock_depot_id, ligne_vente_id, quantite, statut)
                VALUES (uuidv7(), ?, ?, ?, 'ACTIVE')
                """, etat.id(), ligne.id(), Decimales.quantite(ligne.quantite()));
        jdbc.update("""
                UPDATE stock_depot SET quantite_reservee = quantite_reservee + ?, version = version + 1
                WHERE id = ?
                """, Decimales.quantite(ligne.quantite()), etat.id());
        jdbc.update("""
                UPDATE ligne_vente SET cout_reference = ? WHERE id = ?
                """, etat.cump(), ligne.id());
    }

    /** RG-NUM-004 : un numéro de facture déjà émis n'est jamais réattribué. */
    private String numeroFactureLibre() {
        for (int tentative = 0; tentative < 20; tentative++) {
            String numero = numerotation.suivant("FAC");
            if (!Boolean.TRUE.equals(jdbc.queryForObject(
                    "SELECT EXISTS(SELECT 1 FROM facture WHERE numero = ?)", Boolean.class, numero))) {
                return numero;
            }
        }
        throw ExceptionMetier.de(CodeErreur.CONFLIT_DONNEES);
    }

    private String emettreFacture(Vente vente, String numeroVente) {
        String numero = numeroFactureLibre();
        String client = vente.nomClient() == null || vente.nomClient().isBlank()
                ? "Client non identifie"
                : vente.nomClient();
        jdbc.update("""
                INSERT INTO facture (id, numero, periode, type, vente_id, nom_client_copie, total)
                VALUES (uuidv7(), ?, ?, 'FACTURE', ?, ?, ?)
                """, numero, Instant.now().atZone(ZoneOffset.UTC).getYear(), vente.id(), client,
                Decimales.montant(vente.total()));
        return numero;
    }
}
