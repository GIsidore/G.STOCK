-- V4 : stock. StockDepot est une projection ; MouvementStock est la source de verite (M-02).
-- Trois deltas par mouvement (M-03) ; valeurStock porte la valeur et le CUMP en est derive (M-13).

CREATE TABLE stock_depot (
    id UUID PRIMARY KEY,
    produit_id UUID NOT NULL REFERENCES produit(id) ON DELETE RESTRICT,
    depot_id UUID NOT NULL REFERENCES depot(id) ON DELETE RESTRICT,
    quantite_physique NUMERIC(14,3) NOT NULL DEFAULT 0 CHECK (quantite_physique >= 0),
    quantite_reservee NUMERIC(14,3) NOT NULL DEFAULT 0 CHECK (quantite_reservee >= 0),
    quantite_en_controle NUMERIC(14,3) NOT NULL DEFAULT 0 CHECK (quantite_en_controle >= 0),
    quantite_bloquee NUMERIC(14,3) NOT NULL DEFAULT 0 CHECK (quantite_bloquee >= 0),
    valeur_stock NUMERIC(18,2) NOT NULL DEFAULT 0 CHECK (valeur_stock >= 0),
    cump NUMERIC(18,4) NOT NULL DEFAULT 0 CHECK (cump >= 0),
    version INTEGER NOT NULL DEFAULT 0,
    UNIQUE (produit_id, depot_id),
    CONSTRAINT ck_stock_disponible CHECK (
        quantite_physique >= quantite_reservee + quantite_en_controle + quantite_bloquee
    ),
    CONSTRAINT ck_valeur_stock_coherente CHECK (quantite_physique > 0 OR valeur_stock = 0)
);

CREATE TABLE mouvement_stock (
    id UUID PRIMARY KEY,
    stock_depot_id UUID NOT NULL REFERENCES stock_depot(id) ON DELETE RESTRICT,
    type VARCHAR(40) NOT NULL CHECK (type IN (
        'ENTREE_RECEPTION', 'SORTIE_LIVRAISON', 'ENTREE_RETOUR_CLIENT',
        'CONTROLE_VERS_VENDABLE', 'CONTROLE_VERS_BLOQUE', 'SORTIE_RETOUR_FOURNISSEUR',
        'SORTIE_PERTE', 'AJUSTEMENT_POSITIF', 'AJUSTEMENT_NEGATIF',
        'TRANSFERT_SORTIE', 'TRANSFERT_ENTREE', 'REGULARISATION',
        'ENTREE_STOCK_INITIAL', 'AJUSTEMENT_VALEUR'
    )),
    delta_physique NUMERIC(14,3) NOT NULL DEFAULT 0,
    delta_controle NUMERIC(14,3) NOT NULL DEFAULT 0,
    delta_bloque NUMERIC(14,3) NOT NULL DEFAULT 0,
    cout_unitaire NUMERIC(18,4) CHECK (cout_unitaire >= 0),
    delta_valeur NUMERIC(18,2) NOT NULL DEFAULT 0,
    motif VARCHAR(300),
    type_source VARCHAR(40) NOT NULL,
    id_source UUID NOT NULL,
    date_operation TIMESTAMPTZ NOT NULL,
    date_validation TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    auteur_id UUID NOT NULL REFERENCES utilisateur(id) ON DELETE RESTRICT,
    cree_le TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX ix_mouvement_stock_source ON mouvement_stock(type_source, id_source);
CREATE INDEX ix_mouvement_stock_date_validation ON mouvement_stock(date_validation);

CREATE TABLE reservation (
    id UUID PRIMARY KEY,
    stock_depot_id UUID NOT NULL REFERENCES stock_depot(id) ON DELETE RESTRICT,
    -- ligne_vente_id est ajoutee en V11 (la ligne de vente est creee en V6).
    quantite NUMERIC(14,3) NOT NULL CHECK (quantite > 0),
    quantite_consommee NUMERIC(14,3) NOT NULL DEFAULT 0 CHECK (quantite_consommee >= 0),
    statut VARCHAR(20) NOT NULL DEFAULT 'ACTIVE' CHECK (statut IN ('ACTIVE', 'CONSOMMEE', 'LIBEREE')),
    cree_le TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT ck_reservation_consommee CHECK (quantite_consommee <= quantite)
);

-- Aucune colonne d'expiration : D-17 / RG-STK-006 (alerte puis decision manuelle).

CREATE TABLE transfert_stock (
    id UUID PRIMARY KEY,
    numero VARCHAR(40) UNIQUE,
    depot_source_id UUID NOT NULL REFERENCES depot(id) ON DELETE RESTRICT,
    depot_cible_id UUID NOT NULL REFERENCES depot(id) ON DELETE RESTRICT,
    statut VARCHAR(20) NOT NULL DEFAULT 'BROUILLON' CHECK (statut IN ('BROUILLON', 'VALIDE')),
    date TIMESTAMPTZ,
    cree_par UUID NOT NULL REFERENCES utilisateur(id) ON DELETE RESTRICT,
    cree_le TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT ck_transfert_depots_distincts CHECK (depot_source_id <> depot_cible_id)
);

CREATE TABLE ligne_transfert (
    id UUID PRIMARY KEY,
    transfert_id UUID NOT NULL REFERENCES transfert_stock(id) ON DELETE CASCADE,
    produit_id UUID NOT NULL REFERENCES produit(id) ON DELETE RESTRICT,
    quantite NUMERIC(14,3) NOT NULL CHECK (quantite > 0),
    cump_source NUMERIC(18,4) NOT NULL CHECK (cump_source >= 0),
    UNIQUE (transfert_id, produit_id)
);

CREATE TABLE inventaire (
    id UUID PRIMARY KEY,
    numero VARCHAR(40) UNIQUE,
    depot_id UUID NOT NULL REFERENCES depot(id) ON DELETE RESTRICT,
    statut VARCHAR(30) NOT NULL DEFAULT 'PREPARE' CHECK (statut IN (
        'PREPARE', 'COMPTAGE', 'RAPPROCHEMENT', 'EN_ATTENTE_AUTORISATION', 'VALIDE'
    )),
    demarre_le TIMESTAMPTZ,
    valide_le TIMESTAMPTZ,
    cree_par UUID NOT NULL REFERENCES utilisateur(id) ON DELETE RESTRICT,
    cree_le TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE ligne_inventaire (
    id UUID PRIMARY KEY,
    inventaire_id UUID NOT NULL REFERENCES inventaire(id) ON DELETE CASCADE,
    produit_id UUID NOT NULL REFERENCES produit(id) ON DELETE RESTRICT,
    stock_theorique NUMERIC(14,3) NOT NULL CHECK (stock_theorique >= 0),
    quantite_comptee NUMERIC(14,3) CHECK (quantite_comptee >= 0),
    mouvements_pendant_comptage NUMERIC(14,3) NOT NULL DEFAULT 0,
    ecart NUMERIC(14,3),
    correction_validee NUMERIC(14,3),
    motif VARCHAR(300),
    mouvement_id UUID REFERENCES mouvement_stock(id) ON DELETE RESTRICT,
    UNIQUE (inventaire_id, produit_id)
);

CREATE TABLE desaffectation_reservation (
    id UUID PRIMARY KEY,
    reservation_id UUID NOT NULL REFERENCES reservation(id) ON DELETE RESTRICT,
    quantite NUMERIC(14,3) NOT NULL CHECK (quantite > 0),
    motif VARCHAR(300) NOT NULL,
    date TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    mouvement_id UUID REFERENCES mouvement_stock(id) ON DELETE RESTRICT,
    auteur_id UUID NOT NULL REFERENCES utilisateur(id) ON DELETE RESTRICT
);
