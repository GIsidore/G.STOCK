package com.gstock.api.catalogue;

import com.gstock.api.catalogue.dto.ProduitRequete;
import com.gstock.api.catalogue.dto.ProduitReponse;
import com.gstock.api.commun.erreur.ChampInvalide;
import com.gstock.api.commun.erreur.CodeErreur;
import com.gstock.api.commun.erreur.ExceptionMetier;
import com.gstock.api.commun.validation.Decimales;
import com.gstock.api.commun.validation.Documents;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** RG-CAT-001 a 011 : catalogue minimal, code unique et type SERVICE sans stock. */
@Service
public class ServiceCatalogue {

    private static final Set<String> TYPES = Set.of("STOCKABLE", "SERVICE");

    private final JdbcTemplate jdbc;

    public ServiceCatalogue(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Transactional
    public ProduitReponse creer(ProduitRequete requete) {
        Documents.exigerUuidV7(requete.id(), "id");
        String code = requete.code().trim();
        if (!TYPES.contains(requete.type())) {
            throw Decimales.invalide("type", "Le type doit etre STOCKABLE ou SERVICE.");
        }
        BigDecimal prix = Decimales.lire(requete.prixStandard(), "prixStandard", 2, false);
        if (existe("SELECT EXISTS(SELECT 1 FROM produit WHERE code = ?)", code)) {
            throw codeDuplique();
        }
        if (!existe("SELECT EXISTS(SELECT 1 FROM categorie_produit WHERE id = ?)", requete.categorieId())) {
            throw Decimales.invalide("categorieId", "Cette categorie n'existe pas.");
        }
        if (!existe("SELECT EXISTS(SELECT 1 FROM unite_mesure WHERE id = ?)", requete.uniteId())) {
            throw Decimales.invalide("uniteId", "Cette unite n'existe pas.");
        }
        try {
            jdbc.update("""
                    INSERT INTO produit (id, code, nom, type, prix_standard, categorie_id, unite_id)
                    VALUES (?, ?, ?, ?, ?, ?, ?)
                    """, requete.id(), code, requete.nom().trim(), requete.type(),
                    Decimales.montant(prix), requete.categorieId(), requete.uniteId());
        } catch (DataIntegrityViolationException e) {
            // Concurrence entre deux creations de code identique : la contrainte de base fait foi.
            if (existe("SELECT EXISTS(SELECT 1 FROM produit WHERE code = ?)", code)) {
                throw codeDuplique();
            }
            throw Decimales.invalide("id", "La creation du produit a ete refusee.");
        }
        return new ProduitReponse(requete.id(), code, requete.nom().trim(), requete.type(),
                Decimales.montant(prix).toPlainString(), true);
    }

    private ExceptionMetier codeDuplique() {
        return ExceptionMetier.avecDetails(CodeErreur.VALIDATION_ECHEC,
                Map.of("champs", List.of(new ChampInvalide("code", "Ce code produit existe deja."))));
    }

    private boolean existe(String sql, Object... arguments) {
        return Boolean.TRUE.equals(jdbc.queryForObject(sql, Boolean.class, arguments));
    }
}
