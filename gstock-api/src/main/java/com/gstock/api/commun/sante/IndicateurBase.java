package com.gstock.api.commun.sante;

import javax.sql.DataSource;
import org.springframework.boot.health.contributor.Health;
import org.springframework.boot.health.contributor.HealthIndicator;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/** RG-EXP-008 : le point de santé interroge réellement PostgreSQL, pas seulement le processus. */
@Component("base")
public class IndicateurBase implements HealthIndicator {

    private final JdbcTemplate jdbc;

    public IndicateurBase(DataSource dataSource) {
        this.jdbc = new JdbcTemplate(dataSource);
    }

    @Override
    public Health health() {
        try {
            Integer resultat = jdbc.queryForObject("SELECT 1", Integer.class);
            if (resultat != null && resultat == 1) {
                return Health.up().build();
            }
            return Health.down().withDetail("raison", "Réponse inattendue de la base").build();
        } catch (Exception e) {
            return Health.down().withDetail("raison", "Base injoignable").build();
        }
    }
}
