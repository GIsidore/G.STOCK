package com.gstock.api.referentiels;

import com.gstock.api.commun.validation.Decimales;
import com.gstock.api.commun.validation.Documents;
import com.gstock.api.referentiels.dto.ClientRequete;
import com.gstock.api.referentiels.dto.ClientReponse;
import com.gstock.api.referentiels.dto.FournisseurRequete;
import com.gstock.api.referentiels.dto.FournisseurReponse;
import java.math.BigDecimal;
import java.util.Set;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Creation des fiches utilisees par les ventes et les achats. Le backend valide les codes uniques,
 * les paliers de delai et les categories : le navigateur ne decide d'aucune regle metier.
 */
@Service
public class ServiceReferentiel {

    private static final Set<Integer> DELAIS = Set.of(7, 15, 30);

    private final JdbcTemplate jdbc;

    public ServiceReferentiel(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Transactional
    public FournisseurReponse creerFournisseur(FournisseurRequete requete) {
        Documents.exigerUuidV7(requete.id(), "id");
        String code = requete.code().trim();
        String nom = requete.nom().trim();
        String telephone = vide(requete.telephone()) ? null : requete.telephone().trim();
        verifierCodeLibre("fournisseur", code);
        try {
            jdbc.update("""
                    INSERT INTO fournisseur (id, code, nom, telephone, actif)
                    VALUES (?, ?, ?, ?, TRUE)
                    """, requete.id(), code, nom, telephone);
        } catch (DataIntegrityViolationException e) {
            verifierCodeLibre("fournisseur", code);
            throw Decimales.invalide("id", "La création du fournisseur a été refusee.");
        }
        return new FournisseurReponse(requete.id(), code, nom, telephone, true);
    }

    @Transactional
    public ClientReponse creerClient(ClientRequete requete) {
        Documents.exigerUuidV7(requete.id(), "id");
        String code = requete.code().trim();
        String nom = requete.nom().trim();
        String telephone = vide(requete.telephone()) ? null : requete.telephone().trim();
        Integer delai = requete.delaiPaiementJours() == null ? 7 : requete.delaiPaiementJours();
        if (!DELAIS.contains(delai)) {
            throw Decimales.invalide("delaiPaiementJours", "Le delai doit etre 7, 15 ou 30 jours.");
        }
        BigDecimal plafond = null;
        if (!vide(requete.plafondCredit())) {
            plafond = Decimales.montant(
                    Decimales.lire(requete.plafondCredit(), "plafondCredit", 2, false));
        }
        if (!existe("SELECT EXISTS(SELECT 1 FROM categorie_commerciale WHERE id = ?)",
                requete.categorieCommercialeId())) {
            throw Decimales.invalide("categorieCommercialeId", "Cette categorie commerciale n'existe pas.");
        }
        verifierCodeLibre("client", code);
        try {
            jdbc.update("""
                    INSERT INTO client (id, code, nom, telephone, plafond_credit,
                                        delai_paiement_jours, actif, categorie_commerciale_id)
                    VALUES (?, ?, ?, ?, ?, ?, TRUE, ?)
                    """, requete.id(), code, nom, telephone, plafond, delai,
                    requete.categorieCommercialeId());
        } catch (DataIntegrityViolationException e) {
            verifierCodeLibre("client", code);
            throw Decimales.invalide("id", "La création du client a été refusee.");
        }
        return new ClientReponse(requete.id(), code, nom, telephone,
                plafond == null ? null : plafond.toPlainString(), delai,
                requete.categorieCommercialeId(), true);
    }

    private void verifierCodeLibre(String table, String code) {
        if (existe("SELECT EXISTS(SELECT 1 FROM " + table + " WHERE code = ?)", code)) {
            throw Decimales.invalide("code", "Ce code existe deja.");
        }
    }

    private boolean existe(String sql, Object... arguments) {
        return Boolean.TRUE.equals(jdbc.queryForObject(sql, Boolean.class, arguments));
    }

    private static boolean vide(String valeur) {
        return valeur == null || valeur.isBlank();
    }
}
