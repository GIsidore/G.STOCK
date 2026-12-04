package com.gstock.api.stock;

import com.gstock.api.administration.securite.UtilisateurConnecte;
import com.gstock.api.commun.IdentiteCourante;
import com.gstock.api.commun.audit.JournalAuditService;
import com.gstock.api.commun.erreur.CodeErreur;
import com.gstock.api.commun.erreur.ExceptionMetier;
import com.gstock.api.commun.validation.Decimales;
import com.gstock.api.stock.ServiceStock.EtatStock;
import com.gstock.api.stock.dto.DesaffectationRequete;
import com.gstock.api.stock.dto.DesaffectationReponse;
import java.math.BigDecimal;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** RG-STK-014 : une réservation couverte est réduite avant tout mouvement qui découvre la ligne. */
@Service
public class ServiceDesaffectation {

    private record Reservation(UUID id, UUID stockId, UUID ligneId, BigDecimal quantite,
                               BigDecimal consommee) {
    }

    private final JdbcTemplate jdbc;
    private final ServiceStock stock;
    private final JournalAuditService audit;

    public ServiceDesaffectation(JdbcTemplate jdbc, ServiceStock stock, JournalAuditService audit) {
        this.jdbc = jdbc;
        this.stock = stock;
        this.audit = audit;
    }

    @Transactional
    public DesaffectationReponse desaffecter(UUID reservationId, DesaffectationRequete requete) {
        UtilisateurConnecte auteur = IdentiteCourante.obtenir();
        BigDecimal quantite = Decimales.lire(requete.quantite(), "quantite", 3, true);
        Reservation reservation = jdbc.query("""
                SELECT id, stock_depot_id, ligne_vente_id, quantite, quantite_consommee
                FROM reservation WHERE id = ? FOR UPDATE
                """, rs -> {
                    if (!rs.next()) {
                        throw ExceptionMetier.de(CodeErreur.RESSOURCE_INTROUVABLE);
                    }
                    return new Reservation(UUID.fromString(rs.getString("id")),
                            UUID.fromString(rs.getString("stock_depot_id")),
                            UUID.fromString(rs.getString("ligne_vente_id")),
                            rs.getBigDecimal("quantite"), rs.getBigDecimal("quantite_consommee"));
                }, reservationId);
        String statut = jdbc.queryForObject(
                "SELECT statut FROM reservation WHERE id = ?", String.class, reservationId);
        if (!"ACTIVE".equals(statut)) {
            throw ExceptionMetier.de(CodeErreur.RESERVATION_NON_ACTIVE);
        }
        BigDecimal restant = Decimales.quantite(reservation.quantite().subtract(reservation.consommee()));
        if (quantite.compareTo(restant) > 0) {
            throw ExceptionMetier.de(CodeErreur.QUANTITE_LIVREE_SUPERIEURE_AU_RESTANT);
        }

        jdbc.update("UPDATE reservation SET quantite = ? WHERE id = ?",
                Decimales.quantite(restant.subtract(quantite)), reservationId);
        EtatStock etat = stock.verrouillerParId(reservation.stockId());
        jdbc.update("""
                UPDATE stock_depot SET quantite_reservee = quantite_reservee - ?, version = version + 1
                WHERE id = ?
                """, Decimales.quantite(quantite), etat.id());
        jdbc.update("""
                INSERT INTO desaffectation_reservation
                    (id, reservation_id, quantite, motif, auteur_id)
                VALUES (uuidv7(), ?, ?, ?, ?)
                """, reservationId, Decimales.quantite(quantite), requete.motif(), auteur.id());

        String statutLigne = "A_APPROVISIONNER";
        jdbc.update("UPDATE ligne_vente SET statut_livraison = ? WHERE id = ?",
                statutLigne, reservation.ligneId());
        audit.enregistrer("DESAFFECTATION_RESERVATION", "RESERVATION", reservationId,
                restant.toPlainString(), Decimales.quantite(restant.subtract(quantite)).toPlainString(),
                requete.motif());
        return new DesaffectationReponse(reservationId.toString(),
                Decimales.quantite(quantite).toPlainString(),
                Decimales.quantite(restant.subtract(quantite)).toPlainString(), statutLigne);
    }
}
