-- V14 : le controle « une vente validee a au moins une ligne » doit aussi couvrir l'insertion.
-- Le trigger pose en V12 ne s'armant que sur UPDATE OF statut, une insertion directe a l'etat
-- VALIDEE echappait au controle. Le chemin applicatif passe par BROUILLON puis VALIDEE, mais la
-- base doit rester sure meme en cas d'insertion directe.

DROP TRIGGER IF EXISTS tg_vente_ligne_presence ON vente;

CREATE CONSTRAINT TRIGGER tg_vente_ligne_presence
    AFTER INSERT OR UPDATE OF statut ON vente DEFERRABLE INITIALLY DEFERRED
    FOR EACH ROW EXECUTE FUNCTION gstock_verifier_lignes_vente();
