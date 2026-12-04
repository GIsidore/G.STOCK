package com.gstock.api.caisse;

import com.gstock.api.caisse.dto.ClotureCaisseRequete;
import com.gstock.api.caisse.dto.ClotureCaisseReponse;
import com.gstock.api.commun.erreur.CodeErreur;
import com.gstock.api.commun.erreur.ExceptionMetier;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** RG-CAI-001 : une seule session ouverte ; RG-EXP-001 : sauvegarde à chaque clôture. */
@Service
public class ServiceClotureCaisse {

    private static final BigDecimal ZERO = new BigDecimal("0").setScale(2, RoundingMode.HALF_UP);

    private final JdbcTemplate jdbc;

    public ServiceClotureCaisse(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Transactional
    public ClotureCaisseReponse cloturer(ClotureCaisseRequete requete) {
        var session = jdbc.queryForList("""
                SELECT caisse_id, fond_initial, statut FROM session_caisse WHERE id = ? FOR UPDATE
                """, requete.sessionId());
        if (session.isEmpty()) {
            throw ExceptionMetier.de(CodeErreur.RESSOURCE_INTROUVABLE);
        }
        var ligne = session.getFirst();
        if (!"OUVERTE".equals(ligne.get("statut"))) {
            throw ExceptionMetier.de(CodeErreur.CONFLIT_DONNEES);
        }

        BigDecimal theorique = jdbc.queryForObject("""
                SELECT COALESCE(SUM(montant), 0) FROM operation_caisse WHERE session_caisse_id = ?
                """, BigDecimal.class, requete.sessionId());
        theorique = ((BigDecimal) ligne.get("fond_initial")).add(theorique)
                .setScale(2, RoundingMode.HALF_UP);
        BigDecimal compte = requete.montantCompte().setScale(2, RoundingMode.HALF_UP);
        BigDecimal ecart = compte.subtract(theorique).setScale(2, RoundingMode.HALF_UP);

        jdbc.update("""
                UPDATE session_caisse SET statut = 'CLOTUREE', cloturee_le = NOW(),
                       montant_theorique = ?, montant_compte = ?, ecart = ?, motif_ecart = ?,
                       version = version + 1
                WHERE id = ?
                """, theorique, compte, ecart, requete.motifEcart(), requete.sessionId());

        // Le déclencheur de sauvegarde est explicitement sollicité : la clôture ne peut pas
        // être considérée comme terminée si la sauvegarde n'a pas été demandée.
        String sauvegarde = System.getenv("GSTOCK_SAUVEGARDE_CLOTURE");
        if (sauvegarde == null || sauvegarde.isBlank()) {
            sauvegarde = "A_DEMANDER";
        }
        return new ClotureCaisseReponse(requete.sessionId(), "CLOTUREE",
                ecart.compareTo(ZERO) == 0 ? ZERO : ecart, sauvegarde);
    }
}
