-- V13 : donnees de reference et parametres de developpement.
-- Les UUID des roles sont fixes pour rendre les scripts reproductibles. Aucun mot de passe n'est ecrit ici :
-- le premier administrateur sera cree au demarrage depuis une variable d'environnement (jalon J1, tranche 2).
-- Les valeurs « a fixer avec le pilote » sont des valeurs DEV conservatrices et sont toutes marquees a_fixer.

INSERT INTO entreprise (id, nom, adresse, telephone, devise, decimales_devise)
VALUES ('00000000-0000-7000-8000-000000000010', 'Entreprise de demonstration', NULL, NULL, 'FCFA', 0);

INSERT INTO role (id, nom, predefini) VALUES
    ('00000000-0000-7000-8000-000000000001', 'ADMINISTRATEUR', TRUE),
    ('00000000-0000-7000-8000-000000000002', 'RESPONSABLE', TRUE),
    ('00000000-0000-7000-8000-000000000003', 'VENDEUR', TRUE),
    ('00000000-0000-7000-8000-000000000004', 'MAGASINIER', TRUE),
    ('00000000-0000-7000-8000-000000000005', 'CAISSIER', TRUE);

INSERT INTO permission (code, description) VALUES
    ('CATALOGUE_LIRE', 'Consulter le catalogue'),
    ('CATALOGUE_GERER', 'Creer et modifier le catalogue'),
    ('PRIX_MODIFIER', 'Modifier les prix et tarifs'),
    ('STOCK_LIRE', 'Consulter les stocks'),
    ('STOCK_MOUVEMENT', 'Faire les receptions et les transferts'),
    ('STOCK_CORRIGER', 'Corriger les stocks'),
    ('STOCK_REGULARISER', 'Autoriser une regularisation de stock'),
    ('INVENTAIRE_GERER', 'Gerer les inventaires'),
    ('ACHAT_GERER', 'Gerer les achats'),
    ('RECEPTION_VALIDER', 'Valider une reception'),
    ('DEVIS_GERER', 'Gerer les devis'),
    ('VENTE_CREER', 'Creer une vente'),
    ('VENTE_AUTORISER_REMISE', 'Autoriser une remise hors plafond'),
    ('VENTE_ANNULER', 'Annuler une vente'),
    ('LIVRAISON_GERER', 'Gerer les livraisons'),
    ('LIVRAISON_FORCER', 'Forcer une livraison'),
    ('CLIENT_GERER', 'Gerer les clients'),
    ('CREDIT_PLAFOND_DEFINIR', 'Definir un plafond de credit'),
    ('CREDIT_DEPASSER', 'Depasser un plafond de credit'),
    ('PAIEMENT_ENCAISSER', 'Encaisser un paiement'),
    ('REMBOURSEMENT_REALISER', 'Realiser un remboursement'),
    ('RETOUR_CREER', 'Creer un retour'),
    ('RETOUR_VALIDER', 'Valider un retour'),
    ('RETOUR_RETENUE', 'Appliquer une retenue sur retour'),
    ('CAISSE_OUVRIR_CLOTURER', 'Ouvrir et cloturer une caisse'),
    ('CAISSE_DECAISSER', 'Faire un decaissement'),
    ('RAPPORT_LIRE', 'Consulter les rapports'),
    ('EXPORT_SENSIBLE', 'Exporter des donnees sensibles'),
    ('IMPORT_EXECUTER', 'Executer un import'),
    ('AUDIT_LIRE', 'Consulter le journal d audit'),
    ('UTILISATEUR_GERER', 'Gerer les utilisateurs'),
    ('ROLE_GERER', 'Gerer les roles'),
    ('PARAMETRE_MODIFIER', 'Modifier les parametres'),
    ('SAUVEGARDE_GERER', 'Gerer les sauvegardes'),
    ('PAIEMENT_VERIFIER', 'Verifier un paiement non especes'),
    ('ECHEANCIER_MODIFIER', 'Modifier un echeancier'),
    ('LIVRAISON_CLOTURER_RESTE', 'Cloturer le reste a livrer'),
    ('STOCK_DESAFFECTER', 'Desaffecter une reservation'),
    ('SOLDE_INITIAL_GERER', 'Gerer les soldes initiaux'),
    ('FACTURE_LIRE', 'Consulter, imprimer et reimprimer une facture');

WITH attribution(nom, codes) AS (
    VALUES
    ('ADMINISTRATEUR', ARRAY[
        'CATALOGUE_LIRE', 'CATALOGUE_GERER', 'PRIX_MODIFIER', 'STOCK_LIRE', 'STOCK_MOUVEMENT',
        'STOCK_CORRIGER', 'STOCK_REGULARISER', 'INVENTAIRE_GERER', 'ACHAT_GERER', 'RECEPTION_VALIDER',
        'DEVIS_GERER', 'VENTE_CREER', 'VENTE_AUTORISER_REMISE', 'VENTE_ANNULER', 'LIVRAISON_GERER',
        'LIVRAISON_FORCER', 'CLIENT_GERER', 'CREDIT_PLAFOND_DEFINIR', 'CREDIT_DEPASSER', 'PAIEMENT_ENCAISSER',
        'REMBOURSEMENT_REALISER', 'RETOUR_CREER', 'RETOUR_VALIDER', 'RETOUR_RETENUE',
        'CAISSE_OUVRIR_CLOTURER', 'CAISSE_DECAISSER', 'RAPPORT_LIRE', 'EXPORT_SENSIBLE', 'IMPORT_EXECUTER',
        'AUDIT_LIRE', 'UTILISATEUR_GERER', 'ROLE_GERER', 'PARAMETRE_MODIFIER', 'SAUVEGARDE_GERER',
        'PAIEMENT_VERIFIER', 'ECHEANCIER_MODIFIER', 'LIVRAISON_CLOTURER_RESTE', 'STOCK_DESAFFECTER',
        'SOLDE_INITIAL_GERER', 'FACTURE_LIRE']::VARCHAR(80)[]),
    ('RESPONSABLE', ARRAY[
        'CATALOGUE_LIRE', 'CATALOGUE_GERER', 'PRIX_MODIFIER', 'STOCK_LIRE', 'STOCK_MOUVEMENT',
        'STOCK_CORRIGER', 'STOCK_REGULARISER', 'INVENTAIRE_GERER', 'ACHAT_GERER', 'RECEPTION_VALIDER',
        'DEVIS_GERER', 'VENTE_CREER', 'VENTE_AUTORISER_REMISE', 'VENTE_ANNULER', 'LIVRAISON_GERER',
        'LIVRAISON_FORCER', 'CLIENT_GERER', 'CREDIT_PLAFOND_DEFINIR', 'CREDIT_DEPASSER', 'PAIEMENT_ENCAISSER',
        'REMBOURSEMENT_REALISER', 'RETOUR_CREER', 'RETOUR_VALIDER', 'RETOUR_RETENUE',
        'CAISSE_OUVRIR_CLOTURER', 'CAISSE_DECAISSER', 'RAPPORT_LIRE', 'EXPORT_SENSIBLE', 'IMPORT_EXECUTER',
        'AUDIT_LIRE', 'PAIEMENT_VERIFIER', 'ECHEANCIER_MODIFIER', 'LIVRAISON_CLOTURER_RESTE',
        'STOCK_DESAFFECTER', 'SOLDE_INITIAL_GERER', 'FACTURE_LIRE']::VARCHAR(80)[]),
    ('VENDEUR', ARRAY[
        'CATALOGUE_LIRE', 'STOCK_LIRE', 'DEVIS_GERER', 'VENTE_CREER', 'LIVRAISON_GERER',
        'CLIENT_GERER', 'RETOUR_CREER', 'FACTURE_LIRE']::VARCHAR(80)[]),
    ('MAGASINIER', ARRAY[
        'CATALOGUE_LIRE', 'CATALOGUE_GERER', 'STOCK_LIRE', 'STOCK_MOUVEMENT', 'STOCK_CORRIGER',
        'INVENTAIRE_GERER', 'ACHAT_GERER', 'RECEPTION_VALIDER', 'LIVRAISON_GERER',
        'RETOUR_CREER', 'RETOUR_VALIDER', 'STOCK_DESAFFECTER']::VARCHAR(80)[]),
    ('CAISSIER', ARRAY[
        'CATALOGUE_LIRE', 'PAIEMENT_ENCAISSER', 'REMBOURSEMENT_REALISER', 'CAISSE_OUVRIR_CLOTURER',
        'CAISSE_DECAISSER', 'PAIEMENT_VERIFIER', 'FACTURE_LIRE']::VARCHAR(80)[])
)
INSERT INTO role_permission (role_id, permission_code)
SELECT r.id, p.code
FROM attribution a
JOIN role r ON r.nom = a.nom
CROSS JOIN LATERAL unnest(a.codes) AS p(code);

INSERT INTO unite_mesure (id, code, libelle, precision_decimales)
VALUES ('00000000-0000-7000-8000-000000000024', 'PIECE', 'Piece (unite de developpement)', 0);

INSERT INTO categorie_produit (id, nom)
VALUES ('00000000-0000-7000-8000-000000000023', 'GENERAL');

INSERT INTO categorie_commerciale (id, nom) VALUES
    ('00000000-0000-7000-8000-000000000021', 'Detail'),
    ('00000000-0000-7000-8000-000000000022', 'Gros');

INSERT INTO depot (id, code, nom, actif)
VALUES ('00000000-0000-7000-8000-000000000011', 'PRINCIPAL', 'Depot principal (developpement)', TRUE);

INSERT INTO caisse (id, code, nom, active)
VALUES ('00000000-0000-7000-8000-000000000012', 'PRINCIPALE', 'Caisse principale (developpement)', TRUE);

INSERT INTO mode_paiement (code, libelle, especes, reference_obligatoire, actif) VALUES
    ('ESPECES', 'Especes', TRUE, FALSE, TRUE),
    ('MOBILE_MONEY', 'Mobile money', FALSE, TRUE, TRUE),
    ('VIREMENT', 'Virement', FALSE, TRUE, TRUE),
    ('CHEQUE', 'Cheque', FALSE, TRUE, TRUE),
    ('AUTRE', 'Autre mode', FALSE, FALSE, TRUE);

-- Parametres : portee globale sauf mention contraire. Les valeurs marquees a_fixer sont
-- conservatrices et ne doivent pas etre presentees comme des decisions metier.
INSERT INTO parametre (id, cle, valeur, portee, type_cible, id_cible, a_fixer, commentaire) VALUES
    (uuidv7(), 'DEVISE_PRINCIPALE', 'FCFA', 'ENTREPRISE', 'ENTREPRISE', NULL, FALSE, NULL),
    (uuidv7(), 'DECIMALES_DEVISE', '0', 'ENTREPRISE', 'ENTREPRISE', NULL, FALSE, NULL),
    (uuidv7(), 'CATEGORIES_COMMERCIALES', 'Detail,Gros', 'ENTREPRISE', 'ENTREPRISE', NULL, FALSE, NULL),
    (uuidv7(), 'SEUIL_VENTE_SOUS_LE_COUT', '0', 'ENTREPRISE', 'ENTREPRISE', NULL, TRUE, 'A fixer avec le pilote'),
    (uuidv7(), 'SEUIL_CORRECTION_STOCK_AUTORISATION', '0', 'ENTREPRISE', 'ENTREPRISE', NULL, TRUE, 'A fixer avec le pilote'),
    (uuidv7(), 'ACOMPTE_MINIMUM_CREDIT', '0', 'ENTREPRISE', 'ENTREPRISE', NULL, TRUE, 'A fixer avec le pilote'),
    (uuidv7(), 'DELAI_PAIEMENT_DEFAUT_CLIENT', '7', 'CLIENT', 'CLIENT', NULL, FALSE, '7, 15 ou 30 jours'),
    (uuidv7(), 'VALIDITE_DEVIS_JOURS', '30', 'ENTREPRISE', 'ENTREPRISE', NULL, FALSE, NULL),
    (uuidv7(), 'ALERTE_VENTE_SANS_PAIEMENT_JOURS', '7', 'ENTREPRISE', 'ENTREPRISE', NULL, FALSE, NULL),
    (uuidv7(), 'TOLERANCE_SUR_RECEPTION', '0', 'ENTREPRISE', 'ENTREPRISE', NULL, FALSE, NULL),
    (uuidv7(), 'SEUIL_JUSTIFICATIF_DECAISSEMENT', '0', 'ENTREPRISE', 'ENTREPRISE', NULL, TRUE, 'A fixer avec le pilote'),
    (uuidv7(), 'SEUIL_STOCK_BAS', '0', 'PRODUIT', 'PRODUIT', NULL, FALSE, NULL),
    (uuidv7(), 'TENTATIVES_CONNEXION', '5', 'ENTREPRISE', 'ENTREPRISE', NULL, FALSE, NULL),
    (uuidv7(), 'DUREE_VERROUILLAGE_MINUTES', '15', 'ENTREPRISE', 'ENTREPRISE', NULL, FALSE, NULL),
    (uuidv7(), 'EXPIRATION_INACTIVITE_MINUTES', '30', 'ENTREPRISE', 'ENTREPRISE', NULL, FALSE, NULL),
    (uuidv7(), 'CONSERVATION_CLES_IDEMPOTENCE_HEURES', '24', 'ENTREPRISE', 'ENTREPRISE', NULL, FALSE, NULL),
    (uuidv7(), 'CONSERVATION_JOURNAUX_TECHNIQUES_JOURS', '90', 'ENTREPRISE', 'ENTREPRISE', NULL, FALSE, NULL),
    (uuidv7(), 'CONSERVATION_AUDIT_JOURS', NULL, 'CATEGORIE', 'CATEGORIE', NULL, TRUE, 'Duree legale a confirmer'),
    (uuidv7(), 'SAUVEGARDE_AUTO', 'QUOTIDIENNE:14', 'ENTREPRISE', 'ENTREPRISE', NULL, FALSE, NULL),
    (uuidv7(), 'PLAFOND_REGULARISATION_QUANTITE_JOUR', '0', 'ENTREPRISE', 'ENTREPRISE', NULL, TRUE, 'A fixer avec le pilote'),
    (uuidv7(), 'DELAI_COMPTAGE_CONTROLE_JOURS', '7', 'ENTREPRISE', 'ENTREPRISE', NULL, FALSE, NULL),
    (uuidv7(), 'SEUIL_LIVRAISON_PAIEMENT_NON_VERIFIE', '0', 'ENTREPRISE', 'ENTREPRISE', NULL, TRUE, 'A fixer avec le pilote'),
    (uuidv7(), 'SEUIL_REMBOURSEMENT_AUTORISATION', '0', 'ENTREPRISE', 'ENTREPRISE', NULL, TRUE, 'A fixer avec le pilote');

INSERT INTO parametre (id, cle, valeur, portee, type_cible, id_cible, a_fixer, commentaire)
SELECT uuidv7(), 'FORMAT_NUMEROTATION', format, 'TYPE_DOCUMENT', 'TYPE_DOCUMENT', type_document, FALSE, NULL
FROM (VALUES
    ('DEV', 'DEV-AAAA-NNNNNN'),
    ('VTE', 'VTE-AAAA-NNNNNN'),
    ('FAC', 'FAC-AAAA-NNNNNN'),
    ('AVR', 'AVR-AAAA-NNNNNN'),
    ('BL', 'BL-AAAA-NNNNNN'),
    ('ACH', 'ACH-AAAA-NNNNNN'),
    ('RECEPTION', 'REC-AAAA-NNNNNN'),
    ('TRANSFERT', 'TRF-AAAA-NNNNNN'),
    ('INVENTAIRE', 'INV-AAAA-NNNNNN'),
    ('RETOUR_CLIENT', 'RET-AAAA-NNNNNN'),
    ('RETOUR_FOURNISSEUR', 'RTF-AAAA-NNNNNN')
) AS formats(type_document, format);

INSERT INTO parametre (id, cle, valeur, portee, type_cible, id_cible, a_fixer, commentaire)
SELECT uuidv7(), 'REMISE_PLAFOND_PAR_ROLE', '0', 'ROLE', 'ROLE', r.id::text, TRUE, 'A fixer avec le pilote'
FROM role r;
