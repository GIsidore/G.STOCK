-- V1 : socle d'acces et de configuration.
-- Une installation = une entreprise : aucune colonne entreprise_id dans les tables metier (D-13).
-- Les identifiants UUID des documents sont fournis par le client (D-28 / RG-GEN-013) : le schema
-- n'impose pas de valeur par defaut sur les cles primaires.

CREATE TABLE entreprise (
    id UUID PRIMARY KEY,
    nom VARCHAR(150) NOT NULL,
    adresse VARCHAR(300),
    telephone VARCHAR(30),
    devise VARCHAR(10) NOT NULL DEFAULT 'FCFA',
    decimales_devise SMALLINT NOT NULL DEFAULT 0 CHECK (decimales_devise BETWEEN 0 AND 4)
);

CREATE TABLE role (
    id UUID PRIMARY KEY,
    nom VARCHAR(60) NOT NULL UNIQUE,
    predefini BOOLEAN NOT NULL DEFAULT TRUE,
    cree_le TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE permission (
    code VARCHAR(80) PRIMARY KEY,
    description VARCHAR(200) NOT NULL
);

CREATE TABLE role_permission (
    role_id UUID NOT NULL REFERENCES role(id) ON DELETE CASCADE,
    permission_code VARCHAR(80) NOT NULL REFERENCES permission(code) ON DELETE RESTRICT,
    PRIMARY KEY (role_id, permission_code)
);

CREATE TABLE utilisateur (
    id UUID PRIMARY KEY,
    identifiant VARCHAR(100) NOT NULL UNIQUE,
    nom_complet VARCHAR(150) NOT NULL,
    mot_de_passe_hache VARCHAR(100) NOT NULL,
    actif BOOLEAN NOT NULL DEFAULT TRUE,
    tentatives_echouees INTEGER NOT NULL DEFAULT 0 CHECK (tentatives_echouees >= 0),
    verrou_jusqua TIMESTAMPTZ,
    version INTEGER NOT NULL DEFAULT 0,
    cree_le TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE utilisateur_role (
    utilisateur_id UUID NOT NULL REFERENCES utilisateur(id) ON DELETE CASCADE,
    role_id UUID NOT NULL REFERENCES role(id) ON DELETE RESTRICT,
    PRIMARY KEY (utilisateur_id, role_id)
);

CREATE TABLE depot (
    id UUID PRIMARY KEY,
    code VARCHAR(30) NOT NULL UNIQUE,
    nom VARCHAR(150) NOT NULL,
    actif BOOLEAN NOT NULL DEFAULT TRUE,
    cree_le TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE caisse (
    id UUID PRIMARY KEY,
    code VARCHAR(30) NOT NULL UNIQUE,
    nom VARCHAR(150) NOT NULL,
    active BOOLEAN NOT NULL DEFAULT TRUE,
    cree_le TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE utilisateur_depot (
    utilisateur_id UUID NOT NULL REFERENCES utilisateur(id) ON DELETE CASCADE,
    depot_id UUID NOT NULL REFERENCES depot(id) ON DELETE CASCADE,
    PRIMARY KEY (utilisateur_id, depot_id)
);

CREATE TABLE utilisateur_caisse (
    utilisateur_id UUID NOT NULL REFERENCES utilisateur(id) ON DELETE CASCADE,
    caisse_id UUID NOT NULL REFERENCES caisse(id) ON DELETE CASCADE,
    PRIMARY KEY (utilisateur_id, caisse_id)
);

-- D-08 / RG-SEC-004 : jeton opaque aleatoire, stocke HACHE, revocable immediatement.
CREATE TABLE session_utilisateur (
    id UUID PRIMARY KEY,
    utilisateur_id UUID NOT NULL REFERENCES utilisateur(id) ON DELETE CASCADE,
    jeton_hache VARCHAR(100) NOT NULL UNIQUE,
    cree_le TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    derniere_activite TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    revoquee_le TIMESTAMPTZ
);

CREATE TABLE parametre (
    id UUID PRIMARY KEY,
    cle VARCHAR(100) NOT NULL,
    valeur TEXT,
    portee VARCHAR(30) NOT NULL CHECK (portee IN ('ENTREPRISE', 'ROLE', 'CLIENT', 'PRODUIT', 'TYPE_DOCUMENT', 'CATEGORIE')),
    type_cible VARCHAR(30) NOT NULL CHECK (type_cible IN ('ENTREPRISE', 'ROLE', 'CLIENT', 'PRODUIT', 'TYPE_DOCUMENT', 'CATEGORIE')),
    id_cible TEXT,
    a_fixer BOOLEAN NOT NULL DEFAULT FALSE,
    commentaire TEXT,
    version INTEGER NOT NULL DEFAULT 0,
    cree_le TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

-- Une portee ENTREPRISE n'a pas de cible : COALESCE rend l'unicite utilisable avec NULL.
CREATE UNIQUE INDEX ux_parametre_cible
    ON parametre(cle, portee, type_cible, COALESCE(id_cible, ''));

CREATE TABLE historique_configuration (
    id UUID PRIMARY KEY,
    parametre_id UUID NOT NULL REFERENCES parametre(id) ON DELETE CASCADE,
    ancienne_valeur TEXT,
    nouvelle_valeur TEXT,
    motif VARCHAR(300) NOT NULL,
    date TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    auteur_id UUID NOT NULL REFERENCES utilisateur(id) ON DELETE RESTRICT
);
