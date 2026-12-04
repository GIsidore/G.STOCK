package com.gstock.api.commun;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.gstock.api.IntegrationTestBase;
import com.gstock.api.commun.numerotation.ServiceNumerotation;
import java.time.Year;
import java.time.ZoneOffset;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

class NumerotationIT extends IntegrationTestBase {

    @Autowired
    private ServiceNumerotation numerotation;

    @Autowired
    private PlatformTransactionManager gestionnaireTransactions;

    @Test
    void numeros_distincts_par_type_et_par_periode() {
        int annee = Year.now(ZoneOffset.UTC).getValue();

        assertThat(numerotation.suivant("VTE")).isEqualTo("VTE-" + annee + "-000001");
        assertThat(numerotation.suivant("VTE")).isEqualTo("VTE-" + annee + "-000002");
        assertThat(numerotation.suivant("FAC")).isEqualTo("FAC-" + annee + "-000001");
    }

    @Test
    void un_rollback_ne_consomme_pas_le_numero() {
        var transactions = new TransactionTemplate(gestionnaireTransactions);
        assertThatThrownBy(() -> transactions.execute(status -> {
            numerotation.suivant("VTE");
            throw new IllegalStateException("operation annulee");
        })).isInstanceOf(IllegalStateException.class);

        assertThat(numerotation.suivant("VTE")).endsWith("-000001");
    }
}
