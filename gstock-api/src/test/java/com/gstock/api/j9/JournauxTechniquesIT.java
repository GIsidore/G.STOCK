package com.gstock.api.j9;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;

/** RG-EXP-007 : journaux techniques separes, rotation 90 jours, aucun secret journalise. */
class JournauxTechniquesIT {

    @Test
    void configuration_des_journaux_est_sans_secret_et_avec_rotation() throws IOException {
        Path configuration = Path.of("src/main/resources/logback-spring.xml");
        String xml = Files.readString(configuration);

        assertThat(xml).contains("maxHistory>90", "TimeBasedRollingPolicy", "SizeAndTimeBasedFNATP");
        assertThat(xml).contains("gstock-technique.log", "gstock-securite.log");
        assertThat(xml).doesNotContain("%msg%n%ex{full}", "%request", "Authorization");

        // Le journal d'audit metier reste en base, pas un fichier texte modifiable.
        assertThat(xml).doesNotContain("gstock-audit.log");
    }

    @Test
    void aucun_jeton_ni_mot_de_passe_n_est_journalise_par_les_requetes() throws IOException {
        String sources = lireToutesLesSources(Path.of("src/main/java"));
        assertThat(sources)
                .as("Aucune instruction de log ne doit inclure un jeton ou un mot de passe")
                .doesNotContain("log.info(\"Jeton", "log.debug(\"Jeton", "log.info(\"Mot de passe",
                        "logger.info(\"Jeton", "System.out.println(jeton");
    }

    private String lireToutesLesSources(Path racine) throws IOException {
        StringBuilder contenu = new StringBuilder();
        try (var flux = Files.walk(racine)) {
            for (Path chemin : flux.filter(p -> p.toString().endsWith(".java")).toList()) {
                contenu.append(Files.readString(chemin));
            }
        }
        return contenu.toString();
    }
}
