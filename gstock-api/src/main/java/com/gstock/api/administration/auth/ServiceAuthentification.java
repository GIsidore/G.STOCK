package com.gstock.api.administration.auth;

import com.gstock.api.administration.auth.dto.ConnexionRequete;
import com.gstock.api.administration.auth.dto.ConnexionReponse;
import com.gstock.api.administration.auth.dto.UtilisateurCourantReponse;
import com.gstock.api.administration.parametrage.ServiceParametre;
import com.gstock.api.administration.securite.ChargeurUtilisateur;
import com.gstock.api.administration.securite.JetonService;
import com.gstock.api.administration.securite.UtilisateurConnecte;
import com.gstock.api.commun.erreur.CodeErreur;
import com.gstock.api.commun.erreur.ExceptionMetier;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Connexion par jeton opaque (RG-SEC-003 et RG-SEC-004).
 * Les echecs sont enregistres dans la transaction puis l'exception est levee APRES commit :
 * sinon l'increment des tentatives serait annule par le rollback.
 */
@Service
public class ServiceAuthentification {

    private final JdbcTemplate jdbc;
    private final PasswordEncoder encodeur;
    private final JetonService jetons;
    private final ChargeurUtilisateur chargeur;
    private final ServiceParametre parametres;
    private final TransactionTemplate transactions;

    public ServiceAuthentification(JdbcTemplate jdbc, PasswordEncoder encodeur, JetonService jetons,
                                   ChargeurUtilisateur chargeur, ServiceParametre parametres,
                                   PlatformTransactionManager gestionnaireTransactions) {
        this.jdbc = jdbc;
        this.encodeur = encodeur;
        this.jetons = jetons;
        this.chargeur = chargeur;
        this.parametres = parametres;
        this.transactions = new TransactionTemplate(gestionnaireTransactions);
    }

    public ConnexionReponse connexion(ConnexionRequete requete) {
        ResultatConnexion resultat = transactions.execute(status -> tenter(requete));
        if (resultat.erreur() != null) {
            throw resultat.erreur();
        }
        return resultat.reponse();
    }

    private ResultatConnexion tenter(ConnexionRequete requete) {
        String identifiant = requete.identifiant().strip().toLowerCase(Locale.ROOT);
        List<UtilisateurLue> trouves = jdbc.query("""
                SELECT id, mot_de_passe_hache, actif, tentatives_echouees, verrou_jusqua
                FROM utilisateur WHERE identifiant = ?
                """, (rs, ligne) -> new UtilisateurLue(
                        rs.getObject("id", UUID.class),
                        rs.getString("mot_de_passe_hache"),
                        rs.getBoolean("actif"),
                        rs.getInt("tentatives_echouees"),
                        rs.getTimestamp("verrou_jusqua") == null
                                ? null : rs.getTimestamp("verrou_jusqua").toInstant()),
                identifiant);
        if (trouves.isEmpty()) {
            return new ResultatConnexion(null, ExceptionMetier.de(CodeErreur.IDENTIFIANTS_INVALIDES));
        }
        UtilisateurLue utilisateur = trouves.getFirst();
        if (utilisateur.verrouJusqua() != null && utilisateur.verrouJusqua().isAfter(Instant.now())) {
            return new ResultatConnexion(null, ExceptionMetier.avecDetails(
                    CodeErreur.COMPTE_VERROUILLE, Map.of("debloqueA", utilisateur.verrouJusqua().toString())));
        }
        if (!encodeur.matches(requete.motDePasse(), utilisateur.motDePasseHache())) {
            int maximum = parametres.lireEntier("TENTATIVES_CONNEXION", 5);
            int tentatives = utilisateur.tentativesEchouees() + 1;
            if (tentatives >= maximum) {
                int minutes = parametres.lireEntier("DUREE_VERROUILLAGE_MINUTES", 15);
                jdbc.update("""
                        UPDATE utilisateur
                        SET tentatives_echouees = ?,
                            verrou_jusqua = CURRENT_TIMESTAMP + make_interval(mins => ?)
                        WHERE id = ?
                        """, tentatives, minutes, utilisateur.id());
                return new ResultatConnexion(null, ExceptionMetier.de(CodeErreur.COMPTE_VERROUILLE));
            }
            jdbc.update("UPDATE utilisateur SET tentatives_echouees = ? WHERE id = ?",
                    tentatives, utilisateur.id());
            return new ResultatConnexion(null, ExceptionMetier.de(CodeErreur.IDENTIFIANTS_INVALIDES));
        }
        if (!utilisateur.actif()) {
            return new ResultatConnexion(null, ExceptionMetier.de(CodeErreur.PERMISSION_REFUSEE));
        }

        jdbc.update("UPDATE utilisateur SET tentatives_echouees = 0, verrou_jusqua = NULL WHERE id = ?",
                utilisateur.id());
        String jeton = jetons.genererJeton();
        jdbc.update("""
                INSERT INTO session_utilisateur(id, utilisateur_id, jeton_hache)
                VALUES (uuidv7(), ?, ?)
                """, utilisateur.id(), jetons.hacher(jeton));

        UtilisateurConnecte connecte = chargeur.charger(utilisateur.id(), identifiant,
                nomComplet(utilisateur.id()));
        int expiration = parametres.lireEntier("EXPIRATION_INACTIVITE_MINUTES", 30);
        return new ResultatConnexion(new ConnexionReponse(
                jeton, "Bearer", expiration, UtilisateurCourantReponse.depuis(connecte)), null);
    }

    private String nomComplet(UUID id) {
        return jdbc.queryForObject("SELECT nom_complet FROM utilisateur WHERE id = ?", String.class, id);
    }

    /** Revoque immediatement la session courante (RG-SEC-004). */
    public void deconnexion(String jeton) {
        if (jeton != null && jeton.toLowerCase(Locale.ROOT).startsWith("bearer ")) {
            jetons.revoquer(jetons.hacher(jeton.substring(7).trim()));
        }
    }

    public UtilisateurCourantReponse moi(UtilisateurConnecte utilisateur) {
        return UtilisateurCourantReponse.depuis(utilisateur);
    }

    private record UtilisateurLue(UUID id, String motDePasseHache, boolean actif,
                                  int tentativesEchouees, Instant verrouJusqua) {
    }

    private record ResultatConnexion(ConnexionReponse reponse, ExceptionMetier erreur) {
    }
}
