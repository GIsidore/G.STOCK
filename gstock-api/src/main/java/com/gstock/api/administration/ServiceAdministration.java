package com.gstock.api.administration;

import com.gstock.api.administration.dto.AuditReponse;
import com.gstock.api.administration.dto.PermissionReponse;
import com.gstock.api.administration.dto.ParametreModification;
import com.gstock.api.administration.dto.ParametreReponse;
import com.gstock.api.administration.dto.ReferentielAdmin;
import com.gstock.api.administration.dto.RoleReponse;
import com.gstock.api.administration.dto.SauvegardeReponse;
import com.gstock.api.administration.dto.UtilisateurRequete;
import com.gstock.api.administration.dto.UtilisateurReponse;
import com.gstock.api.administration.securite.UtilisateurConnecte;
import com.gstock.api.commun.audit.JournalAuditService;
import com.gstock.api.commun.erreur.CodeErreur;
import com.gstock.api.commun.erreur.ExceptionMetier;
import com.gstock.api.commun.validation.Decimales;
import com.gstock.api.commun.validation.Documents;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import java.util.stream.IntStream;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Administration lue et écrite par le backend : aucun secret, aucun droit calculé côté client. */
@Service
@Transactional(readOnly = true)
public class ServiceAdministration {

    private static final int LONGUEUR_MOT_DE_PASSE_MINIMALE = 12;

    private final JdbcTemplate jdbc;
    private final PasswordEncoder encodeur;
    private final JournalAuditService audit;

    public ServiceAdministration(JdbcTemplate jdbc, PasswordEncoder encodeur, JournalAuditService audit) {
        this.jdbc = jdbc;
        this.encodeur = encodeur;
        this.audit = audit;
    }

    public List<UtilisateurReponse> utilisateurs() {
        return jdbc.query("""
                SELECT id, identifiant, nom_complet, actif FROM utilisateur ORDER BY nom_complet, identifiant
                """, (rs, i) -> new UtilisateurReponse(
                rs.getObject("id", UUID.class), rs.getString("identifiant"), rs.getString("nom_complet"),
                rs.getBoolean("actif"), rolesDe(rs.getObject("id", UUID.class)),
                compterLiaison("utilisateur_depot", "utilisateur_id", rs.getObject("id", UUID.class)),
                compterLiaison("utilisateur_caisse", "utilisateur_id", rs.getObject("id", UUID.class))));
    }

    @Transactional
    public UtilisateurReponse creerUtilisateur(UtilisateurRequete requete, UtilisateurConnecte acteur) {
        Documents.exigerUuidV7(requete.id(), "id");
        if (requete.motDePasse().length() < LONGUEUR_MOT_DE_PASSE_MINIMALE) {
            throw Decimales.invalide("motDePasse", "Le mot de passe doit contenir au moins 12 caractères.");
        }
        String identifiant = requete.identifiant().trim().toLowerCase(Locale.ROOT);
        if (existe("SELECT EXISTS(SELECT 1 FROM utilisateur WHERE identifiant = ?)", identifiant)) {
            throw Decimales.invalide("identifiant", "Cet identifiant existe déjà.");
        }
        List<UUID> roles = requete.roles() == null ? List.of() : List.copyOf(requete.roles());
        List<UUID> depots = requete.depots() == null ? List.of() : List.copyOf(requete.depots());
        List<UUID> caisses = requete.caisses() == null ? List.of() : List.copyOf(requete.caisses());
        verifierExistence("role", roles, "roles");
        verifierExistence("depot", depots, "depots");
        verifierExistence("caisse", caisses, "caisses");

        jdbc.update("""
                INSERT INTO utilisateur (id, identifiant, nom_complet, mot_de_passe_hache, actif)
                VALUES (?, ?, ?, ?, TRUE)
                """, requete.id(), identifiant, requete.nomComplet().trim(), encodeur.encode(requete.motDePasse()));
        insererLiaisons("utilisateur_role", "role_id", requete.id(), roles);
        insererLiaisons("utilisateur_depot", "depot_id", requete.id(), depots);
        insererLiaisons("utilisateur_caisse", "caisse_id", requete.id(), caisses);
        audit.enregistrer("UTILISATEUR_CREE", "UTILISATEUR", requete.id(), null,
                identifiant + " (" + String.join(", ", rolesDe(requete.id())) + ")",
                "Création depuis l'administration");

        return new UtilisateurReponse(requete.id(), identifiant, requete.nomComplet().trim(), true,
                rolesDe(requete.id()), depots.size(), caisses.size());
    }

    public List<RoleReponse> roles() {
        return jdbc.query("SELECT id, nom, predefini FROM role ORDER BY nom", (rs, i) -> {
            UUID id = rs.getObject("id", UUID.class);
            List<String> permissions = jdbc.queryForList(
                    "SELECT permission_code FROM role_permission WHERE role_id = ? ORDER BY permission_code",
                    String.class, id);
            return new RoleReponse(id, rs.getString("nom"), rs.getBoolean("predefini"), permissions);
        });
    }

    public List<PermissionReponse> permissions() {
        return jdbc.query("SELECT code, description FROM permission ORDER BY code", (rs, i) ->
                new PermissionReponse(rs.getString("code"), rs.getString("description")));
    }

    public List<ReferentielAdmin> depots() {
        return jdbc.query("SELECT id, code, nom, actif FROM depot ORDER BY code", (rs, i) ->
                new ReferentielAdmin(rs.getObject("id", UUID.class), rs.getString("code"),
                        rs.getString("nom"), rs.getBoolean("actif")));
    }

    public List<ReferentielAdmin> caisses() {
        return jdbc.query("SELECT id, code, nom, active FROM caisse ORDER BY code", (rs, i) ->
                new ReferentielAdmin(rs.getObject("id", UUID.class), rs.getString("code"),
                        rs.getString("nom"), rs.getBoolean("active")));
    }

    public List<ParametreReponse> parametres() {
        return jdbc.query("""
                SELECT id, cle, valeur, portee, a_fixer, version, commentaire
                FROM parametre ORDER BY cle, id_cible NULLS FIRST
                """, (rs, i) -> new ParametreReponse(
                rs.getObject("id", UUID.class), rs.getString("cle"), rs.getString("valeur"),
                rs.getString("portee"), rs.getBoolean("a_fixer"), rs.getInt("version"),
                rs.getString("commentaire")));
    }

    @Transactional
    public ParametreReponse modifierParametre(UUID id, ParametreModification requete,
            UtilisateurConnecte acteur) {
        ParametreReponse avant = jdbc.query("""
                SELECT id, cle, valeur, portee, a_fixer, version, commentaire
                FROM parametre WHERE id = ? FOR UPDATE
                """, rs -> rs.next()
                ? new ParametreReponse(rs.getObject("id", UUID.class), rs.getString("cle"),
                        rs.getString("valeur"), rs.getString("portee"), rs.getBoolean("a_fixer"),
                        rs.getInt("version"), rs.getString("commentaire"))
                : null, id);
        if (avant == null) {
            throw ExceptionMetier.de(CodeErreur.RESSOURCE_INTROUVABLE);
        }
        String nouvelleValeur = requete.valeur().trim();
        jdbc.update("UPDATE parametre SET valeur = ?, version = version + 1 WHERE id = ?",
                nouvelleValeur, id);
        jdbc.update("""
                INSERT INTO historique_configuration
                    (id, parametre_id, ancienne_valeur, nouvelle_valeur, motif, auteur_id)
                VALUES (uuidv7(), ?, ?, ?, ?, ?)
                """, id, avant.valeur(), nouvelleValeur, requete.motif(), acteur.id());
        audit.enregistrer("PARAMETRE_MODIFIE", "PARAMETRE", id, avant.valeur(), nouvelleValeur,
                requete.motif());
        return new ParametreReponse(id, avant.cle(), nouvelleValeur, avant.portee(), avant.aFixer(),
                avant.version() + 1, avant.commentaire());
    }

    public List<AuditReponse> journal() {
        return jdbc.query("""
                SELECT a.id, a.action, a.type_objet, a.id_objet, a.valeur_avant, a.valeur_apres,
                       a.motif, to_char(a.date AT TIME ZONE 'UTC', 'YYYY-MM-DD"T"HH24:MI:SS"Z"') AS date,
                       u.identifiant AS acteur
                FROM journal_audit a JOIN utilisateur u ON u.id = a.acteur_id
                ORDER BY a.date DESC LIMIT 100
                """, (rs, i) -> new AuditReponse(
                rs.getObject("id", UUID.class), rs.getString("action"), rs.getString("type_objet"),
                rs.getObject("id_objet", UUID.class), rs.getString("valeur_avant"),
                rs.getString("valeur_apres"), rs.getString("motif"), rs.getString("date"),
                rs.getString("acteur")));
    }

    public List<SauvegardeReponse> sauvegardes() {
        String repertoire = System.getenv().getOrDefault("GSTOCK_BACKUP_DIR", "backups");
        Path dossier = Path.of(repertoire);
        if (!Files.isDirectory(dossier)) {
            return List.of();
        }
        try (var flux = Files.list(dossier)) {
            return flux.filter(Files::isRegularFile)
                    .sorted((a, b) -> Long.compare(
                            fichier(b).lastModified(), fichier(a).lastModified()))
                    .limit(20)
                    .map(chemin -> new SauvegardeReponse(
                            chemin.getFileName().toString(), chemin.toFile().length(),
                            Instant.ofEpochMilli(chemin.toFile().lastModified()).toString()))
                    .toList();
        } catch (IOException e) {
            return List.of();
        }
    }

    private static java.io.File fichier(Path chemin) {
        return chemin.toFile();
    }

    private List<String> rolesDe(UUID utilisateurId) {
        return jdbc.queryForList("""
                SELECT r.nom FROM role r
                JOIN utilisateur_role ur ON ur.role_id = r.id
                WHERE ur.utilisateur_id = ? ORDER BY r.nom
                """, String.class, utilisateurId);
    }

    private int compterLiaison(String table, String colonne, UUID utilisateurId) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM " + table + " WHERE " + colonne + " = ?",
                Integer.class, utilisateurId);
    }

    private void insererLiaisons(String table, String colonneCible, UUID utilisateurId,
            List<UUID> cibles) {
        for (UUID cible : cibles) {
            jdbc.update("INSERT INTO " + table + " (utilisateur_id, " + colonneCible + ") VALUES (?, ?)",
                    utilisateurId, cible);
        }
    }

    private void verifierExistence(String table, List<UUID> ids, String champ) {
        if (ids.isEmpty()) {
            return;
        }
        Integer trouves = jdbc.queryForObject("SELECT COUNT(*) FROM " + table + " WHERE id IN ("
                + marqueurs(ids.size()) + ")", Integer.class, ids.toArray());
        if (trouves == null || trouves != ids.stream().distinct().count()) {
            throw Decimales.invalide(champ, "Une référence sélectionnée n'existe pas.");
        }
    }

    private boolean existe(String sql, Object... arguments) {
        return Boolean.TRUE.equals(jdbc.queryForObject(sql, Boolean.class, arguments));
    }

    private static String marqueurs(int nombre) {
        return IntStream.range(0, nombre).mapToObj(i -> "?").collect(java.util.stream.Collectors.joining(", "));
    }
}
