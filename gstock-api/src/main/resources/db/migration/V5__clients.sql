-- V5 : clients et soldes d'ouverture (D-27 / RG-OUV-001).
-- Un solde initial n'est ni une vente ni un achat fictif et n'entre pas dans le chiffre d'affaires.

CREATE TABLE client (
    id UUID PRIMARY KEY,
    code VARCHAR(60) NOT NULL UNIQUE,
    nom VARCHAR(200) NOT NULL,
    telephone VARCHAR(30),
    plafond_credit NUMERIC(18,2) CHECK (plafond_credit >= 0),
    delai_paiement_jours INTEGER CHECK (delai_paiement_jours IN (7, 15, 30)),
    actif BOOLEAN NOT NULL DEFAULT TRUE,
    categorie_commerciale_id UUID NOT NULL REFERENCES categorie_commerciale(id) ON DELETE RESTRICT,
    version INTEGER NOT NULL DEFAULT 0,
    cree_le TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE solde_initial (
    id UUID PRIMARY KEY,
    nature VARCHAR(25) NOT NULL CHECK (nature IN ('CREANCE_CLIENT', 'DETTE_FOURNISSEUR')),
    client_id UUID REFERENCES client(id) ON DELETE RESTRICT,
    fournisseur_id UUID REFERENCES fournisseur(id) ON DELETE RESTRICT,
    montant NUMERIC(18,2) NOT NULL CHECK (montant > 0),
    date_ouverture DATE NOT NULL,
    date_echeance DATE NOT NULL,
    cree_le TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT ck_date_echeance_solde CHECK (date_echeance >= date_ouverture),
    CONSTRAINT ck_solde_initial_cible CHECK (
        (nature = 'CREANCE_CLIENT' AND client_id IS NOT NULL AND fournisseur_id IS NULL)
        OR (nature = 'DETTE_FOURNISSEUR' AND fournisseur_id IS NOT NULL AND client_id IS NULL)
    )
);
