package com.gstock.api.commun.erreur;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.UUID;
import org.slf4j.MDC;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Attache un identifiant de correlation a chaque requete : il apparait dans les journaux,
 * dans l'en-tete X-Correlation-Id et dans le corps de toutes les erreurs.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class FiltreCorrelationId extends OncePerRequestFilter {

    public static final String CLE_MDC = "correlationId";
    public static final String EN_TETE = "X-Correlation-Id";

    @Override
    protected void doFilterInternal(HttpServletRequest requete, HttpServletResponse reponse, FilterChain chaine)
            throws ServletException, IOException {
        String correlationId = extraire(requete.getHeader(EN_TETE));
        MDC.put(CLE_MDC, correlationId);
        reponse.setHeader(EN_TETE, correlationId);
        try {
            chaine.doFilter(requete, reponse);
        } finally {
            MDC.remove(CLE_MDC);
        }
    }

    private String extraire(String valeur) {
        if (valeur != null && valeur.matches("[A-Za-z0-9._-]{1,80}")) {
            return valeur;
        }
        return UUID.randomUUID().toString();
    }

    public static String courant() {
        String valeur = MDC.get(CLE_MDC);
        return valeur == null ? "sans-correlation" : valeur;
    }
}
