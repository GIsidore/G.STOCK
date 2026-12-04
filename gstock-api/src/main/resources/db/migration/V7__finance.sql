-- V7 : paiements, credits, echeanciers et caisse.
-- RG-PAI-013 : montant recu, rendu et impute distincts ; RG-PAI-014 : verification par un second utilisateur.
-- D-33 : le statut d'une tranche est calcule par cumul, aucun lien paiement -> tranche.

CREATE TABLE session_caisse (
    id UUID PRIMARY KEY,
    caisse_id UUID NOT NULL REFERENCES caisse(id) ON DELETE RESTRICT,
    responsable_id UUID NOT NULL REFERENCES utilisateur(id) ON DELETE RESTRICT,
    fond_initial NUMERIC(18,2) NOT NULL CHECK (fond_initial >= 0),
    statut VARCHAR(15) NOT NULL DEFAULT 'OUVERTE' CHECK (statut IN ('OUVERTE', 'CLOTUREE')),
    ouverte_le TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    cloturee_le TIMESTAMPTZ,
    montant_theorique NUMERIC(18,2),
    montant_compte NUMERIC(18,2),
    ecart NUMERIC(18,2),
    motif_ecart VARCHAR(300),
    version INTEGER NOT NULL DEFAULT 0,
    CONSTRAINT ck_cloture_coherente CHECK (
        (statut = 'OUVERTE' AND cloturee_le IS NULL)
        OR (statut = 'CLOTUREE' AND cloturee_le IS NOT NULL AND montant_theorique IS NOT NULL
            AND montant_compte IS NOT NULL AND ecart IS NOT NULL)
    )
);

-- RG-CAI-001 : une seule session ouverte par caisse.
CREATE UNIQUE INDEX ux_session_caisse_ouverte ON session_caisse(caisse_id) WHERE statut = 'OUVERTE';

CREATE TABLE paiement_client (
    id UUID PRIMARY KEY,
    client_id UUID REFERENCES client(id) ON DELETE RESTRICT,
    mode_paiement_code VARCHAR(40) NOT NULL REFERENCES mode_paiement(code) ON DELETE RESTRICT,
    montant_recu NUMERIC(18,2) NOT NULL CHECK (montant_recu > 0),
    montant_rendu NUMERIC(18,2) NOT NULL DEFAULT 0 CHECK (montant_rendu >= 0),
    montant_impute NUMERIC(18,2) NOT NULL DEFAULT 0 CHECK (montant_impute >= 0),
    date TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    operateur VARCHAR(100),
    reference_normalisee VARCHAR(100),
    numero_payeur VARCHAR(60),
    date_operation TIMESTAMPTZ,
    statut VARCHAR(20) NOT NULL DEFAULT 'ENREGISTRE' CHECK (statut IN ('ENREGISTRE', 'COMPENSE')),
    statut_verification VARCHAR(15) NOT NULL DEFAULT 'DECLARE' CHECK (statut_verification IN ('DECLARE', 'VERIFIE')),
    saisi_par UUID NOT NULL REFERENCES utilisateur(id) ON DELETE RESTRICT,
    verifie_par UUID REFERENCES utilisateur(id) ON DELETE RESTRICT,
    vente_id UUID REFERENCES vente(id) ON DELETE RESTRICT,
    session_caisse_id UUID REFERENCES session_caisse(id) ON DELETE RESTRICT,
    cree_le TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT ck_montant_rendu CHECK (montant_rendu <= montant_recu),
    CONSTRAINT ck_montant_impute CHECK (montant_impute <= montant_recu - montant_rendu),
    CONSTRAINT ck_verification_coherente CHECK (
        (statut_verification = 'DECLARE' AND verifie_par IS NULL)
        OR (statut_verification = 'VERIFIE' AND verifie_par IS NOT NULL)
    ),
    CONSTRAINT ck_verificateur_different CHECK (verifie_par IS NULL OR verifie_par <> saisi_par)
);

-- RG-PAI-010 : reference mobile money unique par mode, normalisee par l'application.
CREATE UNIQUE INDEX ux_paiement_reference
    ON paiement_client(mode_paiement_code, reference_normalisee)
    WHERE reference_normalisee IS NOT NULL;

CREATE TABLE credit_client (
    id UUID PRIMARY KEY,
    client_id UUID NOT NULL REFERENCES client(id) ON DELETE RESTRICT,
    type VARCHAR(20) NOT NULL CHECK (type IN ('AVANCE', 'AVOIR_RETOUR')),
    montant_initial NUMERIC(18,2) NOT NULL CHECK (montant_initial > 0),
    montant_restant NUMERIC(18,2) NOT NULL CHECK (montant_restant >= 0),
    paiement_id UUID REFERENCES paiement_client(id) ON DELETE RESTRICT,
    -- retour_client_id est ajoute en V9.
    cree_le TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT ck_credit_restant CHECK (montant_restant <= montant_initial)
);

CREATE TABLE remboursement_client (
    id UUID PRIMARY KEY,
    client_id UUID NOT NULL REFERENCES client(id) ON DELETE RESTRICT,
    credit_id UUID NOT NULL REFERENCES credit_client(id) ON DELETE RESTRICT,
    montant NUMERIC(18,2) NOT NULL CHECK (montant > 0),
    statut VARCHAR(15) NOT NULL DEFAULT 'DEMANDE' CHECK (statut IN ('DEMANDE', 'REALISE')),
    demande_le TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    realise_le TIMESTAMPTZ,
    auteur_id UUID NOT NULL REFERENCES utilisateur(id) ON DELETE RESTRICT,
    CONSTRAINT ck_remboursement_realise CHECK (statut = 'DEMANDE' OR realise_le IS NOT NULL)
);

CREATE TABLE operation_caisse (
    id UUID PRIMARY KEY,
    session_caisse_id UUID NOT NULL REFERENCES session_caisse(id) ON DELETE RESTRICT,
    type VARCHAR(20) NOT NULL CHECK (type IN ('ENCAISSEMENT', 'DECAISSEMENT', 'REMBOURSEMENT')),
    montant NUMERIC(18,2) NOT NULL CHECK (montant > 0),
    motif VARCHAR(300),
    date TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    paiement_client_id UUID REFERENCES paiement_client(id) ON DELETE RESTRICT,
    remboursement_client_id UUID REFERENCES remboursement_client(id) ON DELETE RESTRICT,
    -- paiement_fournisseur_id est ajoute en V11 ; le CHECK correspondant y est ajoute aussi.
    cree_le TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE affectation_paiement (
    id UUID PRIMARY KEY,
    paiement_id UUID NOT NULL REFERENCES paiement_client(id) ON DELETE RESTRICT,
    vente_id UUID REFERENCES vente(id) ON DELETE RESTRICT,
    solde_initial_id UUID REFERENCES solde_initial(id) ON DELETE RESTRICT,
    montant NUMERIC(18,2) NOT NULL CHECK (montant > 0),
    cree_le TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT ck_affectation_cible_unique CHECK (
        (vente_id IS NOT NULL AND solde_initial_id IS NULL)
        OR (vente_id IS NULL AND solde_initial_id IS NOT NULL)
    )
);

CREATE INDEX ix_affectation_vente ON affectation_paiement(vente_id);

CREATE TABLE echeancier (
    id UUID PRIMARY KEY,
    vente_id UUID NOT NULL UNIQUE REFERENCES vente(id) ON DELETE CASCADE,
    montant_total NUMERIC(18,2) NOT NULL CHECK (montant_total > 0),
    cree_le TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE tranche (
    id UUID PRIMARY KEY,
    echeancier_id UUID NOT NULL REFERENCES echeancier(id) ON DELETE CASCADE,
    rang INTEGER NOT NULL CHECK (rang > 0),
    date_echeance DATE NOT NULL,
    montant NUMERIC(18,2) NOT NULL CHECK (montant > 0),
    CONSTRAINT ck_tranche_rang_unique UNIQUE (echeancier_id, rang)
);

CREATE TABLE utilisation_credit (
    id UUID PRIMARY KEY,
    credit_id UUID NOT NULL REFERENCES credit_client(id) ON DELETE RESTRICT,
    vente_id UUID NOT NULL REFERENCES vente(id) ON DELETE RESTRICT,
    montant NUMERIC(18,2) NOT NULL CHECK (montant > 0),
    date TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);
