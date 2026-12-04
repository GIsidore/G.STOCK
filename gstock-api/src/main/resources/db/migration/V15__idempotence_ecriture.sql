-- V15 : la cle d'idempotence est immuable SAUF sa reponse, qui est ecrite apres succes,
-- et sa suppression apres 24 heures (RG-GEN-006). V12 interdisait toute ecriture, ce qui
-- rendait le mecanisme de cache inapplicable. Migration additive : V12 n'est pas modifiee.

CREATE FUNCTION gstock_idempotence_ecriture() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    IF TG_OP = 'DELETE' THEN
        IF OLD.reponse IS NOT NULL AND OLD.cree_le > CURRENT_TIMESTAMP - INTERVAL '24 hours' THEN
            RAISE EXCEPTION 'Une reponse d idempotence valide ne peut pas etre supprimee avant 24 heures'
                USING ERRCODE = 'check_violation';
        END IF;
        RETURN OLD;
    END IF;

    -- Seule la reponse peut changer ; la cle et l'empreinte sont integres.
    IF OLD.reponse IS NOT NULL THEN
        RAISE EXCEPTION 'La reponse d idempotence deja enregistree ne peut pas etre modifiee'
            USING ERRCODE = 'check_violation';
    END IF;
    IF NEW.reponse IS NULL THEN
        RAISE EXCEPTION 'La reponse d idempotence doit etre renseignee'
            USING ERRCODE = 'check_violation';
    END IF;
    IF NEW.cle IS DISTINCT FROM OLD.cle OR NEW.empreinte_requete IS DISTINCT FROM OLD.empreinte_requete THEN
        RAISE EXCEPTION 'La cle et l empreinte d idempotence sont immuables'
            USING ERRCODE = 'check_violation';
    END IF;
    RETURN NEW;
END $$;

DROP TRIGGER IF EXISTS tg_cle_idempotence_immuable ON cle_idempotence;

CREATE TRIGGER tg_cle_idempotence_protegee
    BEFORE UPDATE OR DELETE ON cle_idempotence
    FOR EACH ROW EXECUTE FUNCTION gstock_idempotence_ecriture();

CREATE INDEX IF NOT EXISTS ix_cle_idempotence_date ON cle_idempotence(cree_le);
