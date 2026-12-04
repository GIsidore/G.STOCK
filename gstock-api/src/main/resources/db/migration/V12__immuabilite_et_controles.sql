-- V12 : regles tenues par la base quand c'est possible (RG-GEN-004, RG-GEN-007 et invariants du modele).
-- Les triggers d'immuabilite refusent UPDATE et DELETE. Les controles metier armes en CONSTRAINT TRIGGER
-- sont DEFERRED : ils s'executent en fin de transaction, donc une operation atomique peut passer par
-- des etats intermediaires temporairement incoherents.

CREATE FUNCTION gstock_refuser_ecriture() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    RAISE EXCEPTION 'Ecriture interdite sur la table immuable %', TG_TABLE_NAME
        USING ERRCODE = 'check_violation';
END $$;

CREATE FUNCTION gstock_refuser_apres_validation() RETURNS trigger LANGUAGE plpgsql AS $$
DECLARE
    v_statut TEXT;
BEGIN
    v_statut := to_jsonb(OLD) ->> TG_ARGV[0];
    IF v_statut = ANY (TG_ARGV[1:]) THEN
        RAISE EXCEPTION 'Ecriture interdite sur % a l etat %', TG_TABLE_NAME, v_statut
            USING ERRCODE = 'check_violation';
    END IF;
    IF TG_OP = 'DELETE' THEN
        RETURN OLD;
    END IF;
    RETURN NEW;
END $$;

CREATE FUNCTION gstock_vente_immuable() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    IF TG_OP = 'DELETE' THEN
        RAISE EXCEPTION 'Une vente ne peut pas etre supprimee' USING ERRCODE = 'check_violation';
    END IF;
    -- Seule transition autorisee apres validation : VALIDEE -> ANNULEE (RG-VTE-011).
    IF OLD.statut = 'VALIDEE' AND NEW.statut = 'ANNULEE' THEN
        RETURN NEW;
    END IF;
    IF OLD.statut IN ('VALIDEE', 'ANNULEE', 'ABANDONNEE') THEN
        IF (to_jsonb(NEW) - 'statut') IS DISTINCT FROM (to_jsonb(OLD) - 'statut') THEN
            RAISE EXCEPTION 'Une vente validee ne peut etre modifiee que pour etre annulee'
                USING ERRCODE = 'check_violation';
        END IF;
    END IF;
    RETURN NEW;
END $$;

-- Tables integralement en ecriture seule.
CREATE TRIGGER tg_mouvement_stock_immuable BEFORE UPDATE OR DELETE ON mouvement_stock
    FOR EACH ROW EXECUTE FUNCTION gstock_refuser_ecriture();
CREATE TRIGGER tg_journal_audit_immuable BEFORE UPDATE OR DELETE ON journal_audit
    FOR EACH ROW EXECUTE FUNCTION gstock_refuser_ecriture();
CREATE TRIGGER tg_autorisation_immuable BEFORE UPDATE OR DELETE ON autorisation_sur_place
    FOR EACH ROW EXECUTE FUNCTION gstock_refuser_ecriture();
CREATE TRIGGER tg_ajustement_immuable BEFORE UPDATE OR DELETE ON ajustement_creance
    FOR EACH ROW EXECUTE FUNCTION gstock_refuser_ecriture();
CREATE TRIGGER tg_facture_immuable BEFORE UPDATE OR DELETE ON facture
    FOR EACH ROW EXECUTE FUNCTION gstock_refuser_ecriture();
CREATE TRIGGER tg_ligne_livraison_immuable BEFORE UPDATE OR DELETE ON ligne_livraison
    FOR EACH ROW EXECUTE FUNCTION gstock_refuser_ecriture();
CREATE TRIGGER tg_operation_caisse_immuable BEFORE UPDATE OR DELETE ON operation_caisse
    FOR EACH ROW EXECUTE FUNCTION gstock_refuser_ecriture();
CREATE TRIGGER tg_cle_idempotence_immuable BEFORE UPDATE OR DELETE ON cle_idempotence
    FOR EACH ROW EXECUTE FUNCTION gstock_refuser_ecriture();

CREATE TRIGGER tg_vente_immuable BEFORE UPDATE OR DELETE ON vente
    FOR EACH ROW EXECUTE FUNCTION gstock_vente_immuable();

-- Documents dont l'etat final interdit toute ecriture.
CREATE TRIGGER tg_devis_immuable BEFORE UPDATE OR DELETE ON devis
    FOR EACH ROW EXECUTE FUNCTION gstock_refuser_apres_validation('statut', 'CONVERTI', 'EXPIRE', 'REFUSE');
CREATE TRIGGER tg_reception_immuable BEFORE UPDATE OR DELETE ON reception
    FOR EACH ROW EXECUTE FUNCTION gstock_refuser_apres_validation('statut', 'VALIDEE');
CREATE TRIGGER tg_transfert_immuable BEFORE UPDATE OR DELETE ON transfert_stock
    FOR EACH ROW EXECUTE FUNCTION gstock_refuser_apres_validation('statut', 'VALIDE');
CREATE TRIGGER tg_inventaire_immuable BEFORE UPDATE OR DELETE ON inventaire
    FOR EACH ROW EXECUTE FUNCTION gstock_refuser_apres_validation('statut', 'VALIDE');
CREATE TRIGGER tg_retour_fournisseur_immuable BEFORE UPDATE OR DELETE ON retour_fournisseur
    FOR EACH ROW EXECUTE FUNCTION gstock_refuser_apres_validation('statut', 'VALIDE');
CREATE TRIGGER tg_session_caisse_immuable BEFORE UPDATE OR DELETE ON session_caisse
    FOR EACH ROW EXECUTE FUNCTION gstock_refuser_apres_validation('statut', 'CLOTUREE');
CREATE TRIGGER tg_remboursement_immuable BEFORE UPDATE OR DELETE ON remboursement_client
    FOR EACH ROW EXECUTE FUNCTION gstock_refuser_apres_validation('statut', 'REALISE');
CREATE TRIGGER tg_retour_client_immuable BEFORE UPDATE OR DELETE ON retour_client
    FOR EACH ROW EXECUTE FUNCTION gstock_refuser_apres_validation('statut', 'ACCEPTE', 'REFUSE');

-- Controle differe : somme des tranches = montant a payer (RG-PAI-006).
CREATE FUNCTION gstock_verifier_tranches() RETURNS trigger LANGUAGE plpgsql AS $$
DECLARE
    v_echeancier UUID;
    v_attendu NUMERIC(18,2);
    v_somme NUMERIC(18,2);
BEGIN
    IF TG_OP = 'DELETE' THEN
        v_echeancier := OLD.echeancier_id;
    ELSE
        v_echeancier := NEW.echeancier_id;
    END IF;
    SELECT montant_total INTO v_attendu FROM echeancier WHERE id = v_echeancier;
    SELECT COALESCE(SUM(montant), 0) INTO v_somme FROM tranche WHERE echeancier_id = v_echeancier;
    IF v_attendu IS NOT NULL AND v_somme <> v_attendu THEN
        RAISE EXCEPTION 'La somme des tranches (%) ne correspond pas au montant a payer (%)', v_somme, v_attendu
            USING ERRCODE = 'check_violation';
    END IF;
    RETURN NULL;
END $$;

CREATE FUNCTION gstock_verifier_echeancier() RETURNS trigger LANGUAGE plpgsql AS $$
DECLARE
    v_echeancier UUID;
    v_attendu NUMERIC(18,2);
    v_somme NUMERIC(18,2);
BEGIN
    IF TG_OP = 'DELETE' THEN
        v_echeancier := OLD.id;
    ELSE
        v_echeancier := NEW.id;
    END IF;
    SELECT montant_total INTO v_attendu FROM echeancier WHERE id = v_echeancier;
    SELECT COALESCE(SUM(montant), 0) INTO v_somme FROM tranche WHERE echeancier_id = v_echeancier;
    IF v_attendu IS NOT NULL AND v_somme <> v_attendu THEN
        RAISE EXCEPTION 'La somme des tranches (%) ne correspond pas au montant a payer (%)', v_somme, v_attendu
            USING ERRCODE = 'check_violation';
    END IF;
    RETURN NULL;
END $$;

-- Controle differe : pas de sur-affectation d'un paiement ni d'une vente ni d'un solde (RG-PAI-004).
CREATE FUNCTION gstock_verifier_affectations() RETURNS trigger LANGUAGE plpgsql AS $$
DECLARE
    v_paiement UUID;
    v_vente UUID;
    v_solde UUID;
    v_disponible NUMERIC(18,2);
    v_du NUMERIC(18,2);
    v_total NUMERIC(18,2);
BEGIN
    IF TG_OP = 'DELETE' THEN
        v_paiement := OLD.paiement_id;
        v_vente := OLD.vente_id;
        v_solde := OLD.solde_initial_id;
    ELSE
        v_paiement := NEW.paiement_id;
        v_vente := NEW.vente_id;
        v_solde := NEW.solde_initial_id;
    END IF;

    SELECT montant_recu - montant_rendu INTO v_disponible FROM paiement_client WHERE id = v_paiement;
    SELECT COALESCE(SUM(montant), 0) INTO v_total FROM affectation_paiement WHERE paiement_id = v_paiement;
    IF v_disponible IS NOT NULL AND v_total > v_disponible THEN
        RAISE EXCEPTION 'Affectations (%) superieures au montant imputable du paiement (%)', v_total, v_disponible
            USING ERRCODE = 'check_violation';
    END IF;

    IF v_vente IS NOT NULL THEN
        SELECT total - COALESCE((SELECT SUM(montant) FROM ajustement_creance WHERE vente_id = v_vente), 0)
            INTO v_du FROM vente WHERE id = v_vente;
        SELECT COALESCE(SUM(montant), 0) INTO v_total FROM affectation_paiement WHERE vente_id = v_vente;
        IF v_du IS NOT NULL AND v_total > v_du THEN
            RAISE EXCEPTION 'Affectations (%) superieures au du de la vente (%)', v_total, v_du
                USING ERRCODE = 'check_violation';
        END IF;
    END IF;

    IF v_solde IS NOT NULL THEN
        SELECT montant INTO v_du FROM solde_initial WHERE id = v_solde;
        SELECT COALESCE(SUM(montant), 0) INTO v_total FROM affectation_paiement WHERE solde_initial_id = v_solde;
        IF v_du IS NOT NULL AND v_total > v_du THEN
            RAISE EXCEPTION 'Affectations (%) superieures au solde initial (%)', v_total, v_du
                USING ERRCODE = 'check_violation';
        END IF;
    END IF;
    RETURN NULL;
END $$;

-- Controle differe : une reduction de creance ne depasse jamais l'impaye (RG-RET-010).
CREATE FUNCTION gstock_verifier_ajustement() RETURNS trigger LANGUAGE plpgsql AS $$
DECLARE
    v_vente UUID;
    v_du NUMERIC(18,2);
    v_reductions NUMERIC(18,2);
BEGIN
    IF TG_OP = 'DELETE' THEN
        v_vente := OLD.vente_id;
    ELSE
        v_vente := NEW.vente_id;
    END IF;
    SELECT total - COALESCE((SELECT SUM(montant) FROM affectation_paiement WHERE vente_id = v_vente), 0)
        INTO v_du FROM vente WHERE id = v_vente;
    SELECT COALESCE(SUM(montant), 0) INTO v_reductions FROM ajustement_creance WHERE vente_id = v_vente;
    IF v_du IS NOT NULL AND v_reductions > v_du THEN
        RAISE EXCEPTION 'Reductions de creance (%) superieures a l impaye (%)', v_reductions, v_du
            USING ERRCODE = 'check_violation';
    END IF;
    RETURN NULL;
END $$;

-- Controle differe : une vente validee a au moins une ligne (RG-VTE-002).
CREATE FUNCTION gstock_verifier_lignes_vente() RETURNS trigger LANGUAGE plpgsql AS $$
DECLARE
    v_vente UUID;
    v_statut VARCHAR(20);
    v_nb INTEGER;
BEGIN
    IF TG_TABLE_NAME = 'vente' THEN
        IF TG_OP = 'DELETE' THEN RETURN NULL; END IF;
        v_vente := NEW.id;
    ELSIF TG_OP = 'DELETE' THEN
        v_vente := OLD.vente_id;
    ELSE
        v_vente := NEW.vente_id;
    END IF;
    SELECT statut INTO v_statut FROM vente WHERE id = v_vente;
    IF v_statut = 'VALIDEE' THEN
        SELECT COUNT(*) INTO v_nb FROM ligne_vente WHERE vente_id = v_vente;
        IF v_nb = 0 THEN
            RAISE EXCEPTION 'Une vente validee doit avoir au moins une ligne' USING ERRCODE = 'check_violation';
        END IF;
    END IF;
    RETURN NULL;
END $$;

-- Controle differe : quantite retournee <= quantite livree (RG-RET-001).
CREATE FUNCTION gstock_verifier_quantite_retournee() RETURNS trigger LANGUAGE plpgsql AS $$
DECLARE
    v_ligne UUID;
    v_livree NUMERIC(14,3);
    v_retournee NUMERIC(14,3);
BEGIN
    IF TG_OP = 'DELETE' THEN
        v_ligne := OLD.ligne_vente_id;
    ELSE
        v_ligne := NEW.ligne_vente_id;
    END IF;
    SELECT quantite_livree INTO v_livree FROM ligne_vente WHERE id = v_ligne;
    SELECT COALESCE(SUM(l.quantite), 0) INTO v_retournee
        FROM ligne_retour_client l
        JOIN retour_client r ON r.id = l.retour_client_id AND r.statut = 'ACCEPTE'
        WHERE l.ligne_vente_id = v_ligne;
    IF v_livree IS NOT NULL AND v_retournee > v_livree THEN
        RAISE EXCEPTION 'Quantite retournee (%) superieure a la quantite livree (%)', v_retournee, v_livree
            USING ERRCODE = 'check_violation';
    END IF;
    RETURN NULL;
END $$;

-- Controle differe : total des avoirs <= montant de la facture (RG-FAC-003).
CREATE FUNCTION gstock_verifier_avoirs() RETURNS trigger LANGUAGE plpgsql AS $$
DECLARE
    v_facture UUID;
    v_montant NUMERIC(18,2);
    v_avoirs NUMERIC(18,2);
BEGIN
    IF TG_OP = 'DELETE' THEN
        v_facture := OLD.id;
    ELSE
        v_facture := NEW.id;
    END IF;
    SELECT total INTO v_montant FROM facture WHERE id = v_facture;
    SELECT COALESCE(SUM(total), 0) INTO v_avoirs FROM facture WHERE facture_origine_id = v_facture AND type = 'AVOIR';
    IF v_montant IS NOT NULL AND v_avoirs > v_montant THEN
        RAISE EXCEPTION 'Total des avoirs (%) superieur au montant de la facture (%)', v_avoirs, v_montant
            USING ERRCODE = 'check_violation';
    END IF;
    RETURN NULL;
END $$;

-- Controle differe : remboursement <= credit disponible (RG-RET-009).
CREATE FUNCTION gstock_verifier_remboursement() RETURNS trigger LANGUAGE plpgsql AS $$
DECLARE
    v_credit UUID;
    v_initial NUMERIC(18,2);
    v_rendu NUMERIC(18,2);
BEGIN
    IF TG_OP = 'DELETE' THEN
        v_credit := OLD.credit_id;
    ELSE
        v_credit := NEW.credit_id;
    END IF;
    SELECT montant_initial INTO v_initial FROM credit_client WHERE id = v_credit;
    SELECT COALESCE(SUM(montant), 0) INTO v_rendu FROM remboursement_client
        WHERE credit_id = v_credit AND statut = 'REALISE';
    IF v_initial IS NOT NULL AND v_rendu > v_initial THEN
        RAISE EXCEPTION 'Remboursements (%) superieurs au credit initial (%)', v_rendu, v_initial
            USING ERRCODE = 'check_violation';
    END IF;
    RETURN NULL;
END $$;

CREATE CONSTRAINT TRIGGER tg_tranches_somme
    AFTER INSERT OR UPDATE OR DELETE ON tranche DEFERRABLE INITIALLY DEFERRED
    FOR EACH ROW EXECUTE FUNCTION gstock_verifier_tranches();
CREATE CONSTRAINT TRIGGER tg_echeancier_somme
    AFTER INSERT OR UPDATE OR DELETE ON echeancier DEFERRABLE INITIALLY DEFERRED
    FOR EACH ROW EXECUTE FUNCTION gstock_verifier_echeancier();
CREATE CONSTRAINT TRIGGER tg_affectations_plafond
    AFTER INSERT OR UPDATE OR DELETE ON affectation_paiement DEFERRABLE INITIALLY DEFERRED
    FOR EACH ROW EXECUTE FUNCTION gstock_verifier_affectations();
CREATE CONSTRAINT TRIGGER tg_ajustement_plafond
    AFTER INSERT OR UPDATE OR DELETE ON ajustement_creance DEFERRABLE INITIALLY DEFERRED
    FOR EACH ROW EXECUTE FUNCTION gstock_verifier_ajustement();
CREATE CONSTRAINT TRIGGER tg_ligne_vente_presence
    AFTER INSERT OR UPDATE OR DELETE ON ligne_vente DEFERRABLE INITIALLY DEFERRED
    FOR EACH ROW EXECUTE FUNCTION gstock_verifier_lignes_vente();
CREATE CONSTRAINT TRIGGER tg_vente_ligne_presence
    AFTER UPDATE OF statut ON vente DEFERRABLE INITIALLY DEFERRED
    FOR EACH ROW EXECUTE FUNCTION gstock_verifier_lignes_vente();
CREATE CONSTRAINT TRIGGER tg_retour_quantite
    AFTER INSERT OR UPDATE OR DELETE ON ligne_retour_client DEFERRABLE INITIALLY DEFERRED
    FOR EACH ROW EXECUTE FUNCTION gstock_verifier_quantite_retournee();
CREATE CONSTRAINT TRIGGER tg_facture_avoirs
    AFTER INSERT OR UPDATE OR DELETE ON facture DEFERRABLE INITIALLY DEFERRED
    FOR EACH ROW EXECUTE FUNCTION gstock_verifier_avoirs();
CREATE CONSTRAINT TRIGGER tg_remboursement_credit
    AFTER INSERT OR UPDATE OR DELETE ON remboursement_client DEFERRABLE INITIALLY DEFERRED
    FOR EACH ROW EXECUTE FUNCTION gstock_verifier_remboursement();
