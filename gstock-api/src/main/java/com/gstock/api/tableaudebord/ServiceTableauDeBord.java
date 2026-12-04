package com.gstock.api.tableaudebord;

import com.gstock.api.administration.securite.UtilisateurConnecte;
import com.gstock.api.tableaudebord.dto.GraphiquesTableauDeBord;
import com.gstock.api.tableaudebord.dto.PointGraphique;
import com.gstock.api.tableaudebord.dto.ResumeTableauDeBord;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** RG-SEC-002 et RG-SEC-003 : chaque indicateur est filtré par les droits et le périmètre du compte. */
@Service
@Transactional(readOnly = true)
public class ServiceTableauDeBord {

    private static final DateTimeFormatter FORMAT_JOUR =
            DateTimeFormatter.ofPattern("EEE d", Locale.FRENCH);

    private final JdbcTemplate jdbc;

    public ServiceTableauDeBord(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public ResumeTableauDeBord resume(UtilisateurConnecte utilisateur) {
        boolean voirVentes = a(utilisateur, "VENTE_CREER") || a(utilisateur, "RAPPORT_LIRE");
        boolean voirStock = a(utilisateur, "STOCK_LIRE");
        boolean voirFinance = a(utilisateur, "PAIEMENT_ENCAISSER") || a(utilisateur, "RAPPORT_LIRE");
        boolean voirVerification = a(utilisateur, "PAIEMENT_VERIFIER");
        boolean voirLivraisons = a(utilisateur, "LIVRAISON_GERER");
        Object[] depots = arguments(utilisateur.depots());

        return new ResumeTableauDeBord(
                voirVentes ? nombre(compter(ventes(utilisateur, "CURRENT_DATE"), depots)) : null,
                voirVentes ? nombre(compter(ventes(utilisateur, "date_trunc('month', CURRENT_DATE)"), depots)) : null,
                voirVentes ? montant(somme(chiffreAffaires(utilisateur), depots)) : null,
                voirStock ? montant(somme(valeurStock(utilisateur), depots)) : null,
                voirFinance ? montant(somme(creances(utilisateur), depots)) : null,
                voirVerification ? nombre(compter(paiementsAVerifier(utilisateur),
                        arguments(utilisateur.caisses()))) : null,
                voirLivraisons ? nombre(compter(livraisonsEnAttente(utilisateur), depots)) : null,
                voirStock ? nombre(compter(alertesStock(utilisateur), depots)) : null);
    }

    /** Séries des deux diagrammes du tableau de bord, avec les mêmes filtres que le résumé. */
    public GraphiquesTableauDeBord graphiques(UtilisateurConnecte utilisateur) {
        boolean voirVentes = a(utilisateur, "VENTE_CREER") || a(utilisateur, "RAPPORT_LIRE");
        boolean voirStock = a(utilisateur, "STOCK_LIRE");
        Object[] depots = arguments(utilisateur.depots());

        List<PointGraphique> ventesParJour = voirVentes
                ? jdbc.query("""
                        WITH jours AS (
                            SELECT generate_series(CURRENT_DATE - INTERVAL '6 days', CURRENT_DATE,
                                                   INTERVAL '1 day')::date AS jour
                        ), ventes AS (
                            SELECT v.date_validation::date AS jour, COUNT(*) AS nombre
                            FROM vente v
                            WHERE v.statut = 'VALIDEE'
                              AND v.date_validation >= CURRENT_DATE - INTERVAL '6 days'
                        """
                        + filtreDepotsVente(utilisateur) + """
                            GROUP BY v.date_validation::date
                        )
                        SELECT j.jour, COALESCE(v.nombre, 0) AS nombre
                        FROM jours j LEFT JOIN ventes v ON v.jour = j.jour
                        ORDER BY j.jour
                        """, (rs, i) -> new PointGraphique(
                                FORMAT_JOUR.format(rs.getObject("jour", LocalDate.class)),
                                Long.toString(rs.getLong("nombre"))), depots)
                : null;

        String filtreStock = utilisateur.depots().isEmpty() ? ""
                : " AND d.id IN (" + marqueurs(utilisateur.depots().size()) + ")";
        List<PointGraphique> stockParDepot = voirStock
                ? jdbc.query("""
                        SELECT d.nom, SUM(COALESCE(s.valeur_stock, 0)) AS valeur
                        FROM depot d LEFT JOIN stock_depot s ON s.depot_id = d.id
                        WHERE TRUE
                        """ + filtreStock + """
                        GROUP BY d.id, d.nom
                        HAVING SUM(COALESCE(s.valeur_stock, 0)) > 0
                        ORDER BY valeur DESC, d.nom
                        """, (rs, i) -> new PointGraphique(
                                rs.getString("nom"), montant(rs.getBigDecimal("valeur"))), depots)
                : null;

        return new GraphiquesTableauDeBord(ventesParJour, stockParDepot);
    }

    private String ventes(UtilisateurConnecte utilisateur, String periode) {
        return """
                SELECT COUNT(*) FROM vente v
                WHERE v.statut = 'VALIDEE' AND v.date_validation >= """ + periode
                + filtreDepotsVente(utilisateur);
    }

    private String chiffreAffaires(UtilisateurConnecte utilisateur) {
        return """
                SELECT COALESCE(SUM(v.total), 0) FROM vente v
                WHERE v.statut = 'VALIDEE'
                  AND v.date_validation >= date_trunc('month', CURRENT_DATE)
                """ + filtreDepotsVente(utilisateur);
    }

    private String valeurStock(UtilisateurConnecte utilisateur) {
        return "SELECT COALESCE(SUM(s.valeur_stock), 0) FROM stock_depot s WHERE TRUE"
                + (utilisateur.depots().isEmpty() ? ""
                : " AND s.depot_id IN (" + marqueurs(utilisateur.depots().size()) + ")");
    }

    private String creances(UtilisateurConnecte utilisateur) {
        return "SELECT COALESCE(SUM(c.montant_restant), 0) FROM credit_client c WHERE TRUE"
                + (utilisateur.depots().isEmpty() ? ""
                : """
                   AND EXISTS (
                       SELECT 1 FROM vente v JOIN ligne_vente l ON l.vente_id = v.id
                       WHERE v.client_id = c.client_id AND l.depot_id IN ("""
                        + marqueurs(utilisateur.depots().size()) + "))");
    }

    private String paiementsAVerifier(UtilisateurConnecte utilisateur) {
        return """
                SELECT COUNT(*) FROM paiement_client p
                WHERE p.statut_verification = 'DECLARE' AND p.mode_paiement_code <> 'ESPECES'
                """
                + (utilisateur.caisses().isEmpty() ? ""
                : """
                   AND EXISTS (
                       SELECT 1 FROM session_caisse sc
                       WHERE sc.id = p.session_caisse_id AND sc.caisse_id IN ("""
                        + marqueurs(utilisateur.caisses().size()) + "))");
    }

    private String livraisonsEnAttente(UtilisateurConnecte utilisateur) {
        return """
                SELECT COUNT(*) FROM ligne_vente l JOIN vente v ON v.id = l.vente_id
                WHERE v.statut = 'VALIDEE' AND l.quantite_livree < l.quantite_base
                  AND l.statut_livraison NOT IN ('ANNULEE', 'CLOTUREE', 'LIVREE')
                """
                + (utilisateur.depots().isEmpty() ? ""
                : " AND l.depot_id IN (" + marqueurs(utilisateur.depots().size()) + ")");
    }

    private String alertesStock(UtilisateurConnecte utilisateur) {
        return """
                SELECT COUNT(*) FROM stock_depot s
                WHERE s.quantite_physique - s.quantite_reservee
                      - s.quantite_en_controle - s.quantite_bloquee <= 0
                """
                + (utilisateur.depots().isEmpty() ? ""
                : " AND s.depot_id IN (" + marqueurs(utilisateur.depots().size()) + ")");
    }

    private String filtreDepotsVente(UtilisateurConnecte utilisateur) {
        if (utilisateur.depots().isEmpty()) {
            return "";
        }
        return " AND EXISTS (SELECT 1 FROM ligne_vente l WHERE l.vente_id = v.id AND l.depot_id IN ("
                + marqueurs(utilisateur.depots().size()) + "))";
    }

    private static Object[] arguments(Collection<?> valeurs) {
        return valeurs.stream().sorted().toArray();
    }

    private static String marqueurs(int nombre) {
        return IntStream.range(0, nombre).mapToObj(i -> "?").collect(Collectors.joining(", "));
    }

    private long compter(String sql, Object... arguments) {
        Long valeur = jdbc.queryForObject(sql, Long.class, arguments);
        return valeur == null ? 0L : valeur;
    }

    private BigDecimal somme(String sql, Object... arguments) {
        BigDecimal valeur = jdbc.queryForObject(sql, BigDecimal.class, arguments);
        return valeur == null ? BigDecimal.ZERO : valeur;
    }

    private static boolean a(UtilisateurConnecte utilisateur, String permission) {
        return utilisateur.permissions().contains(permission);
    }

    private static Integer nombre(long valeur) {
        return (int) Math.min(valeur, Integer.MAX_VALUE);
    }

    private static String montant(BigDecimal valeur) {
        return valeur.setScale(2, RoundingMode.HALF_UP).toPlainString();
    }
}
