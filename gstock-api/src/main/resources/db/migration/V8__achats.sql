-- V8 : achats et fournisseurs.
-- RG-ACH-002 : seule une reception validee entre en stock ; un paiement ne change jamais le stock.

CREATE TABLE achat (
    id UUID PRIMARY KEY,
    numero VARCHAR(40) UNIQUE,
    statut VARCHAR(20) NOT NULL DEFAULT 'BROUILLON' CHECK (statut IN ('BROUILLON', 'VALIDE', 'ANNULE')),
    date_achat DATE,
    nom_fournisseur_copie VARCHAR(200),
    total NUMERIC(18,2) NOT NULL DEFAULT 0 CHECK (total >= 0),
    fournisseur_id UUID NOT NULL REFERENCES fournisseur(id) ON DELETE RESTRICT,
    version INTEGER NOT NULL DEFAULT 0,
    cree_le TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE ligne_achat (
    id UUID PRIMARY KEY,
    achat_id UUID NOT NULL REFERENCES achat(id) ON DELETE CASCADE,
    produit_id UUID NOT NULL REFERENCES produit(id) ON DELETE RESTRICT,
    quantite_commandee NUMERIC(14,3) NOT NULL CHECK (quantite_commandee > 0),
    facteur_conversion NUMERIC(14,3) NOT NULL CHECK (facteur_conversion > 0),
    prix_unitaire NUMERIC(18,2) NOT NULL CHECK (prix_unitaire >= 0),
    quantite_recue NUMERIC(14,3) NOT NULL DEFAULT 0 CHECK (quantite_recue >= 0),
    UNIQUE (achat_id, produit_id)
);

CREATE TABLE reception (
    id UUID PRIMARY KEY,
    numero VARCHAR(40) UNIQUE,
    achat_id UUID NOT NULL REFERENCES achat(id) ON DELETE RESTRICT,
    depot_id UUID NOT NULL REFERENCES depot(id) ON DELETE RESTRICT,
    statut VARCHAR(20) NOT NULL DEFAULT 'BROUILLON' CHECK (statut IN ('BROUILLON', 'VALIDEE')),
    date_reception TIMESTAMPTZ,
    validee_le TIMESTAMPTZ,
    cree_le TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT ck_reception_validee CHECK (statut = 'BROUILLON' OR (date_reception IS NOT NULL AND validee_le IS NOT NULL))
);

CREATE TABLE ligne_reception (
    id UUID PRIMARY KEY,
    reception_id UUID NOT NULL REFERENCES reception(id) ON DELETE CASCADE,
    ligne_achat_id UUID NOT NULL REFERENCES ligne_achat(id) ON DELETE RESTRICT,
    quantite_base NUMERIC(14,3) NOT NULL CHECK (quantite_base > 0),
    cout_marchandise NUMERIC(18,2) NOT NULL CHECK (cout_marchandise >= 0),
    frais_approche_repartis NUMERIC(18,2) NOT NULL DEFAULT 0 CHECK (frais_approche_repartis >= 0),
    cout_revient_unitaire NUMERIC(18,4) NOT NULL CHECK (cout_revient_unitaire >= 0),
    mouvement_id UUID REFERENCES mouvement_stock(id) ON DELETE RESTRICT,
    UNIQUE (reception_id, ligne_achat_id)
);

CREATE TABLE frais_approche (
    id UUID PRIMARY KEY,
    reception_id UUID NOT NULL REFERENCES reception(id) ON DELETE CASCADE,
    nature VARCHAR(100) NOT NULL,
    montant NUMERIC(18,2) NOT NULL CHECK (montant > 0),
    methode_repartition VARCHAR(40) NOT NULL DEFAULT 'VALEUR',
    cree_le TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE retour_fournisseur (
    id UUID PRIMARY KEY,
    numero VARCHAR(40) UNIQUE,
    reception_id UUID NOT NULL REFERENCES reception(id) ON DELETE RESTRICT,
    statut VARCHAR(20) NOT NULL DEFAULT 'BROUILLON' CHECK (statut IN ('BROUILLON', 'VALIDE')),
    date TIMESTAMPTZ,
    valide_le TIMESTAMPTZ,
    cree_par UUID NOT NULL REFERENCES utilisateur(id) ON DELETE RESTRICT,
    cree_le TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT ck_retour_fournisseur_valide CHECK (statut = 'BROUILLON' OR (date IS NOT NULL AND valide_le IS NOT NULL))
);

CREATE TABLE ligne_retour_fournisseur (
    id UUID PRIMARY KEY,
    retour_fournisseur_id UUID NOT NULL REFERENCES retour_fournisseur(id) ON DELETE CASCADE,
    ligne_reception_id UUID NOT NULL REFERENCES ligne_reception(id) ON DELETE RESTRICT,
    quantite NUMERIC(14,3) NOT NULL CHECK (quantite > 0),
    mouvement_id UUID REFERENCES mouvement_stock(id) ON DELETE RESTRICT,
    UNIQUE (retour_fournisseur_id, ligne_reception_id)
);

CREATE TABLE avoir_fournisseur (
    id UUID PRIMARY KEY,
    retour_fournisseur_id UUID NOT NULL REFERENCES retour_fournisseur(id) ON DELETE RESTRICT,
    montant NUMERIC(18,2) NOT NULL CHECK (montant > 0),
    statut VARCHAR(30) NOT NULL DEFAULT 'EMIS',
    cree_le TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE paiement_fournisseur (
    id UUID PRIMARY KEY,
    achat_id UUID NOT NULL REFERENCES achat(id) ON DELETE RESTRICT,
    mode_paiement_code VARCHAR(40) NOT NULL REFERENCES mode_paiement(code) ON DELETE RESTRICT,
    montant NUMERIC(18,2) NOT NULL CHECK (montant > 0),
    date TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    reference VARCHAR(100),
    solde_initial_id UUID REFERENCES solde_initial(id) ON DELETE RESTRICT,
    cree_le TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);
