package com.gstock.api.ventes;

import com.gstock.api.commun.erreur.CodeErreur;
import com.gstock.api.commun.erreur.ExceptionMetier;
import com.gstock.api.commun.validation.Decimales;
import com.gstock.api.ventes.dto.TrancheReponse;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** RG-PAI-006 et D-33 : le statut des tranches est calculé, jamais stocké. */
@Service
public class ServiceEcheancier {

    private record Tranche(UUID id, int rang, LocalDate echeance, BigDecimal montant) {
    }

    private final JdbcTemplate jdbc;

    public ServiceEcheancier(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Transactional(readOnly = true)
    public List<TrancheReponse> lire(UUID venteId) {
        List<Tranche> tranches = jdbc.query("""
                SELECT t.id, t.rang, t.date_echeance, t.montant
                FROM tranche t JOIN echeancier e ON e.id = t.echeancier_id
                WHERE e.vente_id = ? ORDER BY t.rang
                """, (rs, ligne) -> new Tranche(UUID.fromString(rs.getString("id")),
                rs.getInt("rang"), rs.getDate("date_echeance").toLocalDate(),
                rs.getBigDecimal("montant")), venteId);
        if (tranches.isEmpty()) {
            throw ExceptionMetier.de(CodeErreur.RESSOURCE_INTROUVABLE);
        }

        BigDecimal reduction = jdbc.queryForObject("""
                SELECT COALESCE(SUM(montant), 0) FROM ajustement_creance WHERE vente_id = ?
                """, BigDecimal.class, venteId);
        BigDecimal paye = jdbc.queryForObject("""
                SELECT COALESCE(SUM(montant), 0) FROM affectation_paiement WHERE vente_id = ?
                """, BigDecimal.class, venteId);

        // Les réductions de créance diminuent d'abord les dernières tranches (RG-PAI-006).
        BigDecimal[] ajustements = new BigDecimal[tranches.size()];
        BigDecimal restantReduction = reduction;
        for (int i = tranches.size() - 1; i >= 0 && restantReduction.signum() > 0; i--) {
            BigDecimal montant = tranches.get(i).montant();
            ajustements[i] = montant.min(restantReduction);
            restantReduction = Decimales.montant(restantReduction.subtract(ajustements[i]));
        }
        for (int i = 0; i < ajustements.length; i++) {
            if (ajustements[i] == null) {
                ajustements[i] = BigDecimal.ZERO;
            }
        }

        List<TrancheReponse> resultat = new ArrayList<>();
        for (int i = 0; i < tranches.size(); i++) {
            Tranche tranche = tranches.get(i);
            BigDecimal du = Decimales.montant(tranche.montant().subtract(ajustements[i]));
            BigDecimal verse = du.min(paye);
            paye = Decimales.montant(paye.subtract(verse));
            BigDecimal reste = Decimales.montant(du.subtract(verse));
            String statut = reste.signum() == 0 ? "PAYEE"
                    : verse.signum() == 0 && tranche.echeance().isBefore(LocalDate.now())
                            ? "EN_RETARD"
                            : verse.signum() == 0 ? "A_ECHOIR" : "PARTIELLEMENT_PAYEE";
            resultat.add(new TrancheReponse(tranche.id(), tranche.rang(),
                    tranche.echeance().toString(), tranche.montant().toPlainString(),
                    ajustements[i].toPlainString(), verse.toPlainString(), reste.toPlainString(), statut));
        }
        return resultat;
    }
}
