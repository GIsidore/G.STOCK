-- V11 : liaisons qui ne pouvaient pas etre ecrites au moment de la creation des tables,
-- et complements de controle. Toutes les tables sont vides a cette etape d'installation.

ALTER TABLE reservation
    ADD COLUMN ligne_vente_id UUID NOT NULL REFERENCES ligne_vente(id) ON DELETE RESTRICT;

ALTER TABLE credit_client ADD COLUMN retour_client_id UUID REFERENCES retour_client(id) ON DELETE RESTRICT;

ALTER TABLE credit_client ADD CONSTRAINT ck_credit_origine_unique CHECK (
    (type = 'AVANCE' AND paiement_id IS NOT NULL AND retour_client_id IS NULL)
    OR (type = 'AVOIR_RETOUR' AND retour_client_id IS NOT NULL AND paiement_id IS NULL)
);

ALTER TABLE operation_caisse
    ADD COLUMN paiement_fournisseur_id UUID REFERENCES paiement_fournisseur(id) ON DELETE RESTRICT;

ALTER TABLE operation_caisse ADD CONSTRAINT ck_operation_caisse_source_unique CHECK (
    (paiement_client_id IS NOT NULL AND remboursement_client_id IS NULL AND paiement_fournisseur_id IS NULL)
    OR (paiement_client_id IS NULL AND remboursement_client_id IS NOT NULL AND paiement_fournisseur_id IS NULL)
    OR (paiement_client_id IS NULL AND remboursement_client_id IS NULL AND paiement_fournisseur_id IS NOT NULL)
);

ALTER TABLE annulation_vente
    ADD COLUMN autorisation_id UUID REFERENCES autorisation_sur_place(id) ON DELETE RESTRICT;

ALTER TABLE cloture_reste_a_livrer
    ADD COLUMN autorisation_id UUID REFERENCES autorisation_sur_place(id) ON DELETE RESTRICT;
