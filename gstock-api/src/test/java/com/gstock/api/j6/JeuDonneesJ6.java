package com.gstock.api.j6;

import com.gstock.api.j5.JeuDonneesJ5;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import tools.jackson.databind.ObjectMapper;

/** Fixtures J6 : toutes les données portent un identifiant unique et ne dépendent d'aucun autre test. */
public final class JeuDonneesJ6 {

    private static final String CATEGORIE_DETAIL = "00000000-0000-7000-8000-000000000021";
    private static final String CAISSE = "00000000-0000-7000-8000-000000000012";

    private JeuDonneesJ6() {
    }

    public static UUID nouvelId() {
        return JeuDonneesJ5.nouvelId();
    }

    public static String corps(ObjectMapper mapper, Object valeur) {
        return JeuDonneesJ5.corps(mapper, valeur);
    }

    public static UUID administrateur(JdbcTemplate jdbc) {
        return JeuDonneesJ5.administrateur(jdbc);
    }

    public static UUID depotPrincipal(JdbcTemplate jdbc) {
        return JeuDonneesJ5.depotPrincipal(jdbc);
    }

    public static UUID creerClient(JdbcTemplate jdbc, String plafond) {
        return JeuDonneesJ5.creerClient(jdbc, plafond);
    }

    public static UUID creerProduit(JdbcTemplate jdbc, String prix) {
        return JeuDonneesJ5.creerProduit(jdbc, prix);
    }

    public static UUID creerStock(JdbcTemplate jdbc, UUID produit, UUID depot, String quantite,
            String cout, UUID auteur) {
        return JeuDonneesJ5.creerStock(jdbc, produit, depot, quantite, cout, auteur);
    }

    public static UUID ouvrirSessionCaisse(JdbcTemplate jdbc, UUID responsable, String fond) {
        return JeuDonneesJ5.ouvrirSessionCaisse(jdbc, responsable, fond);
    }

    public static UUID creerCaisse(JdbcTemplate jdbc) {
        UUID id = nouvelId();
        jdbc.update("INSERT INTO caisse (id, code, nom) VALUES (?, ?, ?)",
                id, "J6-" + id.toString().substring(24), "Caisse J6");
        return id;
    }

    public static UUID ouvrirSession(JdbcTemplate jdbc, UUID caisse, UUID responsable, String fond) {
        UUID id = nouvelId();
        jdbc.update("""
                INSERT INTO session_caisse (id, caisse_id, responsable_id, fond_initial)
                VALUES (?, ?, ?, ?)
                """, id, caisse, responsable, new BigDecimal(fond));
        return id;
    }

    public static UUID creerUtilisateurAvecRole(JdbcTemplate jdbc, String role) {
        return JeuDonneesJ5.creerUtilisateurAvecRole(jdbc, role);
    }

    public record Ligne(UUID produit, UUID depot, String quantite, String net) {
    }

    /** Vente en brouilllon avec autant de lignes que nécessaire. */
    public static UUID creerVenteAvecLignes(JdbcTemplate jdbc, UUID client, String mode, String total,
            List<Ligne> lignes) {
        UUID vente = nouvelId();
        jdbc.update("""
                INSERT INTO vente (id, numero, statut, mode_reglement, categorie_commerciale_id,
                                   total, client_id, nom_client_copie)
                VALUES (?, ?, 'BROUILLON', ?, ?, ?, ?, 'Client J6')
                """, vente, "TEST-" + vente.toString().substring(24), mode,
                UUID.fromString(CATEGORIE_DETAIL), new BigDecimal(total), client);
        for (Ligne ligne : lignes) {
            BigDecimal quantite = new BigDecimal(ligne.quantite());
            jdbc.update("""
                    INSERT INTO ligne_vente (id, vente_id, produit_id, depot_id, quantite_saisie,
                                             facteur_conversion, quantite_base, prix_initial, net)
                    VALUES (?, ?, ?, ?, ?, 1, ?, ?, ?)
                    """, nouvelId(), vente, ligne.produit(), ligne.depot(), quantite, quantite,
                    new BigDecimal(ligne.net()), new BigDecimal(ligne.net()));
        }
        return vente;
    }

    public static UUID ligneVente(JdbcTemplate jdbc, UUID vente, UUID produit) {
        return jdbc.queryForObject("""
                SELECT id FROM ligne_vente WHERE vente_id = ? AND produit_id = ?
                """, UUID.class, vente, produit);
    }

    public static void marquerLivree(JdbcTemplate jdbc, UUID ligne, String quantite) {
        jdbc.update("""
                UPDATE ligne_vente SET quantite_livree = ?, statut_livraison = 'LIVREE' WHERE id = ?
                """, new BigDecimal(quantite), ligne);
    }

    /** Consomme une partie de la réservation ouverte, comme le ferait une livraison. */
    public static void consommerReservation(JdbcTemplate jdbc, UUID ligne, String quantite) {
        BigDecimal valeur = new BigDecimal(quantite);
        jdbc.update("""
                UPDATE stock_depot SET quantite_reservee = quantite_reservee - ?, version = version + 1
                WHERE id IN (SELECT stock_depot_id FROM reservation
                             WHERE ligne_vente_id = ? AND statut = 'ACTIVE')
                """, valeur, ligne);
        jdbc.update("""
                UPDATE reservation SET quantite_consommee = quantite_consommee + ?, statut = 'ACTIVE'
                WHERE ligne_vente_id = ? AND statut = 'ACTIVE'
                """, valeur, ligne);
    }

    public static UUID payerVente(JdbcTemplate jdbc, UUID vente, UUID client, String mode,
            String montant, UUID session, UUID auteur) {
        UUID paiement = nouvelId();
        BigDecimal valeur = new BigDecimal(montant);
        jdbc.update("""
                INSERT INTO paiement_client (id, client_id, mode_paiement_code, montant_recu,
                                             montant_impute, statut_verification, saisi_par, vente_id,
                                             session_caisse_id, reference_normalisee)
                VALUES (?, ?, ?, ?, ?, 'DECLARE', ?, ?, ?, ?)
                """, paiement, client, mode, valeur, valeur, auteur, vente, session,
                "J6-" + paiement.toString().substring(24));
        jdbc.update("""
                INSERT INTO affectation_paiement (id, paiement_id, vente_id, montant)
                VALUES (uuidv7(), ?, ?, ?)
                """, paiement, vente, valeur);
        if (session != null) {
            jdbc.update("""
                    INSERT INTO operation_caisse (id, session_caisse_id, type, montant, paiement_client_id)
                    VALUES (uuidv7(), ?, 'ENCAISSEMENT', ?, ?)
                    """, session, valeur, paiement);
        }
        return paiement;
    }

    public static UUID creerCreditAvance(JdbcTemplate jdbc, UUID client, UUID paiement, String montant) {
        UUID credit = nouvelId();
        BigDecimal valeur = new BigDecimal(montant);
        jdbc.update("""
                INSERT INTO credit_client (id, client_id, type, montant_initial, montant_restant, paiement_id)
                VALUES (?, ?, 'AVANCE', ?, ?, ?)
                """, credit, client, valeur, valeur, paiement);
        return credit;
    }

    public static UUID cloreSession(JdbcTemplate jdbc, UUID session, String montant) {
        BigDecimal valeur = new BigDecimal(montant);
        jdbc.update("""
                UPDATE session_caisse SET statut = 'CLOTUREE', cloturee_le = NOW(),
                                          montant_theorique = ?, montant_compte = ?, ecart = 0
                WHERE id = ?
                """, valeur, valeur, session);
        return session;
    }

    /** Valeur d'une ligne proportionnellement à la quantité retournée, arrondie au centime. */
    public static BigDecimal valeurProportionnelle(String net, String quantiteTotale, String retournee) {
        return new BigDecimal(net).multiply(new BigDecimal(retournee))
                .divide(new BigDecimal(quantiteTotale), 2, RoundingMode.HALF_UP);
    }
}
