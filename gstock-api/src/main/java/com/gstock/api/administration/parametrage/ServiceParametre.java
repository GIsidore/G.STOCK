package com.gstock.api.administration.parametrage;

import java.util.Optional;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

/**
 * Lecture des parametres historises. Les valeurs « a fixer avec le pilote » sont des valeurs
 * de developpement conservatrices : aucun code ne les presente comme une decision metier.
 */
@Service
public class ServiceParametre {

    private final JdbcTemplate jdbc;

    public ServiceParametre(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public Optional<String> lire(String cle) {
        return lire(cle, null);
    }

    public Optional<String> lire(String cle, String idCible) {
        String sql = idCible == null
                ? "SELECT valeur FROM parametre WHERE cle = ? AND id_cible IS NULL ORDER BY cree_le DESC LIMIT 1"
                : "SELECT valeur FROM parametre WHERE cle = ? AND id_cible = ? ORDER BY cree_le DESC LIMIT 1";
        return jdbc.query(sql,
                rs -> rs.next() && rs.getString(1) != null ? Optional.of(rs.getString(1)) : Optional.empty(),
                idCible == null ? new Object[]{cle} : new Object[]{cle, idCible});
    }

    public String lireOuDefaut(String cle, String defaut) {
        return lire(cle).orElse(defaut);
    }

    public int lireEntier(String cle, int defaut) {
        return lire(cle).map(value -> {
            try {
                return Integer.parseInt(value.trim());
            } catch (NumberFormatException e) {
                return defaut;
            }
        }).orElse(defaut);
    }
}
