package com.gstock.api.impression;

import com.gstock.api.commun.audit.JournalAuditService;
import com.gstock.api.commun.erreur.CodeErreur;
import com.gstock.api.commun.erreur.ExceptionMetier;
import com.gstock.api.impression.dto.DocumentImpressionReponse;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * RG-FAC-004 : les bons de livraison et les retours ne sont pas des documents fiscaux.
 * Le premier tirage est l'original, les suivants sont des duplicatas, tous journalisés.
 */
@Service
public class ServiceImpression {

    private static final String MENTION = "Document de gestion, non fiscal";
    private static final String ACTION = "IMPRESSION_DOCUMENT";

    private final JdbcTemplate jdbc;
    private final JournalAuditService audit;

    public ServiceImpression(JdbcTemplate jdbc, JournalAuditService audit) {
        this.jdbc = jdbc;
        this.audit = audit;
    }

    @Transactional
    public DocumentImpressionReponse imprimerLivraison(String numero) {
        return imprimer("LIVRAISON", "livraison", numero);
    }

    @Transactional
    public DocumentImpressionReponse imprimerRetour(String numero) {
        return imprimer("RETOUR_CLIENT", "retour_client", numero);
    }

    private DocumentImpressionReponse imprimer(String type, String table, String numero) {
        UUID id = jdbc.query("SELECT id FROM " + table + " WHERE numero = ?", rs -> {
            if (!rs.next()) {
                throw ExceptionMetier.de(CodeErreur.RESSOURCE_INTROUVABLE);
            }
            return UUID.fromString(rs.getString(1));
        }, numero);
        Long tirages = jdbc.queryForObject("""
                SELECT count(*) FROM journal_audit WHERE action = ? AND id_objet = ?
                """, Long.class, ACTION, id);
        boolean duplicata = tirages != null && tirages > 0;
        audit.enregistrer(ACTION, type, id, "", duplicata ? "DUPLICATA" : "ORIGINAL",
                "Tirage du document " + numero);
        return new DocumentImpressionReponse(id, numero, type, duplicata, MENTION);
    }
}
