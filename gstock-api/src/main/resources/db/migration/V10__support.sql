-- V10 : tracabilite et support.
-- M-08 : references polymorphiques (typeObjet, idObjet) pour l'audit, les PJ, les notifications,
-- les autorisations et la source des mouvements. Les liens metier forts restent de vraies FK.

CREATE TABLE journal_audit (
    id UUID PRIMARY KEY,
    action VARCHAR(80) NOT NULL,
    type_objet VARCHAR(60) NOT NULL,
    id_objet UUID,
    valeur_avant TEXT,
    valeur_apres TEXT,
    motif VARCHAR(300),
    date TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    acteur_id UUID NOT NULL REFERENCES utilisateur(id) ON DELETE RESTRICT,
    correlation_id VARCHAR(80)
);

CREATE INDEX ix_audit_objet ON journal_audit(type_objet, id_objet);
CREATE INDEX ix_audit_date ON journal_audit(date);

-- D-23 / M-20 : trace immuable, sans statut ni expiration. L'approbateur voyage dans la requete.
CREATE TABLE autorisation_sur_place (
    id UUID PRIMARY KEY,
    type_action VARCHAR(80) NOT NULL,
    type_objet VARCHAR(60) NOT NULL,
    id_objet UUID,
    valeurs_operation TEXT,
    motif VARCHAR(300) NOT NULL,
    date TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    demandeur_id UUID NOT NULL REFERENCES utilisateur(id) ON DELETE RESTRICT,
    approbateur_id UUID NOT NULL REFERENCES utilisateur(id) ON DELETE RESTRICT,
    permission_requise VARCHAR(80) NOT NULL,
    auto_autorisation BOOLEAN NOT NULL DEFAULT FALSE,
    CONSTRAINT ck_approbateur_demandeur CHECK (
        approbateur_id <> demandeur_id OR auto_autorisation = TRUE
    )
);

CREATE TABLE notification (
    id UUID PRIMARY KEY,
    type VARCHAR(60) NOT NULL,
    priorite VARCHAR(20) NOT NULL CHECK (priorite IN ('BASSE', 'NORMALE', 'HAUTE', 'CRITIQUE')),
    type_objet_lie VARCHAR(60),
    id_objet_lie UUID,
    echeance TIMESTAMPTZ,
    lu_le TIMESTAMPTZ,
    traitee_le TIMESTAMPTZ,
    motif_cloture VARCHAR(300),
    destinataire_utilisateur_id UUID REFERENCES utilisateur(id) ON DELETE CASCADE,
    destinataire_role_id UUID REFERENCES role(id) ON DELETE CASCADE,
    cree_le TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT ck_notification_destinataire CHECK (
        (destinataire_utilisateur_id IS NOT NULL AND destinataire_role_id IS NULL)
        OR (destinataire_utilisateur_id IS NULL AND destinataire_role_id IS NOT NULL)
    )
);

CREATE TABLE evenement_outbox (
    id UUID PRIMARY KEY,
    type VARCHAR(80) NOT NULL,
    charge JSONB NOT NULL,
    installation_id UUID NOT NULL,
    cree_le TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    publie_le TIMESTAMPTZ
);

CREATE TABLE cle_idempotence (
    cle VARCHAR(200) PRIMARY KEY,
    empreinte_requete VARCHAR(128) NOT NULL,
    reponse JSONB,
    cree_le TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE compteur_numerotation (
    type_document VARCHAR(40) NOT NULL,
    periode SMALLINT NOT NULL CHECK (periode BETWEEN 2000 AND 9999),
    dernier_numero BIGINT NOT NULL DEFAULT 0 CHECK (dernier_numero >= 0),
    PRIMARY KEY (type_document, periode)
);

CREATE TABLE import_fichier (
    id UUID PRIMARY KEY,
    type_donnees VARCHAR(40) NOT NULL,
    fichier_source VARCHAR(300) NOT NULL,
    empreinte VARCHAR(128) NOT NULL UNIQUE,
    statut VARCHAR(20) NOT NULL DEFAULT 'PREPARE' CHECK (statut IN ('PREPARE', 'SIMULE', 'CONFIRME', 'EXECUTE')),
    cree_le TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    execute_le TIMESTAMPTZ,
    lance_par UUID NOT NULL REFERENCES utilisateur(id) ON DELETE RESTRICT
);

CREATE TABLE ligne_import_fichier (
    import_id UUID NOT NULL REFERENCES import_fichier(id) ON DELETE CASCADE,
    numero_ligne INTEGER NOT NULL CHECK (numero_ligne > 0),
    statut VARCHAR(20) NOT NULL CHECK (statut IN ('VALIDE', 'ERREUR', 'CONFLIT')),
    message TEXT,
    PRIMARY KEY (import_id, numero_ligne)
);
