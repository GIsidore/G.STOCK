-- V2 : referentiels partages et pieces jointes (cle de stockage opaque, D-35).

CREATE TABLE modele_produit (
    id UUID PRIMARY KEY,
    libelle VARCHAR(150) NOT NULL UNIQUE,
    cree_le TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE categorie_produit (
    id UUID PRIMARY KEY,
    nom VARCHAR(100) NOT NULL UNIQUE,
    cree_le TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE unite_mesure (
    id UUID PRIMARY KEY,
    code VARCHAR(30) NOT NULL UNIQUE,
    libelle VARCHAR(100) NOT NULL,
    precision_decimales SMALLINT NOT NULL CHECK (precision_decimales BETWEEN 0 AND 3)
);

CREATE TABLE categorie_commerciale (
    id UUID PRIMARY KEY,
    nom VARCHAR(100) NOT NULL UNIQUE,
    cree_le TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE mode_paiement (
    code VARCHAR(40) PRIMARY KEY,
    libelle VARCHAR(100) NOT NULL,
    especes BOOLEAN NOT NULL,
    reference_obligatoire BOOLEAN NOT NULL DEFAULT FALSE,
    actif BOOLEAN NOT NULL DEFAULT TRUE
);

CREATE TABLE fournisseur (
    id UUID PRIMARY KEY,
    code VARCHAR(60) NOT NULL UNIQUE,
    nom VARCHAR(200) NOT NULL,
    telephone VARCHAR(30),
    actif BOOLEAN NOT NULL DEFAULT TRUE,
    version INTEGER NOT NULL DEFAULT 0,
    cree_le TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE piece_jointe (
    id UUID PRIMARY KEY,
    nom_original VARCHAR(255) NOT NULL,
    cle_stockage VARCHAR(255) NOT NULL UNIQUE,
    type_mime VARCHAR(100) NOT NULL,
    taille BIGINT NOT NULL CHECK (taille >= 0),
    type_objet VARCHAR(60),
    id_objet UUID,
    ajoutee_le TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    ajoutee_par UUID NOT NULL REFERENCES utilisateur(id) ON DELETE RESTRICT
);
