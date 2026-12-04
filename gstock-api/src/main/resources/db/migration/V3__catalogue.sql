-- V3 : catalogue. Un produit est stocke dans son unite de base ; les conditionnements
-- portent leur facteur de conversion, copie ensuite sur chaque ligne de document (RG-CAT-002).

CREATE TABLE produit (
    id UUID PRIMARY KEY,
    code VARCHAR(60) NOT NULL UNIQUE,
    nom VARCHAR(200) NOT NULL,
    type VARCHAR(20) NOT NULL CHECK (type IN ('STOCKABLE', 'SERVICE')),
    prix_standard NUMERIC(18,2) NOT NULL CHECK (prix_standard >= 0),
    actif BOOLEAN NOT NULL DEFAULT TRUE,
    archive BOOLEAN NOT NULL DEFAULT FALSE,
    modele_id UUID REFERENCES modele_produit(id) ON DELETE SET NULL,
    categorie_id UUID NOT NULL REFERENCES categorie_produit(id) ON DELETE RESTRICT,
    unite_id UUID NOT NULL REFERENCES unite_mesure(id) ON DELETE RESTRICT,
    version INTEGER NOT NULL DEFAULT 0,
    cree_le TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE conditionnement (
    id UUID PRIMARY KEY,
    produit_id UUID NOT NULL REFERENCES produit(id) ON DELETE CASCADE,
    libelle VARCHAR(100) NOT NULL,
    facteur_conversion NUMERIC(14,3) NOT NULL CHECK (facteur_conversion > 0),
    prix_vente NUMERIC(18,2) CHECK (prix_vente >= 0),
    actif BOOLEAN NOT NULL DEFAULT TRUE,
    UNIQUE (produit_id, libelle)
);

CREATE TABLE code_barres (
    code VARCHAR(64) PRIMARY KEY,
    produit_id UUID NOT NULL REFERENCES produit(id) ON DELETE CASCADE,
    conditionnement_id UUID REFERENCES conditionnement(id) ON DELETE SET NULL,
    interne BOOLEAN NOT NULL DEFAULT FALSE,
    cree_le TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE tarif_produit (
    id UUID PRIMARY KEY,
    produit_id UUID NOT NULL REFERENCES produit(id) ON DELETE CASCADE,
    categorie_commerciale_id UUID NOT NULL REFERENCES categorie_commerciale(id) ON DELETE CASCADE,
    conditionnement_id UUID REFERENCES conditionnement(id) ON DELETE CASCADE,
    prix NUMERIC(18,2) NOT NULL CHECK (prix >= 0),
    date_effet TIMESTAMPTZ NOT NULL,
    cree_le TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE UNIQUE INDEX ux_tarif_produit_effet
    ON tarif_produit(produit_id, categorie_commerciale_id, COALESCE(conditionnement_id::text, ''), date_effet);

CREATE TABLE photo_produit (
    id UUID PRIMARY KEY,
    produit_id UUID NOT NULL REFERENCES produit(id) ON DELETE CASCADE,
    piece_jointe_id UUID NOT NULL UNIQUE REFERENCES piece_jointe(id) ON DELETE RESTRICT,
    principale BOOLEAN NOT NULL DEFAULT FALSE,
    ordre INTEGER NOT NULL DEFAULT 0 CHECK (ordre >= 0),
    UNIQUE (produit_id, ordre)
);

CREATE UNIQUE INDEX ux_photo_principale ON photo_produit(produit_id) WHERE principale;
