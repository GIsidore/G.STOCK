package com.gstock.api.administration.securite;

import com.gstock.api.commun.erreur.CodeErreur;
import com.gstock.api.commun.erreur.EcriveurErreur;
import com.gstock.api.commun.erreur.ExceptionMetier;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

/** Authentifie chaque requete /api/v1 par un jeton opaque, sans session HTTP ni JWT. */
public class FiltreAuthentificationBearer extends OncePerRequestFilter {

    private static final Logger LOG = LoggerFactory.getLogger(FiltreAuthentificationBearer.class);
    private static final String CHEMIN_LOGIN = "/api/v1/auth/login";

    private final JetonService jetons;
    private final EcriveurErreur ecriveur;
    private final ChargeurUtilisateur chargeur;
    private final int minutesInactivite;

    public FiltreAuthentificationBearer(JetonService jetons, EcriveurErreur ecriveur,
                                        ChargeurUtilisateur chargeur, int minutesInactivite) {
        this.jetons = jetons;
        this.ecriveur = ecriveur;
        this.chargeur = chargeur;
        this.minutesInactivite = minutesInactivite;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest requete, HttpServletResponse reponse, FilterChain chaine)
            throws ServletException, IOException {
        String chemin = requete.getRequestURI();
        if (!chemin.startsWith("/api/v1/") || CHEMIN_LOGIN.equals(chemin)) {
            chaine.doFilter(requete, reponse);
            return;
        }
        try {
            String enTete = requete.getHeader("Authorization");
            if (enTete == null) {
                throw ExceptionMetier.de(CodeErreur.SESSION_EXPIREE);
            }
            String[] parties = enTete.split(" ", 2);
            if (parties.length != 2 || !"Bearer".equalsIgnoreCase(parties[0]) || parties[1].isBlank()) {
                throw ExceptionMetier.de(CodeErreur.SESSION_EXPIREE);
            }
            String empreinte = jetons.hacher(parties[1].trim());
            JetonService.SessionLue session = jetons.lireSession(empreinte)
                    .orElseThrow(() -> ExceptionMetier.de(CodeErreur.SESSION_EXPIREE));
            if (session.revoqueeLe() != null || !session.actif()) {
                jetons.revoquer(empreinte);
                throw ExceptionMetier.de(CodeErreur.SESSION_EXPIREE);
            }
            if (Duration.between(session.derniereActivite(), Instant.now()).toMinutes() >= minutesInactivite) {
                jetons.revoquer(empreinte);
                throw ExceptionMetier.de(CodeErreur.SESSION_EXPIREE);
            }

            UtilisateurConnecte utilisateur = chargeur.charger(
                    session.utilisateurId(), session.identifiant(), session.nomComplet());
            List<SimpleGrantedAuthority> autorites = new ArrayList<>(utilisateur.permissions().stream()
                    .map(SimpleGrantedAuthority::new).toList());
            autorites.add(new SimpleGrantedAuthority("AUTHENTIFIE"));
            SecurityContextHolder.getContext().setAuthentication(
                    new UsernamePasswordAuthenticationToken(utilisateur, null, autorites));
            jetons.enregistrerActivite(empreinte);
            chaine.doFilter(requete, reponse);
        } catch (ExceptionMetier exception) {
            ecriveur.ecrire(reponse, exception);
        } catch (Exception exception) {
            LOG.error("Echec d'authentification [{}]", com.gstock.api.commun.erreur.FiltreCorrelationId.courant(), exception);
            try {
                ecriveur.ecrire(reponse, ExceptionMetier.de(CodeErreur.ERREUR_INTERNE));
            } catch (IOException e) {
                LOG.error("Impossible d'ecrire la reponse d'erreur", e);
            }
        } finally {
            SecurityContextHolder.clearContext();
        }
    }

}
