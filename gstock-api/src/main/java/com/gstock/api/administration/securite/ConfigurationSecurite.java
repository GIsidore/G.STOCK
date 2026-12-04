package com.gstock.api.administration.securite;

import com.gstock.api.administration.parametrage.ServiceParametre;
import com.gstock.api.commun.erreur.CodeErreur;
import com.gstock.api.commun.erreur.EcriveurErreur;
import com.gstock.api.commun.erreur.ExceptionMetier;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.security.web.savedrequest.NullRequestCache;

/**
 * RG-SEC-001 et RG-SEC-004 : permissions verifiees cote serveur, jeton opaque sans session HTTP,
 * CSRF inutile (aucun cookie d'authentification), permissions chargees a chaque requete.
 */
@Configuration
@EnableMethodSecurity
public class ConfigurationSecurite {

    @Bean
    public PasswordEncoder encodeurMotDePasse() {
        // BCrypt correctement configure : force 12, jamais le defaut 10 (RG-SEC-003).
        return new BCryptPasswordEncoder(12);
    }

    @Bean
    public SecurityFilterChain chaineDeSecurite(
            HttpSecurity http,
            JetonService jetons,
            ChargeurUtilisateur chargeur,
            EcriveurErreur ecriveur,
            ServiceParametre parametres) throws Exception {

        var filtreJeton = new FiltreAuthentificationBearer(
                jetons, ecriveur, chargeur, parametres.lireEntier("EXPIRATION_INACTIVITE_MINUTES", 30));

        http
                .csrf(csrf -> csrf.disable())
                .cors(cors -> cors.disable())
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .requestCache(cache -> cache.requestCache(new NullRequestCache()))
                .exceptionHandling(exceptions -> exceptions
                        .authenticationEntryPoint((requete, reponse, e) ->
                                ecriveur.ecrire(reponse, ExceptionMetier.de(CodeErreur.SESSION_EXPIREE)))
                        .accessDeniedHandler((requete, reponse, e) ->
                                ecriveur.ecrire(reponse, ExceptionMetier.de(CodeErreur.PERMISSION_REFUSEE))))
                .authorizeHttpRequests(auto -> auto
                        .requestMatchers(HttpMethod.POST, "/api/v1/auth/login").permitAll()
                        .requestMatchers("/actuator/health", "/actuator/health/**").permitAll()
                        .requestMatchers("/v3/api-docs", "/v3/api-docs/**",
                                "/swagger-ui.html", "/swagger-ui/**").permitAll()
                        .requestMatchers("/error").permitAll()
                        .anyRequest().authenticated())
                .addFilterBefore(filtreJeton, UsernamePasswordAuthenticationFilter.class);

        return http.build();
    }
}
