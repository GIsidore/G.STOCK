package com.gstock.api.commun.autorisation;

import com.gstock.api.administration.securite.UtilisateurConnecte;
import com.gstock.api.commun.IdentiteCourante;
import com.gstock.api.commun.erreur.CodeErreur;
import com.gstock.api.commun.erreur.ExceptionMetier;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * RG-SEC-006 et RG-SEC-013 : vérification BCrypt et permission de l'approbateur dans la transaction
 * de l'opération, distincteté du demandeur, trace immuable et refus de rejeu du bloc sur une autre
 * opération. Aucun mot de passe ni empreinte du bloc n'est conservé.
 */
@Service
public class ServiceAutorisationSurPlace {

    private record Approbateur(UUID id, String hash, boolean actif) {
    }

    private record Trace(UUID id, UUID idObjet, String valeurs) {
    }

    private final JdbcTemplate jdbc;
    private final PasswordEncoder encodeur;

    public ServiceAutorisationSurPlace(JdbcTemplate jdbc, PasswordEncoder encodeur) {
        this.jdbc = jdbc;
        this.encodeur = encodeur;
    }

    @Transactional
    public UUID verifier(BlocAutorisation bloc, String typeAction, String typeObjet, UUID idObjet,
            String permission, String valeursOperation) {
        if (bloc == null || estVide(bloc.identifiant()) || estVide(bloc.motDePasse())
                || estVide(bloc.motif())) {
            throw ExceptionMetier.de(CodeErreur.AUTORISATION_REQUISE);
        }
        UtilisateurConnecte demandeur = IdentiteCourante.obtenir();
        String identifiant = bloc.identifiant().strip().toLowerCase(Locale.ROOT);
        Approbateur approbateur = jdbc.query("""
                SELECT id, mot_de_passe_hache, actif FROM utilisateur WHERE identifiant = ?
                """, rs -> {
                    if (!rs.next()) {
                        throw ExceptionMetier.de(CodeErreur.AUTORISATION_INVALIDE);
                    }
                    return new Approbateur(UUID.fromString(rs.getString("id")),
                            rs.getString("mot_de_passe_hache"), rs.getBoolean("actif"));
                }, identifiant);
        if (!approbateur.actif() || !encodeur.matches(bloc.motDePasse(), approbateur.hash())) {
            throw ExceptionMetier.de(CodeErreur.AUTORISATION_INVALIDE);
        }
        // En V1 l'auto-autorisation n'est admise que si l'approbateur est le seul propriétaire :
        // les données de référence comportent au moins le responsable, donc elle reste interdite.
        if (approbateur.id().equals(demandeur.id())) {
            throw ExceptionMetier.de(CodeErreur.AUTORISATION_INVALIDE);
        }
        Boolean habilite = jdbc.queryForObject("""
                SELECT EXISTS(
                    SELECT 1 FROM utilisateur_role ur
                    JOIN role_permission rp ON rp.role_id = ur.role_id
                    WHERE ur.utilisateur_id = ? AND rp.permission_code = ?
                )
                """, Boolean.class, approbateur.id(), permission);
        if (!Boolean.TRUE.equals(habilite)) {
            throw ExceptionMetier.de(CodeErreur.AUTORISATION_INVALIDE);
        }

        List<Trace> precedentes = jdbc.query("""
                SELECT id, id_objet, valeurs_operation FROM autorisation_sur_place
                WHERE approbateur_id = ? AND demandeur_id = ? AND motif = ? AND type_action = ?
                """, (rs, rangee) -> new Trace(UUID.fromString(rs.getString("id")),
                (UUID) rs.getObject("id_objet"), rs.getString("valeurs_operation")),
                approbateur.id(), demandeur.id(), bloc.motif(), typeAction);
        for (Trace trace : precedentes) {
            if (memeOperation(trace, idObjet, valeursOperation)) {
                return trace.id();
            }
        }
        if (!precedentes.isEmpty()) {
            throw ExceptionMetier.de(CodeErreur.AUTORISATION_REQUISE);
        }

        UUID id = jdbc.queryForObject("SELECT uuidv7()", UUID.class);
        jdbc.update("""
                INSERT INTO autorisation_sur_place (id, type_action, type_objet, id_objet,
                                                    valeurs_operation, motif, demandeur_id,
                                                    approbateur_id, permission_requise, auto_autorisation)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, FALSE)
                """, id, typeAction, typeObjet, idObjet, valeursOperation, bloc.motif(),
                demandeur.id(), approbateur.id(), permission);
        return id;
    }

    private static boolean memeOperation(Trace trace, UUID idObjet, String valeurs) {
        if (trace.idObjet() == null ? idObjet != null : !trace.idObjet().equals(idObjet)) {
            return false;
        }
        return trace.valeurs() == null ? valeurs == null : trace.valeurs().equals(valeurs);
    }

    private static boolean estVide(String valeur) {
        return valeur == null || valeur.isBlank();
    }
}
