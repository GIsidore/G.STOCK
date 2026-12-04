package com.gstock.api.rapports;

import com.gstock.api.administration.securite.UtilisateurConnecte;
import com.gstock.api.commun.IdentiteCourante;
import com.gstock.api.commun.audit.JournalAuditService;
import com.gstock.api.commun.erreur.CodeErreur;
import com.gstock.api.commun.erreur.ExceptionMetier;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * RG-REP-003 et RG-SEC-011 : un rapport ne sort que les données du périmètre de l'utilisateur.
 * Un Administrateur conserve une lecture globale ; les autres utilisateurs sont limités à leurs dépôts.
 * Chaque export est tracé dans le journal d'audit.
 */
@Service
public class ServiceRapport {

    private static final DateTimeFormatter DATE = DateTimeFormatter.ISO_LOCAL_DATE;

    private final JdbcTemplate jdbc;
    private final JournalAuditService audit;

    public ServiceRapport(JdbcTemplate jdbc, JournalAuditService audit) {
        this.jdbc = jdbc;
        this.audit = audit;
    }

    @Transactional
    public String exporterVentes(String format) {
        if (format == null || !"csv".equalsIgnoreCase(format.strip())) {
            throw ExceptionMetier.avecDetails(CodeErreur.VALIDATION_ECHEC,
                    java.util.Map.of("champs", List.of(
                            new com.gstock.api.commun.erreur.ChampInvalide("format", "Seul le format csv est disponible."))));
        }
        UtilisateurConnecte utilisateur = IdentiteCourante.obtenir();
        String sql = """
                SELECT v.numero, v.date_validation, v.nom_client_copie, d.code AS depot, v.total
                FROM vente v
                JOIN ligne_vente lv ON lv.vente_id = v.id
                JOIN depot d ON d.id = lv.depot_id
                WHERE v.statut = 'VALIDEE'
                """ + restriction(utilisateur)
                + " ORDER BY v.date_validation, v.numero, d.code";
        List<String> lignes = jdbc.query(sql, (rs, rangee) -> {
            Instant date = rs.getTimestamp("date_validation") == null
                    ? null : rs.getTimestamp("date_validation").toInstant();
            return String.join(";",
                    echapper(rs.getString("numero")),
                    date == null ? "" : DATE.format(date.atOffset(ZoneOffset.UTC)),
                    echapper(rs.getString("nom_client_copie")),
                    echapper(rs.getString("depot")),
                    rs.getBigDecimal("total").toPlainString());
        }, parametres(utilisateur));
        List<String> csv = new ArrayList<>();
        csv.add("numero;date;client;depot;total");
        csv.addAll(lignes);
        audit.enregistrer("EXPORT_RAPPORT", "RAPPORT", null, "", "csv;" + lignes.size() + " lignes",
                "Export du rapport des ventes au format csv");
        return String.join("\r\n", csv) + "\r\n";
    }

    private String restriction(UtilisateurConnecte utilisateur) {
        if (utilisateur.roles().contains("ADMINISTRATEUR")) {
            return "";
        }
        Set<UUID> depots = utilisateur.depots();
        if (depots.isEmpty()) {
            return " AND FALSE";
        }
        return " AND d.id IN (" + String.join(",", java.util.Collections.nCopies(depots.size(), "?")) + ")";
    }

    private Object[] parametres(UtilisateurConnecte utilisateur) {
        if (utilisateur.roles().contains("ADMINISTRATEUR")) {
            return new Object[0];
        }
        return utilisateur.depots().toArray();
    }

    private static String echapper(String valeur) {
        if (valeur == null) {
            return "";
        }
        return valeur.replace("\"", "\"\"").replace(";", " ").replace("\r", " ").replace("\n", " ");
    }
}
