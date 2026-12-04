package com.gstock.api.commun;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.gstock.api.IntegrationTestBase;
import com.gstock.api.administration.securite.ChargeurUtilisateur;
import com.gstock.api.administration.securite.UtilisateurConnecte;
import com.gstock.api.commun.audit.JournalAuditService;
import com.gstock.api.commun.erreur.FiltreCorrelationId;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;

class AuditIT extends IntegrationTestBase {

    @Autowired
    private JournalAuditService journal;

    @Autowired
    private ChargeurUtilisateur chargeur;

    @Test
    void audit_enregistre_l_auteur_le_motif_et_la_correlation_sans_jamais_etre_modifiable() {
        UUID administrateur = jdbc.queryForObject(
                "SELECT id FROM utilisateur WHERE identifiant = 'admin'", UUID.class);
        UtilisateurConnecte principal = chargeur.charger(administrateur, "admin", "Administrateur");
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
                principal, null, principal.permissions().stream().map(SimpleGrantedAuthority::new).toList()));

        UUID objet = UUID.randomUUID();
        MDC.put(FiltreCorrelationId.CLE_MDC, "audit-correlation-1");
        try {
            journal.enregistrer("VALIDATION_VENTE", "Vente", objet, null,
                    "{\"statut\":\"VALIDEE\"}", "Test d'audit");
        } finally {
            MDC.remove(FiltreCorrelationId.CLE_MDC);
            SecurityContextHolder.clearContext();
        }

        Map<String, Object> ligne = jdbc.queryForMap("""
                SELECT action, type_objet, id_objet, valeur_apres::text AS apres,
                       motif, acteur_id, correlation_id
                FROM journal_audit
                """);
        assertThat(ligne.get("action")).isEqualTo("VALIDATION_VENTE");
        assertThat(ligne.get("type_objet")).isEqualTo("Vente");
        assertThat(ligne.get("id_objet")).isEqualTo(objet);
        assertThat(ligne.get("apres").toString()).contains("VALIDEE");
        assertThat(ligne.get("motif")).isEqualTo("Test d'audit");
        assertThat(ligne.get("acteur_id")).isEqualTo(administrateur);
        assertThat(ligne.get("correlation_id")).isEqualTo("audit-correlation-1");

        assertThatThrownBy(() -> jdbc.update("UPDATE journal_audit SET motif = 'modifie'"))
                .isInstanceOf(DataIntegrityViolationException.class);
        assertThatThrownBy(() -> jdbc.update("DELETE FROM journal_audit"))
                .isInstanceOf(DataIntegrityViolationException.class);
    }
}
