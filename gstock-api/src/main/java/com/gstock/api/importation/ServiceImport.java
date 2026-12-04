package com.gstock.api.importation;

import com.gstock.api.commun.IdentiteCourante;
import com.gstock.api.commun.audit.JournalAuditService;
import com.gstock.api.commun.erreur.CodeErreur;
import com.gstock.api.commun.erreur.ExceptionMetier;
import com.gstock.api.commun.validation.Decimales;
import com.gstock.api.importation.dto.ConfirmationImportReponse;
import com.gstock.api.importation.dto.ImportCreationRequete;
import com.gstock.api.importation.dto.ImportReponse;
import com.gstock.api.importation.dto.LigneImportReponse;
import com.gstock.api.importation.dto.SimulationImportReponse;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * RG-IMP-001 à 006 : simulation obligatoire, empreinte interdisant un second tirage du même fichier,
 * rapport par ligne, et politique différenciée (produits : lignes valides ; stocks initiaux : tout ou rien).
 */
@Service
public class ServiceImport {

    private static final Set<String> TYPES = Set.of("PRODUIT", "STOCK_INITIAL");
    private static final UUID CATEGORIE_PRODUIT = UUID.fromString("00000000-0000-7000-8000-000000000023");
    private static final UUID UNITE_PIECE = UUID.fromString("00000000-0000-7000-8000-000000000024");
    // Limite DEV conservatrice ; la valeur définitive est à fixer avec le pilote (RG-IMP-006).
    private static final int TAILLE_MAX_OCTETS = 5 * 1024 * 1024;

    private record Fichier(UUID id, String type, String nom, String contenu, String statut) {
    }

    private record Verdict(int numero, String statut, String message) {
    }

    private final JdbcTemplate jdbc;
    private final JournalAuditService audit;

    public ServiceImport(JdbcTemplate jdbc, JournalAuditService audit) {
        this.jdbc = jdbc;
        this.audit = audit;
    }

    @Transactional
    public ImportReponse preparer(ImportCreationRequete requete) {
        String type = requete.typeDonnees() == null ? "" : requete.typeDonnees().strip().toUpperCase();
        if (!TYPES.contains(type)) {
            throw ExceptionMetier.avecDetails(CodeErreur.VALIDATION_ECHEC,
                    java.util.Map.of("champs", List.of(
                            new com.gstock.api.commun.erreur.ChampInvalide("typeDonnees",
                                    "Type d'import inconnu. Types acceptés : PRODUIT, STOCK_INITIAL."))));
        }
        if (requete.contenu().getBytes(StandardCharsets.UTF_8).length > TAILLE_MAX_OCTETS) {
            throw ExceptionMetier.avecDetails(CodeErreur.VALIDATION_ECHEC,
                    java.util.Map.of("champs", List.of(
                            new com.gstock.api.commun.erreur.ChampInvalide("contenu", "Le fichier est trop volumineux."))));
        }
        UUID id = jdbc.queryForObject("SELECT uuidv7()", UUID.class);
        try {
            jdbc.update("""
                    INSERT INTO import_fichier (id, type_donnees, fichier_source, empreinte, statut,
                                                contenu, lance_par)
                    VALUES (?, ?, ?, ?, 'PREPARE', ?, ?)
                    """, id, type, requete.nomFichier(), empreinte(requete), requete.contenu(),
                    IdentiteCourante.obtenir().id());
        } catch (DuplicateKeyException e) {
            throw ExceptionMetier.de(CodeErreur.CONFLIT_DONNEES);
        }
        List<Verdict> verdicts = analyser(type, requete.contenu());
        for (Verdict verdict : verdicts) {
            jdbc.update("""
                    INSERT INTO ligne_import_fichier (import_id, numero_ligne, statut, message)
                    VALUES (?, ?, ?, ?)
                    """, id, verdict.numero(), verdict.statut(), verdict.message());
        }
        return new ImportReponse(id, type, "PREPARE", compterVerdicts(verdicts, "VALIDE"),
                compterVerdicts(verdicts, "ERREUR"), compterVerdicts(verdicts, "CONFLIT"));
    }

    @Transactional
    public SimulationImportReponse simuler(UUID id) {
        Fichier fichier = lire(id);
        if ("EXECUTE".equals(fichier.statut())) {
            throw ExceptionMetier.de(CodeErreur.TRANSITION_INTERDITE);
        }
        jdbc.update("UPDATE import_fichier SET statut = 'SIMULE' WHERE id = ?", id);
        List<LigneImportReponse> lignes = jdbc.query("""
                SELECT numero_ligne, statut, message FROM ligne_import_fichier
                WHERE import_id = ? ORDER BY numero_ligne
                """, (rs, rangee) -> new LigneImportReponse(rs.getInt("numero_ligne"),
                rs.getString("statut"), rs.getString("message")), id);
        return new SimulationImportReponse(fichier.id(), fichier.type(), "SIMULE",
                compter(lignes, "VALIDE"), compter(lignes, "ERREUR"), compter(lignes, "CONFLIT"), lignes);
    }

    @Transactional
    public ConfirmationImportReponse confirmer(UUID id) {
        Fichier fichier = lire(id);
        if (!"SIMULE".equals(fichier.statut())) {
            throw ExceptionMetier.de(CodeErreur.TRANSITION_INTERDITE);
        }
        List<Verdict> verdicts = analyser(fichier.type(), fichier.contenu());
        boolean toutOuRien = "STOCK_INITIAL".equals(fichier.type());
        if (toutOuRien && verdicts.stream().anyMatch(v -> !"VALIDE".equals(v.statut()))) {
            // RG-IMP-002 : aucun mouvement de stock n'est écrit si une ligne est rejetée.
            throw ExceptionMetier.de(CodeErreur.VALIDATION_ECHEC);
        }
        int importes = 0;
        int ignores = 0;
        String[] lignes = fichier.contenu().split("\\R", -1);
        for (Verdict verdict : verdicts) {
            if (!"VALIDE".equals(verdict.statut())) {
                ignores++;
                continue;
            }
            String[] champs = lignes[verdict.numero()].strip().split(";", -1);
            if ("PRODUIT".equals(fichier.type())) {
                importes += insererProduit(champs);
            } else {
                importes += insererStockInitial(champs);
            }
        }
        jdbc.update("UPDATE import_fichier SET statut = 'EXECUTE', execute_le = NOW() WHERE id = ?", id);
        audit.enregistrer("IMPORT_EXECUTE", "IMPORT_FICHIER", id, "",
                "importes=" + importes + ";ignores=" + ignores,
                "Exécution de l'import " + fichier.nom());
        return new ConfirmationImportReponse(id, "EXECUTE", importes, ignores);
    }

    private int insererProduit(String[] champs) {
        try {
            jdbc.update("""
                    INSERT INTO produit (id, code, nom, type, prix_standard, categorie_id, unite_id)
                    VALUES (uuidv7(), ?, ?, 'STOCKABLE', ?, ?, ?)
                    """, champs[0].strip(), champs[1].strip(), new BigDecimal(champs[2].strip()),
                    CATEGORIE_PRODUIT, UNITE_PIECE);
            return 1;
        } catch (DuplicateKeyException e) {
            throw ExceptionMetier.de(CodeErreur.CONFLIT_DONNEES);
        }
    }

    private int insererStockInitial(String[] champs) {
        UUID produit = jdbc.queryForObject("SELECT id FROM produit WHERE code = ?", UUID.class,
                champs[0].strip());
        UUID depot = jdbc.queryForObject("SELECT id FROM depot WHERE code = ?", UUID.class,
                champs[1].strip());
        BigDecimal quantite = new BigDecimal(champs[2].strip());
        BigDecimal cout = new BigDecimal(champs[3].strip()).setScale(4, RoundingMode.HALF_UP);
        BigDecimal valeur = quantite.multiply(cout).setScale(2, RoundingMode.HALF_UP);
        UUID stock = jdbc.queryForObject("SELECT uuidv7()", UUID.class);
        jdbc.update("""
                INSERT INTO stock_depot (id, produit_id, depot_id, quantite_physique, valeur_stock, cump)
                VALUES (?, ?, ?, ?, ?, ?)
                """, stock, produit, depot, quantite, valeur, cout);
        jdbc.update("""
                INSERT INTO mouvement_stock (id, stock_depot_id, type, delta_physique, cout_unitaire,
                                             delta_valeur, type_source, id_source, date_operation,
                                             date_validation, auteur_id, motif)
                VALUES (uuidv7(), ?, 'ENTREE_STOCK_INITIAL', ?, ?, ?, 'IMPORT_STOCK_INITIAL', ?,
                        NOW(), NOW(), ?, ?)
                """, stock, quantite, cout, valeur, jdbc.queryForObject("SELECT uuidv7()", UUID.class),
                IdentiteCourante.obtenir().id(), "Import du stock initial");
        return 1;
    }

    private Fichier lire(UUID id) {
        return jdbc.query("""
                SELECT id, type_donnees, fichier_source, contenu, statut FROM import_fichier WHERE id = ?
                """, rs -> {
                    if (!rs.next()) {
                        throw ExceptionMetier.de(CodeErreur.RESSOURCE_INTROUVABLE);
                    }
                    return new Fichier(UUID.fromString(rs.getString("id")), rs.getString("type_donnees"),
                            rs.getString("fichier_source"), rs.getString("contenu"), rs.getString("statut"));
                }, id);
    }

    /** Analyse déterministe d'un fichier : les mêmes lignes produisent toujours les mêmes verdicts. */
    private List<Verdict> analyser(String type, String contenu) {
        List<Verdict> verdicts = new ArrayList<>();
        String[] lignes = contenu.split("\\R", -1);
        for (int numero = 1; numero < lignes.length; numero++) {
            String ligne = lignes[numero].strip();
            if (ligne.isEmpty()) {
                continue;
            }
            String[] champs = ligne.split(";", -1);
            verdicts.add("PRODUIT".equals(type)
                    ? analyserProduit(numero, champs) : analyserStock(numero, champs));
        }
        return verdicts;
    }

    private Verdict analyserProduit(int numero, String[] champs) {
        if (champs.length != 3 || champs[0].isBlank() || champs[1].isBlank()) {
            return new Verdict(numero, "ERREUR", "Colonnes attendues : code;nom;prix.");
        }
        try {
            Decimales.lire(champs[2], "prix", 2, false);
        } catch (ExceptionMetier e) {
            return new Verdict(numero, "ERREUR", "Le prix est invalide.");
        }
        boolean existe = Boolean.TRUE.equals(jdbc.queryForObject(
                "SELECT EXISTS(SELECT 1 FROM produit WHERE code = ?)", Boolean.class, champs[0].strip()));
        return new Verdict(numero, existe ? "CONFLIT" : "VALIDE",
                existe ? "Le code existe déjà ; il n'est jamais écrasé." : "Ligne valide.");
    }

    private Verdict analyserStock(int numero, String[] champs) {
        if (champs.length != 4 || champs[0].isBlank() || champs[1].isBlank()) {
            return new Verdict(numero, "ERREUR", "Colonnes attendues : codeProduit;codeDepot;quantite;cout.");
        }
        try {
            Decimales.lire(champs[2], "quantite", 3, true);
            Decimales.lire(champs[3], "cout", 4, false);
        } catch (ExceptionMetier e) {
            return new Verdict(numero, "ERREUR", "La quantité et le coût sont obligatoires et valides.");
        }
        UUID produit = jdbc.query("SELECT id FROM produit WHERE code = ?", rs ->
                rs.next() ? UUID.fromString(rs.getString(1)) : null, champs[0].strip());
        UUID depot = jdbc.query("SELECT id FROM depot WHERE code = ?", rs ->
                rs.next() ? UUID.fromString(rs.getString(1)) : null, champs[1].strip());
        if (produit == null || depot == null) {
            return new Verdict(numero, "ERREUR", "Code produit ou dépôt inconnu.");
        }
        boolean existe = Boolean.TRUE.equals(jdbc.queryForObject("""
                SELECT EXISTS(SELECT 1 FROM stock_depot WHERE produit_id = ? AND depot_id = ?)
                """, Boolean.class, produit, depot));
        return new Verdict(numero, existe ? "CONFLIT" : "VALIDE",
                existe ? "Un stock existe déjà pour ce produit et ce dépôt." : "Ligne valide.");
    }

    private static int compter(List<? extends LigneImportReponse> lignes, String statut) {
        return (int) lignes.stream().filter(l -> statut.equals(l.statut())).count();
    }

    private static int compterVerdicts(List<Verdict> lignes, String statut) {
        return (int) lignes.stream().filter(v -> statut.equals(v.statut())).count();
    }

    private static String empreinte(ImportCreationRequete requete) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] valeur = (requete.typeDonnees() + "\n" + requete.nomFichier() + "\n"
                    + requete.contenu()).getBytes(StandardCharsets.UTF_8);
            return HexFormat.of().formatHex(digest.digest(valeur));
        } catch (NoSuchAlgorithmException e) {
            throw ExceptionMetier.de(CodeErreur.ERREUR_INTERNE);
        }
    }
}
