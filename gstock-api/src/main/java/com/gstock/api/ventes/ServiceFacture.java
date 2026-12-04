package com.gstock.api.ventes;

import com.gstock.api.commun.IdentiteCourante;
import com.gstock.api.commun.audit.JournalAuditService;
import com.gstock.api.commun.erreur.CodeErreur;
import com.gstock.api.commun.erreur.ExceptionMetier;
import com.gstock.api.ventes.dto.FactureImpressionReponse;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** RG-FAC-002 et RG-FAC-004 : contenu figé, original au premier tirage, duplicata ensuite. */
@Service
public class ServiceFacture {

    private static final String MENTION = "Document de gestion, non fiscal";

    private final JdbcTemplate jdbc;
    private final JournalAuditService audit;

    public ServiceFacture(JdbcTemplate jdbc, JournalAuditService audit) {
        this.jdbc = jdbc;
        this.audit = audit;
    }

    @Transactional
    public FactureImpressionReponse imprimer(String numero) {
        var facture = jdbc.query("""
                SELECT f.id, f.numero, f.type, f.nom_client_copie, f.total
                FROM facture f WHERE f.numero = ?
                """, rs -> {
                    if (!rs.next()) {
                        throw ExceptionMetier.de(CodeErreur.RESSOURCE_INTROUVABLE);
                    }
                    return new DonneesFacture(UUID.fromString(rs.getString("id")),
                            rs.getString("numero"), rs.getString("type"),
                            rs.getString("nom_client_copie"), rs.getBigDecimal("total"));
                }, numero);
        Long tirages = jdbc.queryForObject("""
                SELECT count(*) FROM journal_audit
                WHERE action = 'IMPRESSION_FACTURE' AND id_objet = ?
                """, Long.class, facture.id());
        boolean duplicata = tirages != null && tirages > 0;
        audit.enregistrer("IMPRESSION_FACTURE", "FACTURE", facture.id(), "",
                duplicata ? "DUPLICATA" : "ORIGINAL", "Tirage du document " + numero);
        return new FactureImpressionReponse(facture.numero(), facture.type(),
                facture.nomClient(), facture.total().toPlainString(), duplicata, MENTION);
    }

    private record DonneesFacture(UUID id, String numero, String type, String nomClient,
                                  java.math.BigDecimal total) {
    }
}
