package com.gstock.api.administration.securite;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;
import java.security.SecureRandom;
import java.util.Locale;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Cree UN seul compte administrateur sur une installation vierge.
 * Aucun mot de passe n'est ecrit dans le code, les migrations ou les journaux :
 * il vient de GSTOCK_ADMIN_MOT_DE_PASSE, sinon il est genere et range dans un fichier 0600.
 */
@Component
public class InitialisationAdministrateur implements ApplicationRunner {

    private static final Logger LOG = LoggerFactory.getLogger(InitialisationAdministrateur.class);
    private static final String ALPHABETE = "ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnopqrstuvwxyz23456789";
    private static final int LONGUEUR_MOT_DE_PASSE = 24;

    private final JdbcTemplate jdbc;
    private final PasswordEncoder encodeur;
    private final SecureRandom hasard = new SecureRandom();

    @Value("${gstock.admin.identifiant:admin}")
    private String identifiant;

    @Value("${gstock.admin.nom:Administrateur}")
    private String nomComplet;

    @Value("${gstock.admin.mot-de-passe:}")
    private String motDePasseFourni;

    public InitialisationAdministrateur(JdbcTemplate jdbc, PasswordEncoder encodeur) {
        this.jdbc = jdbc;
        this.encodeur = encodeur;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments arguments) {
        Integer nombreUtilisateurs = jdbc.queryForObject("SELECT count(*) FROM utilisateur", Integer.class);
        if (nombreUtilisateurs != null && nombreUtilisateurs > 0) {
            return;
        }
        String identifiantNormalise = identifiant.strip().toLowerCase(Locale.ROOT);
        String motDePasse = motDePasseFourni.isBlank() ? genererMotDePasse() : motDePasseFourni;
        jdbc.update("""
                INSERT INTO utilisateur(id, identifiant, nom_complet, mot_de_passe_hache)
                VALUES (uuidv7(), ?, ?, ?)
                """, identifiantNormalise, nomComplet, encodeur.encode(motDePasse));

        UUID roleAdministrateur = jdbc.queryForObject("SELECT id FROM role WHERE nom = 'ADMINISTRATEUR'", UUID.class);
        jdbc.update("""
                INSERT INTO utilisateur_role(utilisateur_id, role_id)
                SELECT id, ? FROM utilisateur WHERE identifiant = ?
                """, roleAdministrateur, identifiantNormalise);

        if (motDePasseFourni.isBlank()) {
            ecrireMotDePasseTemporaire(motDePasse);
        }
        LOG.info("Compte administrateur '{}' initialise (une seule fois).", identifiantNormalise);
    }

    private String genererMotDePasse() {
        StringBuilder motDePasse = new StringBuilder(LONGUEUR_MOT_DE_PASSE);
        for (int i = 0; i < LONGUEUR_MOT_DE_PASSE; i++) {
            motDePasse.append(ALPHABETE.charAt(hasard.nextInt(ALPHABETE.length())));
        }
        return motDePasse.toString();
    }

    private void ecrireMotDePasseTemporaire(String motDePasse) {
        try {
            Path dossier = Path.of(System.getProperty("user.home"), ".gstock");
            Files.createDirectories(dossier,
                    PosixFilePermissions.asFileAttribute(PosixFilePermissions.fromString("rwx------")));
            Path fichier = dossier.resolve("mot_de_passe_administrateur.txt");
            Files.writeString(fichier,
                    "Compte : " + identifiant.strip().toLowerCase(Locale.ROOT) + System.lineSeparator()
                            + "Mot de passe temporaire : " + motDePasse + System.lineSeparator()
                            + "Changez-le apres la premiere connexion." + System.lineSeparator(),
                    StandardCharsets.UTF_8);
            Files.setPosixFilePermissions(fichier, PosixFilePermissions.fromString("rw-------"));
            LOG.info("Mot de passe temporaire ecrit dans {} (droits 600), jamais dans les journaux.", fichier);
        } catch (IOException e) {
            LOG.error("Impossible d'ecrire le mot de passe temporaire. Definissez GSTOCK_ADMIN_MOT_DE_PASSE.", e);
            throw new IllegalStateException("Mot de passe administrateur non enregistre", e);
        }
    }
}
