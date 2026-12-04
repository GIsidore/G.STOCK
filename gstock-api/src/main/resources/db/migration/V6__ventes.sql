-- V6 : devis, ventes, livraisons et factures.
-- La vente reserve (V4), la livraison sort le stock (D-02), la facture est emise a la validation (D-32).
-- Les lignes copient toutes les valeurs historiques utiles (RG-GEN-003).

CREATE TABLE devis (
    id UUID PRIMARY KEY,
    numero VARCHAR(40) UNIQUE,
    statut VARCHAR(20) NOT NULL DEFAULT 'BROUILLON' CHECK (statut IN ('BROUILLON', 'EMIS', 'CONVERTI', 'EXPIRE', 'REFUSE')),
    date_emission DATE,
    date_validite DATE,
    nom_client_copie VARCHAR(150),
    total NUMERIC(18,2) NOT NULL DEFAULT 0 CHECK (total >= 0),
    client_id UUID REFERENCES client(id) ON DELETE RESTRICT,
    version INTEGER NOT NULL DEFAULT 0,
    cree_le TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE ligne_devis (
    id UUID PRIMARY KEY,
    devis_id UUID NOT NULL REFERENCES devis(id) ON DELETE CASCADE,
    produit_id UUID NOT NULL REFERENCES produit(id) ON DELETE RESTRICT,
    quantite NUMERIC(14,3) NOT NULL CHECK (quantite > 0),
    prix_unitaire NUMERIC(18,2) NOT NULL CHECK (prix_unitaire >= 0),
    remise NUMERIC(18,2) NOT NULL DEFAULT 0 CHECK (remise >= 0),
    net NUMERIC(18,2) NOT NULL CHECK (net >= 0),
    UNIQUE (devis_id, produit_id)
);

CREATE TABLE vente (
    id UUID PRIMARY KEY,
    numero VARCHAR(40) UNIQUE,
    statut VARCHAR(20) NOT NULL DEFAULT 'BROUILLON' CHECK (statut IN ('BROUILLON', 'VALIDEE', 'ANNULEE', 'ABANDONNEE')),
    mode_reglement VARCHAR(20) NOT NULL CHECK (mode_reglement IN ('COMPTANT', 'ACOMPTE_PUIS_SOLDE', 'CREDIT')),
    date_validation TIMESTAMPTZ,
    nom_client_copie VARCHAR(150),
    remise_globale NUMERIC(18,2) NOT NULL DEFAULT 0 CHECK (remise_globale >= 0),
    total NUMERIC(18,2) NOT NULL DEFAULT 0 CHECK (total >= 0),
    client_id UUID REFERENCES client(id) ON DELETE RESTRICT,
    categorie_commerciale_id UUID NOT NULL REFERENCES categorie_commerciale(id) ON DELETE RESTRICT,
    devis_id UUID UNIQUE REFERENCES devis(id) ON DELETE SET NULL,
    version INTEGER NOT NULL DEFAULT 0,
    cree_le TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE ligne_vente (
    id UUID PRIMARY KEY,
    vente_id UUID NOT NULL REFERENCES vente(id) ON DELETE CASCADE,
    produit_id UUID NOT NULL REFERENCES produit(id) ON DELETE RESTRICT,
    conditionnement_id UUID REFERENCES conditionnement(id) ON DELETE RESTRICT,
    depot_id UUID NOT NULL REFERENCES depot(id) ON DELETE RESTRICT,
    quantite_saisie NUMERIC(14,3) NOT NULL CHECK (quantite_saisie > 0),
    facteur_conversion NUMERIC(14,3) NOT NULL CHECK (facteur_conversion > 0),
    quantite_base NUMERIC(14,3) NOT NULL CHECK (quantite_base > 0),
    prix_initial NUMERIC(18,2) NOT NULL CHECK (prix_initial >= 0),
    remise_appliquee NUMERIC(18,2) NOT NULL DEFAULT 0 CHECK (remise_appliquee >= 0),
    net NUMERIC(18,2) NOT NULL CHECK (net >= 0),
    cout_reference NUMERIC(18,4) CHECK (cout_reference >= 0),
    quantite_livree NUMERIC(14,3) NOT NULL DEFAULT 0 CHECK (quantite_livree >= 0),
    quantite_cloturee NUMERIC(14,3) NOT NULL DEFAULT 0 CHECK (quantite_cloturee >= 0),
    statut_livraison VARCHAR(25) NOT NULL DEFAULT 'A_LIVRER' CHECK (statut_livraison IN (
        'A_LIVRER', 'PARTIELLEMENT_LIVREE', 'LIVREE', 'A_APPROVISIONNER', 'ANNULEE'
    )),
    CONSTRAINT ck_livree_pas_plus_que_vendu CHECK (quantite_livree <= quantite_base),
    CONSTRAINT ck_livre_et_cloture_pas_plus_que_vendu CHECK (quantite_livree + quantite_cloturee <= quantite_base)
);

CREATE TABLE livraison (
    id UUID PRIMARY KEY,
    numero VARCHAR(40) NOT NULL UNIQUE,
    vente_id UUID NOT NULL REFERENCES vente(id) ON DELETE RESTRICT,
    date_livraison TIMESTAMPTZ,
    date_prevue TIMESTAMPTZ,
    adresse VARCHAR(300),
    contact VARCHAR(150),
    livreur VARCHAR(150),
    cree_le TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE ligne_livraison (
    id UUID PRIMARY KEY,
    livraison_id UUID NOT NULL REFERENCES livraison(id) ON DELETE CASCADE,
    ligne_vente_id UUID NOT NULL REFERENCES ligne_vente(id) ON DELETE RESTRICT,
    quantite NUMERIC(14,3) NOT NULL CHECK (quantite > 0),
    cout_reference NUMERIC(18,4) CHECK (cout_reference >= 0),
    mouvement_id UUID REFERENCES mouvement_stock(id) ON DELETE RESTRICT,
    UNIQUE (livraison_id, ligne_vente_id)
);

CREATE TABLE facture (
    id UUID PRIMARY KEY,
    numero VARCHAR(40) NOT NULL UNIQUE,
    periode SMALLINT NOT NULL CHECK (periode BETWEEN 2000 AND 9999),
    type VARCHAR(10) NOT NULL CHECK (type IN ('FACTURE', 'AVOIR')),
    vente_id UUID NOT NULL REFERENCES vente(id) ON DELETE RESTRICT,
    facture_origine_id UUID REFERENCES facture(id) ON DELETE RESTRICT,
    nom_client_copie VARCHAR(150) NOT NULL,
    total NUMERIC(18,2) NOT NULL CHECK (total >= 0),
    emise_le TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT ck_avoir_referencie CHECK (type = 'FACTURE' OR facture_origine_id IS NOT NULL)
);

-- RG-FAC-001 : une seule facture FACTURE par vente ; les avoirs sont multiples.
CREATE UNIQUE INDEX ux_facture_par_vente ON facture(vente_id) WHERE type = 'FACTURE';
CREATE UNIQUE INDEX ux_facture_numero_periode ON facture(type, periode, numero);
