package com.gstock.api.lecture;

import com.gstock.api.administration.securite.UtilisateurConnecte;
import com.gstock.api.lecture.dto.AchatListe;
import com.gstock.api.lecture.dto.CategorieCommercialeListe;
import com.gstock.api.lecture.dto.CategorieListe;
import com.gstock.api.lecture.dto.ClientListe;
import com.gstock.api.lecture.dto.DepotListe;
import com.gstock.api.lecture.dto.FournisseurListe;
import com.gstock.api.lecture.dto.LigneAchatListe;
import com.gstock.api.lecture.dto.LigneVenteListe;
import com.gstock.api.lecture.dto.ModePaiementListe;
import com.gstock.api.lecture.dto.ProduitListe;
import com.gstock.api.lecture.dto.SessionCaisseListe;
import com.gstock.api.lecture.dto.UniteListe;
import com.gstock.api.lecture.dto.VenteListe;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Lectures utiles aux écrans ; le backend reste la seule autorité sur les données affichées. */
@Service
@Transactional(readOnly = true)
public class ServiceLecture {

    private final JdbcTemplate jdbc;

    public ServiceLecture(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public List<ProduitListe> produits() {
        return jdbc.query("""
                SELECT id, code, nom, type, prix_standard, actif FROM produit
                WHERE archive = FALSE ORDER BY nom, code
                """, (rs, i) -> new ProduitListe(
                rs.getObject("id", UUID.class), rs.getString("code"), rs.getString("nom"),
                rs.getString("type"), rs.getBigDecimal("prix_standard"), rs.getBoolean("actif")));
    }

    public List<ClientListe> clients() {
        return jdbc.query("""
                SELECT id, code, nom, plafond_credit FROM client WHERE actif ORDER BY nom, code
                """, (rs, i) -> new ClientListe(
                rs.getObject("id", UUID.class), rs.getString("code"), rs.getString("nom"),
                rs.getBigDecimal("plafond_credit")));
    }

    public List<CategorieListe> categoriesProduit() {
        return jdbc.query("SELECT id, nom FROM categorie_produit ORDER BY nom",
                (rs, i) -> new CategorieListe(
                        rs.getObject("id", UUID.class), rs.getString("nom")));
    }

    public List<UniteListe> unitesMesure() {
        return jdbc.query("SELECT id, code, libelle, precision_decimales FROM unite_mesure ORDER BY libelle",
                (rs, i) -> new UniteListe(
                        rs.getObject("id", UUID.class), rs.getString("code"), rs.getString("libelle"),
                        rs.getInt("precision_decimales")));
    }

    public List<CategorieCommercialeListe> categoriesCommerciales() {
        return jdbc.query("SELECT id, nom FROM categorie_commerciale ORDER BY nom",
                (rs, i) -> new CategorieCommercialeListe(
                        rs.getObject("id", UUID.class), rs.getString("nom")));
    }

    public List<DepotListe> depots() {
        return jdbc.query("""
                SELECT id, code, nom, actif FROM depot ORDER BY nom, code
                """, (rs, i) -> new DepotListe(
                rs.getObject("id", UUID.class), rs.getString("code"), rs.getString("nom"),
                rs.getBoolean("actif")));
    }

    public List<FournisseurListe> fournisseurs() {
        return jdbc.query("""
                SELECT id, code, nom, actif FROM fournisseur WHERE actif ORDER BY nom, code
                """, (rs, i) -> new FournisseurListe(
                rs.getObject("id", UUID.class), rs.getString("code"), rs.getString("nom"),
                rs.getBoolean("actif")));
    }

    public List<ModePaiementListe> modesPaiement() {
        return jdbc.query("""
                SELECT code, libelle, especes, reference_obligatoire, actif FROM mode_paiement
                WHERE actif ORDER BY libelle
                """, (rs, i) -> new ModePaiementListe(
                rs.getString("code"), rs.getString("libelle"), rs.getBoolean("especes"),
                rs.getBoolean("reference_obligatoire"), rs.getBoolean("actif")));
    }

    public List<AchatListe> achats() {
        return jdbc.query("""
                SELECT a.id, a.numero, a.statut, a.total, a.nom_fournisseur_copie
                FROM achat a ORDER BY a.cree_le DESC, a.numero DESC
                """, (rs, i) -> new AchatListe(
                rs.getObject("id", UUID.class), rs.getString("numero"), rs.getString("statut"),
                rs.getBigDecimal("total"), rs.getString("nom_fournisseur_copie")));
    }

    public List<LigneAchatListe> lignesAchat(UUID achatId) {
        return jdbc.query("""
                SELECT id, produit_id, quantite_commandee, quantite_recue, prix_unitaire
                FROM ligne_achat WHERE achat_id = ? ORDER BY produit_id
                """, (rs, i) -> new LigneAchatListe(
                rs.getObject("id", UUID.class), rs.getObject("produit_id", UUID.class),
                rs.getBigDecimal("quantite_commandee"), rs.getBigDecimal("quantite_recue"),
                rs.getBigDecimal("prix_unitaire")), achatId);
    }

    /** RG-SEC-003 : un utilisateur limité à des dépôts ne voit que les ventes de son périmètre. */
    public List<VenteListe> ventes(UtilisateurConnecte utilisateur) {
        Set<UUID> depots = utilisateur.depots();
        String sql = """
                SELECT v.id, v.client_id, v.numero, v.statut, v.mode_reglement, v.total,
                       to_char(v.cree_le AT TIME ZONE 'UTC', 'YYYY-MM-DD"T"HH24:MI:SS"Z"') AS cree_le
                FROM vente v
                """;
        if (depots.isEmpty()) {
            return jdbc.query(sql + " ORDER BY v.cree_le DESC, v.numero DESC",
                    (rs, i) -> lireVente(rs));
        }
        return jdbc.query(sql + """
                WHERE EXISTS (SELECT 1 FROM ligne_vente l
                              WHERE l.vente_id = v.id AND l.depot_id IN (""" + marqueurs(depots.size()) + ")) "
                + " ORDER BY v.cree_le DESC, v.numero DESC",
                (rs, i) -> lireVente(rs), depots.toArray());
    }

    private VenteListe lireVente(ResultSet rs) throws SQLException {
        return new VenteListe(
                rs.getObject("id", UUID.class), rs.getObject("client_id", UUID.class),
                rs.getString("numero"), rs.getString("statut"), rs.getString("mode_reglement"),
                rs.getBigDecimal("total"), rs.getString("cree_le"));
    }

    /** Une ligne hors périmètre n'est pas renvoyée : l'écran ne peut pas la sélectionner. */
    public List<LigneVenteListe> lignesVente(UUID venteId, UtilisateurConnecte utilisateur) {
        Set<UUID> depots = utilisateur.depots();
        String sql = """
                SELECT id, produit_id, depot_id, quantite_base, net, quantite_livree
                FROM ligne_vente WHERE vente_id = ?
                """;
        List<Object> parametres = new ArrayList<>();
        parametres.add(venteId);
        if (!depots.isEmpty()) {
            sql += " AND depot_id IN (" + marqueurs(depots.size()) + ")";
            parametres.addAll(depots);
        }
        sql += " ORDER BY produit_id";
        return jdbc.query(sql, (rs, i) -> new LigneVenteListe(
                rs.getObject("id", UUID.class), rs.getObject("produit_id", UUID.class),
                rs.getObject("depot_id", UUID.class), rs.getBigDecimal("quantite_base"),
                rs.getBigDecimal("net"), rs.getBigDecimal("quantite_livree")),
                parametres.toArray());
    }

    /** RG-CAI-001 : une seule session ouverte par caisse ; le périmètre est vérifié côté serveur. */
    public List<SessionCaisseListe> sessionsCaisse(UtilisateurConnecte utilisateur) {
        Set<UUID> caisses = utilisateur.caisses();
        String sql = """
                SELECT s.id, s.caisse_id, s.fond_initial,
                       to_char(s.ouverte_le AT TIME ZONE 'UTC', 'YYYY-MM-DD"T"HH24:MI:SS"Z"') AS ouverte_le
                FROM session_caisse s WHERE s.statut = 'OUVERTE'
                """;
        if (caisses.isEmpty()) {
            return jdbc.query(sql + " ORDER BY s.ouverte_le DESC",
                    (rs, i) -> new SessionCaisseListe(
                            rs.getObject("id", UUID.class), rs.getObject("caisse_id", UUID.class),
                            rs.getBigDecimal("fond_initial"), rs.getString("ouverte_le")));
        }
        return jdbc.query(sql + " AND s.caisse_id IN (" + marqueurs(caisses.size()) + ")"
                        + " ORDER BY s.ouverte_le DESC",
                (rs, i) -> new SessionCaisseListe(
                        rs.getObject("id", UUID.class), rs.getObject("caisse_id", UUID.class),
                        rs.getBigDecimal("fond_initial"), rs.getString("ouverte_le")),
                caisses.toArray());
    }

    private static String marqueurs(int nombre) {
        return String.join(",", Collections.nCopies(nombre, "?"));
    }
}
