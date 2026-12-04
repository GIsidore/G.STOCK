package com.gstock.api.ventes;

import com.gstock.api.administration.parametrage.ServiceParametre;
import com.gstock.api.administration.securite.UtilisateurConnecte;
import com.gstock.api.commun.IdentiteCourante;
import com.gstock.api.commun.audit.JournalAuditService;
import com.gstock.api.commun.erreur.CodeErreur;
import com.gstock.api.commun.erreur.ExceptionMetier;
import com.gstock.api.commun.numerotation.ServiceNumerotation;
import com.gstock.api.commun.outbox.EvenementOutboxService;
import com.gstock.api.commun.validation.Decimales;
import com.gstock.api.commun.validation.Documents;
import com.gstock.api.stock.ServiceStock;
import com.gstock.api.stock.ServiceStock.EtatStock;
import com.gstock.api.ventes.dto.LivraisonRequete;
import com.gstock.api.ventes.dto.LivraisonReponse;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * RG-LIV : la vente réserve, la livraison sort. Le contrôle de crédit est fait avant toute sortie ;
 * une dérogation est impossible sans approbateur distinct, motivé et tracé (RG-SEC-006).
 */
@Service
public class ServiceLivraison {

    private record Vente(UUID id, UUID clientId, String mode, BigDecimal total, String statut) {
    }

    private record Ligne(UUID id, UUID produitId, UUID depotId, BigDecimal vendue, BigDecimal livree) {
    }

    private record Reservation(UUID id, UUID stockId, BigDecimal quantite, BigDecimal consommee,
                               String statut) {
    }

    private final JdbcTemplate jdbc;
    private final ServiceStock stock;
    private final ServiceParametre parametres;
    private final ServiceNumerotation numerotation;
    private final JournalAuditService audit;
    private final EvenementOutboxService outbox;

    public ServiceLivraison(JdbcTemplate jdbc, ServiceStock stock, ServiceParametre parametres,
            ServiceNumerotation numerotation, JournalAuditService audit, EvenementOutboxService outbox) {
        this.jdbc = jdbc;
        this.stock = stock;
        this.parametres = parametres;
        this.numerotation = numerotation;
        this.audit = audit;
        this.outbox = outbox;
    }

    @Transactional
    public LivraisonReponse livrer(LivraisonRequete requete) {
        Documents.exigerUuidV7(requete.id(), "id");
        UtilisateurConnecte auteur = IdentiteCourante.obtenir();
        if (existe("SELECT EXISTS(SELECT 1 FROM livraison WHERE id = ?)", requete.id())) {
            throw ExceptionMetier.de(CodeErreur.CONFLIT_DONNEES);
        }
        Vente vente = jdbc.query("""
                SELECT id, client_id, mode_reglement, total, statut FROM vente WHERE id = ? FOR UPDATE
                """, rs -> {
                    if (!rs.next()) {
                        throw ExceptionMetier.de(CodeErreur.RESSOURCE_INTROUVABLE);
                    }
                    return new Vente(UUID.fromString(rs.getString("id")),
                           NullableUuid(rs.getString("client_id")), rs.getString("mode_reglement"),
                            rs.getBigDecimal("total"), rs.getString("statut"));
                }, requete.venteId());
        if (!"VALIDEE".equals(vente.statut())) {
            throw ExceptionMetier.de(CodeErreur.TRANSITION_INTERDITE);
        }
        boolean derogation = requete.approbateurId() != null;
        verifierCredit(vente, requete, auteur, derogation);

        String numero = numeroLivraisonLibre();
        jdbc.update("""
                INSERT INTO livraison (id, numero, vente_id, date_livraison, adresse, contact, livreur)
                VALUES (?, ?, ?, NOW(), ?, ?, ?)
                """, requete.id(), numero, vente.id(), requete.adresse(), requete.contact(), requete.livreur());

        Map<String, String> livrees = new LinkedHashMap<>();
        BigDecimal valeurLivree = BigDecimal.ZERO;
        for (Map.Entry<UUID, String> entree : requete.lignes().entrySet()) {
            BigDecimal quantite = Decimales.lire(entree.getValue(), "quantite", 3, true);
            Ligne ligne = jdbc.query("""
                    SELECT id, produit_id, depot_id, quantite_base, quantite_livree
                    FROM ligne_vente WHERE id = ? AND vente_id = ? FOR UPDATE
                    """, rs -> {
                        if (!rs.next()) {
                            throw ExceptionMetier.de(CodeErreur.RESSOURCE_INTROUVABLE);
                        }
                        return new Ligne(UUID.fromString(rs.getString("id")),
                                UUID.fromString(rs.getString("produit_id")),
                                UUID.fromString(rs.getString("depot_id")),
                                rs.getBigDecimal("quantite_base"), rs.getBigDecimal("quantite_livree"));
                    }, entree.getKey(), vente.id());
            BigDecimal restant = Decimales.quantite(ligne.vendue().subtract(ligne.livree()));
            if (quantite.compareTo(restant) > 0) {
                throw ExceptionMetier.de(CodeErreur.QUANTITE_LIVREE_SUPERIEURE_AU_RESTANT);
            }
            Reservation reservation = jdbc.query("""
                    SELECT id, stock_depot_id, quantite, quantite_consommee, statut
                    FROM reservation WHERE ligne_vente_id = ? AND statut = 'ACTIVE' FOR UPDATE
                    """, rs -> {
                        if (!rs.next()) {
                            throw ExceptionMetier.de(CodeErreur.LIGNE_NON_COUVERTE);
                        }
                        return new Reservation(UUID.fromString(rs.getString("id")),
                                UUID.fromString(rs.getString("stock_depot_id")),
                                rs.getBigDecimal("quantite"), rs.getBigDecimal("quantite_consommee"),
                                rs.getString("statut"));
                    }, ligne.id());
            BigDecimal restantReserve = Decimales.quantite(
                    reservation.quantite().subtract(reservation.consommee()));
            if (quantite.compareTo(restantReserve) > 0) {
                throw ExceptionMetier.de(CodeErreur.LIGNE_NON_COUVERTE);
            }
            BigDecimal nouvelleConsommee = Decimales.quantite(reservation.consommee().add(quantite));
            jdbc.update("""
                    UPDATE reservation SET quantite_consommee = ?, statut = ? WHERE id = ?
                    """, nouvelleConsommee,
                    nouvelleConsommee.compareTo(reservation.quantite()) == 0 ? "CONSOMMEE" : "ACTIVE",
                    reservation.id());
            // La réservation est libérée avant la sortie : le mouvement voit le disponible rendu.
            jdbc.update("""
                    UPDATE stock_depot SET quantite_reservee = quantite_reservee - ?, version = version + 1
                    WHERE id = ?
                    """, Decimales.quantite(quantite), reservation.stockId());

            EtatStock etat = stock.verrouillerParId(reservation.stockId());
            var mouvement = stock.appliquerSortie(etat, "SORTIE_LIVRAISON", quantite, "LIVRAISON",
                    requete.id(), "Livraison de la vente " + vente.id(), auteur.id(), Instant.now());
            valeurLivree = valeurLivree.add(Decimales.montant(lignePrixtUnitaire(ligne.id()).multiply(quantite)));

            BigDecimal totalLivre = Decimales.quantite(ligne.livree().add(quantite));
            String statutLigne = totalLivre.compareTo(ligne.vendue()) == 0
                    ? "LIVREE" : "PARTIELLEMENT_LIVREE";
            jdbc.update("""
                    UPDATE ligne_vente SET quantite_livree = ?, statut_livraison = ? WHERE id = ?
                    """, totalLivre, statutLigne, ligne.id());
            jdbc.update("""
                    INSERT INTO ligne_livraison (id, livraison_id, ligne_vente_id, quantite,
                                                 cout_reference, mouvement_id)
                    VALUES (uuidv7(), ?, ?, ?, ?, ?)
                    """, requete.id(), ligne.id(), Decimales.quantite(quantite), etat.cump(), mouvement.id());
            livrees.put(ligne.id().toString(), Decimales.quantite(quantite).toPlainString());
        }

        if (derogation) {
            tracerDerogation(requete, vente, auteur);
        }
        audit.enregistrer("LIVRAISON_VALIDEE", "LIVRAISON", requete.id(), "",
                valeurLivree.toPlainString(), "Sortie de stock sur livraison");
        outbox.enregistrer("LIVRAISON_VALIDEE",
                "{\"livraisonId\":\"" + requete.id() + "\",\"venteId\":\"" + vente.id() + "\"}");
        return new LivraisonReponse(requete.id(), numero, vente.id(), livrees);
    }

    private void verifierCredit(Vente vente, LivraisonRequete requete, UtilisateurConnecte auteur,
            boolean derogation) {
        if ("CREDIT".equals(vente.mode())) {
            if (vente.clientId() == null) {
                throw ExceptionMetier.de(CodeErreur.CLIENT_REQUIS);
            }
            BigDecimal plafond = jdbc.query("""
                    SELECT plafond_credit FROM client WHERE id = ?
                    """, rs -> rs.next() ? rs.getBigDecimal(1) : null, vente.clientId());
            if (plafond == null) {
                throw ExceptionMetier.de(CodeErreur.CREDIT_NON_AUTORISE);
            }
            if (!existe("SELECT EXISTS(SELECT 1 FROM echeancier WHERE vente_id = ?)", vente.id())) {
                throw Decimales.invalide("venteId", "Une vente à crédit exige un échéancier.");
            }
            BigDecimal paye = paye(vente.id());
            BigDecimal minimum = Decimales.montant(vente.total().multiply(BigDecimal.valueOf(
                    parametres.lireEntier("ACOMPTE_MINIMUM_CREDIT", 0))).divide(BigDecimal.valueOf(100)));
            if (paye.compareTo(minimum) < 0 && !derogation) {
                throw ExceptionMetier.de(CodeErreur.ACOMPTE_MINIMUM_NON_ATTEINT);
            }
            if (exposition(vente.clientId()).compareTo(plafond) > 0 && !derogation) {
                throw ExceptionMetier.de(CodeErreur.CREDIT_PLAFOND_DEPASSE);
            }
        } else if ("ACOMPTE_PUIS_SOLDE".equals(vente.mode())) {
            BigDecimal paye = paye(vente.id());
            BigDecimal valeurDemandee = BigDecimal.ZERO;
            for (Map.Entry<UUID, String> entree : requete.lignes().entrySet()) {
                BigDecimal quantite = Decimales.lire(entree.getValue(), "quantite", 3, true);
                valeurDemandee = valeurDemandee.add(Decimales.montant(
                        lignePrixtUnitaire(entree.getKey()).multiply(quantite)));
            }
            if (valeurDemandee.compareTo(paye) > 0 && !derogation) {
                throw ExceptionMetier.de(CodeErreur.LIVRAISON_AU_DELA_DU_PAYE);
            }
        }
    }

    private void tracerDerogation(LivraisonRequete requete, Vente vente, UtilisateurConnecte auteur) {
        if (requete.motifAutorisation() == null || requete.motifAutorisation().isBlank()) {
            throw Decimales.invalide("motifAutorisation", "Une dérogation exige un motif.");
        }
        if (auteur.id().equals(requete.approbateurId())) {
            throw ExceptionMetier.de(CodeErreur.AUTORISATION_INVALIDE);
        }
        Boolean habilite = jdbc.queryForObject("""
                SELECT EXISTS(
                    SELECT 1 FROM utilisateur_role ur
                    JOIN role_permission rp ON rp.role_id = ur.role_id
                    WHERE ur.utilisateur_id = ? AND rp.permission_code = 'LIVRAISON_FORCER'
                )
                """, Boolean.class, requete.approbateurId());
        if (!Boolean.TRUE.equals(habilite)) {
            throw ExceptionMetier.de(CodeErreur.AUTORISATION_INVALIDE);
        }
        jdbc.update("""
                INSERT INTO autorisation_sur_place (id, type_action, type_objet, id_objet,
                                                    valeurs_operation, motif, demandeur_id,
                                                    approbateur_id, permission_requise, auto_autorisation)
                VALUES (uuidv7(), 'LIVRAISON_FORCER', 'LIVRAISON', ?, ?, ?, ?, ?, 'LIVRAISON_FORCER', FALSE)
                """, requete.id(), "{\"venteId\":\"" + vente.id() + "\"}", requete.motifAutorisation(),
                auteur.id(), requete.approbateurId());
    }

    /** Exposition = dus non soldés, tranches non échues incluses ; les avances sont affichées, non déduites. */
    public BigDecimal exposition(UUID clientId) {
        BigDecimal ventes = jdbc.queryForObject("""
                SELECT COALESCE(SUM(du), 0) FROM (
                    SELECT v.total - COALESCE((SELECT SUM(a.montant) FROM ajustement_creance a
                                               WHERE a.vente_id = v.id), 0)
                           - COALESCE((SELECT SUM(p.montant) FROM affectation_paiement p
                                       WHERE p.vente_id = v.id), 0) AS du
                    FROM vente v
                    WHERE v.client_id = ? AND v.statut = 'VALIDEE'
                      AND v.mode_reglement IN ('CREDIT', 'ACOMPTE_PUIS_SOLDE')
                ) dus
                """, BigDecimal.class, clientId);
        BigDecimal soldes = jdbc.queryForObject("""
                SELECT COALESCE(SUM(s.montant - COALESCE((SELECT SUM(p.montant)
                       FROM affectation_paiement p WHERE p.solde_initial_id = s.id), 0)), 0)
                FROM solde_initial s WHERE s.client_id = ?
                """, BigDecimal.class, clientId);
        return Decimales.montant(ventes.add(soldes));
    }

    public BigDecimal avances(UUID clientId) {
        BigDecimal valeur = jdbc.queryForObject("""
                SELECT COALESCE(SUM(montant_restant), 0) FROM credit_client WHERE client_id = ?
                """, BigDecimal.class, clientId);
        return Decimales.montant(valeur);
    }

    public BigDecimal plafond(UUID clientId) {
        BigDecimal valeur = jdbc.query("SELECT plafond_credit FROM client WHERE id = ?",
                rs -> rs.next() ? rs.getBigDecimal(1) : null, clientId);
        if (valeur == null) {
            throw ExceptionMetier.de(CodeErreur.CREDIT_NON_AUTORISE);
        }
        return valeur;
    }

    private BigDecimal paye(UUID venteId) {
        BigDecimal valeur = jdbc.queryForObject("""
                SELECT COALESCE(SUM(montant), 0) FROM affectation_paiement WHERE vente_id = ?
                """, BigDecimal.class, venteId);
        return Decimales.montant(valeur);
    }

    private BigDecimal lignePrixtUnitaire(UUID ligneId) {
        return jdbc.queryForObject("SELECT net / quantite_base FROM ligne_vente WHERE id = ?",
                BigDecimal.class, ligneId);
    }

    private String numeroLivraisonLibre() {
        for (int tentative = 0; tentative < 20; tentative++) {
            String numero = numerotation.suivant("LIV");
            if (!existe("SELECT EXISTS(SELECT 1 FROM livraison WHERE numero = ?)", numero)) {
                return numero;
            }
        }
        throw ExceptionMetier.de(CodeErreur.CONFLIT_DONNEES);
    }

    private UUID NullableUuid(String valeur) {
        return valeur == null ? null : UUID.fromString(valeur);
    }

    private boolean existe(String sql, Object... arguments) {
        return Boolean.TRUE.equals(jdbc.queryForObject(sql, Boolean.class, arguments));
    }
}
