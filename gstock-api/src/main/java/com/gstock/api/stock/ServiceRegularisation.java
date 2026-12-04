package com.gstock.api.stock;

import com.gstock.api.administration.securite.UtilisateurConnecte;
import com.gstock.api.commun.IdentiteCourante;
import com.gstock.api.commun.audit.JournalAuditService;
import com.gstock.api.commun.erreur.CodeErreur;
import com.gstock.api.commun.erreur.ExceptionMetier;
import com.gstock.api.commun.validation.Decimales;
import com.gstock.api.stock.ServiceStock.EtatStock;
import com.gstock.api.stock.dto.RegularisationRequete;
import com.gstock.api.stock.dto.RegularisationReponse;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * RG-STK-004 : le bien est physiquement present mais le systeme indique zero. Le demandeur declare
 * la cause, un approbateur distinct autorise sur place, la correction et la sortie sont atomiques.
 */
@Service
public class ServiceRegularisation {

    private final JdbcTemplate jdbc;
    private final ServiceStock stock;
    private final JournalAuditService audit;

    public ServiceRegularisation(JdbcTemplate jdbc, ServiceStock stock, JournalAuditService audit) {
        this.jdbc = jdbc;
        this.stock = stock;
        this.audit = audit;
    }

    @Transactional
    public RegularisationReponse corrigerEtSortir(RegularisationRequete requete) {
        UtilisateurConnecte demandeur = IdentiteCourante.obtenir();
        if (demandeur.id().equals(requete.approbateurId())) {
            throw ExceptionMetier.de(CodeErreur.AUTORISATION_INVALIDE);
        }
        Boolean approbateurHabilite = jdbc.queryForObject("""
                SELECT EXISTS(
                    SELECT 1 FROM utilisateur_role ur
                    JOIN role_permission rp ON rp.role_id = ur.role_id
                    WHERE ur.utilisateur_id = ? AND rp.permission_code = 'STOCK_REGULARISER'
                )
                """, Boolean.class, requete.approbateurId());
        if (!Boolean.TRUE.equals(approbateurHabilite)) {
            throw ExceptionMetier.de(CodeErreur.AUTORISATION_INVALIDE);
        }

        BigDecimal quantite = Decimales.lire(requete.quantite(), "quantite", 3, true);
        stock.exigerStockable(requete.produitId());
        stock.exigerPrecision(requete.produitId(), quantite);
        EtatStock etat = stock.verrouiller(requete.produitId(), requete.depotId());
        BigDecimal cout = etat.cump().signum() > 0 ? etat.cump() : BigDecimal.ZERO;
        Instant maintenant = Instant.now();

        var correction = stock.appliquerEntree(requete.produitId(), requete.depotId(),
                "REGULARISATION", quantite, cout, "VENTE", requete.idSource(),
                requete.motif(), demandeur.id(), maintenant);
        jdbc.update("""
                INSERT INTO autorisation_sur_place (id, type_action, type_objet, id_objet,
                                                    valeurs_operation, motif, demandeur_id,
                                                    approbateur_id, permission_requise, auto_autorisation)
                VALUES (uuidv7(), 'STOCK_REGULARISER', 'STOCK', ?, ?, ?, ?, ?, 'STOCK_REGULARISER', FALSE)
                """, etat.id(), correction.id().toString(), requete.motif(), demandeur.id(),
                requete.approbateurId());

        EtatStock apresCorrection = stock.verrouillerParId(etat.id());
        var sortie = stock.appliquerSortie(apresCorrection, "SORTIE_LIVRAISON", quantite,
                "REGULARISATION", correction.id(), requete.motif(), demandeur.id(), maintenant);
        EtatStock finalEtat = stock.verrouillerParId(etat.id());
        audit.enregistrer("REGULARISATION_STOCK", "STOCK", etat.id(), etat.physique().toPlainString(),
                finalEtat.physique().toPlainString(), requete.motif());
        jdbc.update("""
                INSERT INTO notification (id, type, priorite, type_objet_lie, id_objet_lie,
                                          destinataire_role_id, cree_le)
                SELECT uuidv7(), 'REGULARISATION_STOCK', 'HAUTE', 'STOCK', ?, r.id, NOW()
                FROM role r WHERE r.nom = 'RESPONSABLE'
                """, etat.id());

        return new RegularisationReponse(correction.id().toString(), sortie.id().toString(),
                finalEtat.physique().toPlainString(), finalEtat.valeur().toPlainString());
    }
}
