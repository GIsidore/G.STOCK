-- V9 : retours, echanges, annulations, cloture du reste a livrer et reductions de creance.
-- D-34 / RG-RET-010 : toute reduction du du passe par un AjustementCreance immuable.

CREATE TABLE retour_client (
    id UUID PRIMARY KEY,
    numero VARCHAR(40) UNIQUE,
    vente_id UUID NOT NULL REFERENCES vente(id) ON DELETE RESTRICT,
    statut VARCHAR(20) NOT NULL DEFAULT 'BROUILLON' CHECK (statut IN ('BROUILLON', 'CONTROLE', 'ACCEPTE', 'REFUSE')),
    motif VARCHAR(300),
    date TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    controle_par UUID REFERENCES utilisateur(id) ON DELETE RESTRICT,
    avoir_id UUID REFERENCES facture(id) ON DELETE RESTRICT,
    cree_le TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE ligne_retour_client (
    id UUID PRIMARY KEY,
    retour_client_id UUID NOT NULL REFERENCES retour_client(id) ON DELETE CASCADE,
    ligne_vente_id UUID NOT NULL REFERENCES ligne_vente(id) ON DELETE RESTRICT,
    quantite NUMERIC(14,3) NOT NULL CHECK (quantite > 0),
    decision VARCHAR(25) CHECK (decision IN ('REMISE_EN_VENTE', 'DECLASSE', 'ENDOMMAGE', 'PERDU')),
    montant_remboursable NUMERIC(18,2) NOT NULL DEFAULT 0 CHECK (montant_remboursable >= 0),
    cout_fige NUMERIC(18,4) CHECK (cout_fige >= 0),
    UNIQUE (retour_client_id, ligne_vente_id)
);

CREATE TABLE echange (
    id UUID PRIMARY KEY,
    retour_client_id UUID NOT NULL UNIQUE REFERENCES retour_client(id) ON DELETE RESTRICT,
    nouvelle_vente_id UUID NOT NULL UNIQUE REFERENCES vente(id) ON DELETE RESTRICT,
    difference_prix NUMERIC(18,2) NOT NULL DEFAULT 0,
    cree_le TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE annulation_vente (
    id UUID PRIMARY KEY,
    vente_id UUID NOT NULL UNIQUE REFERENCES vente(id) ON DELETE RESTRICT,
    motif VARCHAR(300) NOT NULL,
    date TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    auteur_id UUID NOT NULL REFERENCES utilisateur(id) ON DELETE RESTRICT,
    -- autorisation_id est ajoute en V10 (autorisation_sur_place).
    avoir_id UUID REFERENCES facture(id) ON DELETE RESTRICT
);

CREATE TABLE cloture_reste_a_livrer (
    id UUID PRIMARY KEY,
    vente_id UUID NOT NULL REFERENCES vente(id) ON DELETE RESTRICT,
    motif VARCHAR(300) NOT NULL,
    date TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    auteur_id UUID NOT NULL REFERENCES utilisateur(id) ON DELETE RESTRICT,
    -- autorisation_id est ajoute en V10.
    avoir_id UUID REFERENCES facture(id) ON DELETE RESTRICT
);

CREATE TABLE ajustement_creance (
    id UUID PRIMARY KEY,
    vente_id UUID NOT NULL REFERENCES vente(id) ON DELETE RESTRICT,
    retour_client_id UUID REFERENCES retour_client(id) ON DELETE RESTRICT,
    cloture_id UUID REFERENCES cloture_reste_a_livrer(id) ON DELETE RESTRICT,
    montant NUMERIC(18,2) NOT NULL CHECK (montant > 0),
    date TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    cree_le TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT ck_ajustement_source_unique CHECK (
        (retour_client_id IS NOT NULL AND cloture_id IS NULL)
        OR (retour_client_id IS NULL AND cloture_id IS NOT NULL)
    )
);

CREATE INDEX ix_ajustement_vente ON ajustement_creance(vente_id);
