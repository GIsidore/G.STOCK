package com.gstock.api.commun;

import static org.assertj.core.api.Assertions.assertThat;

import com.gstock.api.IntegrationTestBase;
import com.gstock.api.commun.outbox.EvenementOutboxService;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

class OutboxIT extends IntegrationTestBase {

    @Autowired
    private EvenementOutboxService evenements;

    @Autowired
    private PlatformTransactionManager gestionnaireTransactions;

    @Test
    void evenement_ecrit_avec_l_unique_identifiant_d_installation() {
        UUID installation = jdbc.queryForObject("SELECT id FROM entreprise LIMIT 1", UUID.class);
        evenements.enregistrer("PRODUIT_CREE", "{\"produitId\":\"abc\"}");

        Map<String, Object> ligne = jdbc.queryForMap(
                "SELECT type, charge::text AS charge, installation_id FROM evenement_outbox");
        assertThat(ligne.get("type")).isEqualTo("PRODUIT_CREE");
        assertThat(ligne.get("charge").toString()).contains("abc");
        assertThat(ligne.get("installation_id")).isEqualTo(installation);
    }

    @Test
    void evenement_annule_avec_la_transaction_metier() {
        var transactions = new TransactionTemplate(gestionnaireTransactions);
        assertThat(org.assertj.core.api.Assertions.catchThrowable(() -> transactions.execute(status -> {
            evenements.enregistrer("EVENEMENT_ANNULE", "{}");
            throw new IllegalStateException("annulation");
        }))).isInstanceOf(IllegalStateException.class);

        assertThat(jdbc.queryForObject("SELECT count(*) FROM evenement_outbox", Integer.class)).isZero();
    }
}
