package com.gstock.api.administration.securite;

import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

/** Relit les droits et perimetres d'un utilisateur depuis la base, a chaque authentification. */
@Service
public class ChargeurUtilisateur {

    private final JdbcTemplate jdbc;

    public ChargeurUtilisateur(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public UtilisateurConnecte charger(UUID id, String identifiant, String nomComplet) {
        Set<String> permissions = new HashSet<>(jdbc.queryForList("""
                SELECT DISTINCT p.code
                FROM utilisateur_role ur
                JOIN role_permission rp ON rp.role_id = ur.role_id
                JOIN permission p ON p.code = rp.permission_code
                WHERE ur.utilisateur_id = ?
                """, String.class, id));
        Set<String> roles = new HashSet<>(jdbc.queryForList("""
                SELECT r.nom
                FROM utilisateur_role ur
                JOIN role r ON r.id = ur.role_id
                WHERE ur.utilisateur_id = ?
                """, String.class, id));
        return new UtilisateurConnecte(
                id, identifiant.strip().toLowerCase(Locale.ROOT), nomComplet,
                roles, permissions,
                uuids("SELECT depot_id FROM utilisateur_depot WHERE utilisateur_id = ?", id),
                uuids("SELECT caisse_id FROM utilisateur_caisse WHERE utilisateur_id = ?", id));
    }

    private Set<UUID> uuids(String sql, UUID id) {
        return new HashSet<>(jdbc.query(sql, (rs, ligne) -> rs.getObject(1, UUID.class), id));
    }
}
