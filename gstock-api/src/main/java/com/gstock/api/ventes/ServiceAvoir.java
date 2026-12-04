package com.gstock.api.ventes;

import com.gstock.api.commun.audit.JournalAuditService;
import com.gstock.api.commun.erreur.CodeErreur;
import com.gstock.api.commun.erreur.ExceptionMetier;
import com.gstock.api.commun.numerotation.ServiceNumerotation;
import com.gstock.api.commun.validation.Decimales;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** RG-FAC-003 : un avoir est un document distinct, numéroté AVR et lié à la facture d'origine. */
@Service
public class ServiceAvoir {

    public record Avoir(UUID id, String numero) {
    }

    private final JdbcTemplate jdbc;
    private final ServiceNumerotation numerotation;
    private final JournalAuditService audit;

    public ServiceAvoir(JdbcTemplate jdbc, ServiceNumerotation numerotation, JournalAuditService audit) {
        this.jdbc = jdbc;
        this.numerotation = numerotation;
        this.audit = audit;
    }

    @Transactional
    public Avoir emettre(UUID venteId, BigDecimal montant) {
        BigDecimal valeur = Decimales.montant(montant);
        if (valeur.signum() <= 0) {
            throw ExceptionMetier.de(CodeErreur.VALIDATION_ECHEC);
        }
        var facture = jdbc.query("""
                SELECT id, total, nom_client_copie FROM facture
                WHERE vente_id = ? AND type = 'FACTURE'
                """, rs -> {
                    if (!rs.next()) {
                        throw ExceptionMetier.de(CodeErreur.RESSOURCE_INTROUVABLE);
                    }
                    return new Original(UUID.fromString(rs.getString("id")), rs.getBigDecimal("total"),
                            rs.getString("nom_client_copie"));
                }, venteId);
        BigDecimal deja = jdbc.queryForObject("""
                SELECT COALESCE(SUM(total), 0) FROM facture
                WHERE facture_origine_id = ? AND type = 'AVOIR'
                """, BigDecimal.class, facture.id());
        if (deja.add(valeur).compareTo(facture.total()) > 0) {
            throw ExceptionMetier.de(CodeErreur.AVOIR_SUPERIEUR_A_LA_FACTURE);
        }
        String numero = numeroLibre();
        UUID id = jdbc.queryForObject("SELECT uuidv7()", UUID.class);
        jdbc.update("""
                INSERT INTO facture (id, numero, periode, type, vente_id, facture_origine_id,
                                     nom_client_copie, total)
                VALUES (?, ?, ?, 'AVOIR', ?, ?, ?, ?)
                """, id, numero, Instant.now().atZone(ZoneOffset.UTC).getYear(), venteId, facture.id(),
                facture.nomClient(), valeur);
        audit.enregistrer("AVOIR_EMIS", "FACTURE", id, facture.id().toString(),
                valeur.toPlainString(), "Avoir lie a la facture d'origine");
        return new Avoir(id, numero);
    }

    private String numeroLibre() {
        for (int tentative = 0; tentative < 20; tentative++) {
            String numero = numerotation.suivant("AVR");
            if (!Boolean.TRUE.equals(jdbc.queryForObject(
                    "SELECT EXISTS(SELECT 1 FROM facture WHERE numero = ?)", Boolean.class, numero))) {
                return numero;
            }
        }
        throw ExceptionMetier.de(CodeErreur.CONFLIT_DONNEES);
    }

    private record Original(UUID id, BigDecimal total, String nomClient) {
    }
}
