package com.gstock.api.commun.outbox;

import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * RG-GEN-010 : evenement ecrit dans la meme transaction que l'operation metier.
 * Le seul identifiant d'installation est celui de l'entreprise (D-13).
 */
@Service
public class EvenementOutboxService {

    private final JdbcTemplate jdbc;

    public EvenementOutboxService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Transactional
    public void enregistrer(String type, String chargeJson) {
        UUID installation = jdbc.queryForObject("SELECT id FROM entreprise LIMIT 1", UUID.class);
        jdbc.update("""
                INSERT INTO evenement_outbox(id, type, charge, installation_id)
                VALUES (uuidv7(), ?, ?::jsonb, ?)
                """, type, chargeJson, installation);
    }
}
