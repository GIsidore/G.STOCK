package com.gstock.api.administration.securite;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

/**
 * RG-SEC-004 : jeton opaque d'au moins 256 bits, stocke HACHE en base, revocable immediatement.
 * Le jeton clair n'existe que dans la reponse de connexion et dans l'en-tete du client.
 */
@Service
public class JetonService {

    private static final int OCTETS_JETON = 32;

    private final JdbcTemplate jdbc;
    private final SecureRandom hasard = new SecureRandom();

    public JetonService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public String genererJeton() {
        byte[] octets = new byte[OCTETS_JETON];
        hasard.nextBytes(octets);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(octets);
    }

    public String hacher(String jeton) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(jeton.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 indisponible", e);
        }
    }

    /** Etat minimal du jeton, relu a chaque requete : desactivation et revocation sont immediates. */
    public Optional<SessionLue> lireSession(String jetonHache) {
        return jdbc.query("""
                SELECT s.utilisateur_id, s.derniere_activite, s.revoquee_le,
                       u.identifiant, u.nom_complet, u.actif
                FROM session_utilisateur s
                JOIN utilisateur u ON u.id = s.utilisateur_id
                WHERE s.jeton_hache = ?
                """, (rs, ligne) -> new SessionLue(
                        rs.getObject("utilisateur_id", UUID.class),
                        rs.getString("identifiant"),
                        rs.getString("nom_complet"),
                        rs.getBoolean("actif"),
                        rs.getTimestamp("derniere_activite").toInstant(),
                        rs.getTimestamp("revoquee_le") == null ? null : rs.getTimestamp("revoquee_le").toInstant()),
                jetonHache).stream().findFirst();
    }

    /** Ecriture throttlee : au plus une mise a jour par minute et par session. */
    public void enregistrerActivite(String jetonHache) {
        jdbc.update("""
                UPDATE session_utilisateur
                SET derniere_activite = CURRENT_TIMESTAMP
                WHERE jeton_hache = ? AND derniere_activite < CURRENT_TIMESTAMP - make_interval(mins => 1)
                """, jetonHache);
    }

    public void revoquer(String jetonHache) {
        jdbc.update("""
                UPDATE session_utilisateur SET revoquee_le = CURRENT_TIMESTAMP
                WHERE jeton_hache = ? AND revoquee_le IS NULL
                """, jetonHache);
    }

    public record SessionLue(
            UUID utilisateurId,
            String identifiant,
            String nomComplet,
            boolean actif,
            Instant derniereActivite,
            Instant revoqueeLe) {
    }
}
