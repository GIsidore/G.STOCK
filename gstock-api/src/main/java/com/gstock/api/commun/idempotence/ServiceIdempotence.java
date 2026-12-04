package com.gstock.api.commun.idempotence;

import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;
import com.gstock.api.commun.erreur.ChampInvalide;
import com.gstock.api.commun.erreur.CodeErreur;
import com.gstock.api.commun.erreur.ExceptionMetier;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.time.Instant;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * RG-GEN-006 : une cle identique avec le meme contenu renvoie la reponse precedente ;
 * avec un contenu different, erreur IDEMPOTENCE_CONFLIT. Seules les reponses reussies sont
 * mises en cache, donc une requete refusee peut etre renvoyee avec la meme cle.
 * Le cache ne dure que 24 heures ; la garantie permanente de creation est RG-GEN-013 (UUID v7 client).
 */
@Service
public class ServiceIdempotence {

    private final JdbcTemplate jdbc;
    private final ObjectMapper objectMapper;

    public ServiceIdempotence(JdbcTemplate jdbc, ObjectMapper objectMapper) {
        this.jdbc = jdbc;
        this.objectMapper = objectMapper;
    }

    public String empreinte(String contexte, Object[] arguments) {
        try {
            byte[] donnees = objectMapper.writeValueAsBytes(new Signature(contexte, arguments));
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(donnees));
        } catch (JacksonException e) {
            throw ExceptionMetier.de(CodeErreur.REQUETE_INVALIDE);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 indisponible", e);
        }
    }

    /** Reserve la cle ou renvoie la reponse precedente. Transaction propre : la reservation survive a un echec metier. */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public Optional<String> reserver(String cle, String empreinte) {
        verifierCle(cle);
        List<LigneClef> lignes = jdbc.query("""
                SELECT empreinte_requete, reponse::text, cree_le
                FROM cle_idempotence WHERE cle = ?
                """, (rs, rangee) -> new LigneClef(
                        rs.getString("empreinte_requete"),
                        rs.getString("reponse"),
                        rs.getTimestamp("cree_le").toInstant()),
                cle);
        if (!lignes.isEmpty()) {
            LigneClef ligne = lignes.getFirst();
            boolean perimee = Duration.between(ligne.creeLe(), Instant.now()).toHours() >= 24;
            if (!ligne.empreinte().equals(empreinte) && !perimee) {
                throw ExceptionMetier.de(CodeErreur.IDEMPOTENCE_CONFLIT);
            }
            if (ligne.reponse() != null && !perimee) {
                return Optional.of(ligne.reponse());
            }
            // Ancienne reponse perimee ou tentative precedente refusee : la place est liberee.
            jdbc.update("DELETE FROM cle_idempotence WHERE cle = ?", cle);
        }
        jdbc.update("""
                INSERT INTO cle_idempotence(cle, empreinte_requete) VALUES (?, ?)
                """, cle, empreinte);
        return Optional.empty();
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void enregistrerReponse(String cle, String reponseJson) {
        jdbc.update("UPDATE cle_idempotence SET reponse = ?::jsonb WHERE cle = ?", reponseJson, cle);
    }

    /** Appele quand l'operation a echoue : la meme cle pourra etre reutilisee. */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void abandonner(String cle) {
        jdbc.update("DELETE FROM cle_idempotence WHERE cle = ? AND reponse IS NULL", cle);
    }

    private void verifierCle(String cle) {
        if (cle == null || !cle.matches("[A-Za-z0-9._-]{1,200}")) {
            throw ExceptionMetier.avecDetails(CodeErreur.VALIDATION_ECHEC, Map.of(
                    "champs", List.of(new ChampInvalide("Idempotency-Key", "La clé est absente ou invalide."))));
        }
    }

    private record Signature(String contexte, Object[] arguments) {
    }

    private record LigneClef(String empreinte, String reponse, Instant creeLe) {
    }
}
