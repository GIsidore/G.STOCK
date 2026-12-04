package com.gstock.api.paiements;

import com.gstock.api.administration.securite.UtilisateurConnecte;
import com.gstock.api.commun.IdentiteCourante;
import com.gstock.api.commun.audit.JournalAuditService;
import com.gstock.api.commun.erreur.CodeErreur;
import com.gstock.api.commun.erreur.ExceptionMetier;
import com.gstock.api.commun.outbox.EvenementOutboxService;
import com.gstock.api.commun.validation.Decimales;
import com.gstock.api.commun.validation.Documents;
import com.gstock.api.paiements.dto.PaiementRequete;
import com.gstock.api.paiements.dto.PaiementReponse;
import com.gstock.api.paiements.dto.VerificationRequete;
import com.gstock.api.paiements.dto.VerificationReponse;
import java.math.BigDecimal;
import java.util.Locale;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * RG-PAI : l'argent reçu est affecté au dû désigné, l'excédent devient une avance client
 * (jamais du chiffre d'affaires), et la vérification mobile money est faite par un second acteur.
 */
@Service
public class ServicePaiement {

    private record Mode(String code, boolean especes, boolean referenceObligatoire) {
    }

    private final JdbcTemplate jdbc;
    private final JournalAuditService audit;
    private final EvenementOutboxService outbox;

    public ServicePaiement(JdbcTemplate jdbc, JournalAuditService audit, EvenementOutboxService outbox) {
        this.jdbc = jdbc;
        this.audit = audit;
        this.outbox = outbox;
    }

    @Transactional
    public PaiementReponse enregistrer(PaiementRequete requete) {
        Documents.exigerUuidV7(requete.id(), "id");
        UtilisateurConnecte auteur = IdentiteCourante.obtenir();
        if (existe("SELECT EXISTS(SELECT 1 FROM paiement_client WHERE id = ?)", requete.id())) {
            throw Decimales.invalide("id", "Ce paiement existe deja.");
        }
        if (requete.venteId() == null && requete.soldeInitialId() == null) {
            throw Decimales.invalide("venteId", "Un paiement doit designer une vente ou un solde d'ouverture.");
        }
        if (requete.venteId() != null && requete.soldeInitialId() != null) {
            throw Decimales.invalide("soldeInitialId", "Un paiement n'affecte qu'une seule cible.");
        }

        Mode mode = jdbc.query("""
                SELECT code, especes, reference_obligatoire FROM mode_paiement WHERE code = ? AND actif
                """, rs -> {
                    if (!rs.next()) {
                        throw Decimales.invalide("modePaiementCode", "Ce mode de paiement n'est pas actif.");
                    }
                    return new Mode(rs.getString("code"), rs.getBoolean("especes"),
                            rs.getBoolean("reference_obligatoire"));
                }, requete.modePaiementCode().trim());

        String reference = normaliser(requete.reference());
        if (mode.referenceObligatoire() && reference == null) {
            throw Decimales.invalide("reference", "Une reference est obligatoire pour ce mode.");
        }
        if (reference != null && existe("""
                SELECT EXISTS(SELECT 1 FROM paiement_client
                              WHERE mode_paiement_code = ? AND reference_normalisee = ?)
                """, mode.code(), reference)) {
            throw ExceptionMetier.de(CodeErreur.REFERENCE_PAIEMENT_DUPLIQUEE);
        }

        BigDecimal recu = Decimales.lire(requete.montantRecu(), "montantRecu", 2, true);
        BigDecimal restant = verrouillerCible(requete);
        BigDecimal impute = Decimales.montant(recu.min(restant));
        BigDecimal avance = Decimales.montant(recu.subtract(impute));
        UUID saisiPar = requete.saisiPar() == null ? auteur.id() : requete.saisiPar();

        UUID session = null;
        if (mode.especes()) {
            session = jdbc.queryForList("""
                    SELECT id FROM session_caisse WHERE statut = 'OUVERTE' FOR UPDATE
                    """, UUID.class).stream().findFirst()
                    .orElseThrow(() -> ExceptionMetier.de(CodeErreur.SESSION_CAISSE_FERMEE));
        }

        jdbc.update("""
                INSERT INTO paiement_client (id, client_id, mode_paiement_code, montant_recu,
                                             montant_impute, operateur, reference_normalisee,
                                             numero_payeur, date_operation, saisi_par, vente_id,
                                             session_caisse_id)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, COALESCE(?::timestamptz, NOW()), ?, ?, ?)
                """, requete.id(), requete.clientId(), mode.code(), recu, impute, requete.operateur(),
                reference, requete.numeroPayeur(), requete.dateOperation(), saisiPar,
                requete.venteId(), session);

        jdbc.update("""
                INSERT INTO affectation_paiement (id, paiement_id, vente_id, solde_initial_id, montant)
                VALUES (uuidv7(), ?, ?, ?, ?)
                """, requete.id(), requete.venteId(), requete.soldeInitialId(), impute);

        if (avance.signum() > 0 && requete.clientId() != null) {
            jdbc.update("""
                    INSERT INTO credit_client (id, client_id, type, montant_initial, montant_restant, paiement_id)
                    VALUES (uuidv7(), ?, 'AVANCE', ?, ?, ?)
                    """, requete.clientId(), avance, avance, requete.id());
        }
        if (session != null) {
            jdbc.update("""
                    INSERT INTO operation_caisse (id, session_caisse_id, type, montant, paiement_client_id)
                    VALUES (uuidv7(), ?, 'ENCAISSEMENT', ?, ?)
                    """, session, recu, requete.id());
        }

        audit.enregistrer("PAIEMENT_CLIENT_ENREGISTRE", "PAIEMENT_CLIENT", requete.id(), "",
                impute.toPlainString(), "Encaissement impute et eventuelle avance client");
        outbox.enregistrer("PAIEMENT_CLIENT_ENREGISTRE",
                "{\"paiementId\":\"" + requete.id() + "\",\"montantImpute\":\"" + impute.toPlainString()
                        + "\",\"avance\":\"" + avance.toPlainString() + "\"}");
        String verification = jdbc.queryForObject(
                "SELECT statut_verification FROM paiement_client WHERE id = ?", String.class, requete.id());
        return new PaiementReponse(requete.id(), mode.code(), verification, recu.toPlainString(),
                impute.toPlainString(), "0.00", avance.toPlainString());
    }

    @Transactional
    public VerificationReponse verifier(UUID paiementId, VerificationRequete requete) {
        var paiement = jdbc.query("""
                SELECT saisi_par, mode_paiement_code, statut_verification
                FROM paiement_client WHERE id = ? FOR UPDATE
                """, rs -> {
                    if (!rs.next()) {
                        throw ExceptionMetier.de(CodeErreur.RESSOURCE_INTROUVABLE);
                    }
                    return new Verif(UUID.fromString(rs.getString("saisi_par")),
                            rs.getString("mode_paiement_code"), rs.getString("statut_verification"));
                }, paiementId);
        if (paiement.saisiPar().equals(requete.verificateurId())) {
            throw ExceptionMetier.de(CodeErreur.VERIFICATEUR_IDENTIQUE);
        }
        if (!"DECLARE".equals(paiement.statut())) {
            throw ExceptionMetier.de(CodeErreur.TRANSITION_INTERDITE);
        }
        Boolean actif = jdbc.queryForObject("""
                SELECT EXISTS(
                    SELECT 1 FROM utilisateur u
                    JOIN utilisateur_role ur ON ur.utilisateur_id = u.id
                    JOIN role_permission rp ON rp.role_id = ur.role_id
                    WHERE u.id = ? AND u.actif AND rp.permission_code = 'PAIEMENT_VERIFIER'
                )
                """, Boolean.class, requete.verificateurId());
        if (!Boolean.TRUE.equals(actif)) {
            throw ExceptionMetier.de(CodeErreur.PERMISSION_REFUSEE);
        }
        jdbc.update("""
                UPDATE paiement_client SET statut_verification = 'VERIFIE', verifie_par = ? WHERE id = ?
                """, requete.verificateurId(), paiementId);
        audit.enregistrer("PAIEMENT_VERIFIE", "PAIEMENT_CLIENT", paiementId, "DECLARE", "VERIFIE",
                "Verification par un second utilisateur");
        return new VerificationReponse(paiementId, "VERIFIE");
    }

    private BigDecimal verrouillerCible(PaiementRequete requete) {
        if (requete.soldeInitialId() != null) {
            BigDecimal montant = jdbc.query("""
                    SELECT montant FROM solde_initial WHERE id = ? FOR UPDATE
                    """, rs -> {
                        if (!rs.next()) {
                            throw ExceptionMetier.de(CodeErreur.RESSOURCE_INTROUVABLE);
                        }
                        return rs.getBigDecimal("montant");
                    }, requete.soldeInitialId());
            BigDecimal deja = jdbc.queryForObject("""
                    SELECT COALESCE(SUM(montant), 0) FROM affectation_paiement WHERE solde_initial_id = ?
                    """, BigDecimal.class, requete.soldeInitialId());
            return Decimales.montant(montant.subtract(deja));
        }
        var vente = jdbc.query("""
                SELECT total FROM vente WHERE id = ? FOR UPDATE
                """, rs -> {
                    if (!rs.next()) {
                        throw ExceptionMetier.de(CodeErreur.RESSOURCE_INTROUVABLE);
                    }
                    return rs.getBigDecimal("total");
                }, requete.venteId());
        BigDecimal reductions = jdbc.queryForObject("""
                SELECT COALESCE(SUM(montant), 0) FROM ajustement_creance WHERE vente_id = ?
                """, BigDecimal.class, requete.venteId());
        BigDecimal deja = jdbc.queryForObject("""
                SELECT COALESCE(SUM(montant), 0) FROM affectation_paiement WHERE vente_id = ?
                """, BigDecimal.class, requete.venteId());
        return Decimales.montant(vente.subtract(reductions).subtract(deja));
    }

    private String normaliser(String reference) {
        if (reference == null || reference.isBlank()) {
            return null;
        }
        return reference.trim().toUpperCase(Locale.ROOT).replaceAll("\\s+", "");
    }

    private boolean existe(String sql, Object... arguments) {
        return Boolean.TRUE.equals(jdbc.queryForObject(sql, Boolean.class, arguments));
    }

    private record Verif(UUID saisiPar, String mode, String statut) {
    }
}
