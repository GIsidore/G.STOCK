#!/usr/bin/env bash
# Verifie que les migrations Flyway s'appliquent depuis une base vierge et que les
# invariants critiques sont tenus par la base. Aucune donnee n'est laissee apres le test.
set -euo pipefail
cd "$(dirname "$0")/.."
set -a
. ./.env
set +a

URL="jdbc:postgresql://localhost:5435/gstock_db"
USER="gstock_app"

echo "1) Migration depuis une base vierge"
mvn -q flyway:clean flyway:migrate -Dgstock.db.url="$URL" -Dgstock.db.user="$USER"

echo "2) Presence et unicite des tables"
psql() { docker compose exec -T postgres psql -U "$USER" -d gstock_db "$@"; }
TABLES=$(psql -Atc "SELECT count(*) FROM information_schema.tables WHERE table_schema='public' AND table_type='BASE TABLE' AND table_name <> 'flyway_schema_history';")
[ "$TABLES" -eq 74 ] || { echo "Attendu 74 tables, trouve $TABLES"; exit 1; }
MIGRATIONS=$(psql -Atc "SELECT count(*) FROM flyway_schema_history WHERE success;")
[ "$MIGRATIONS" -eq 16 ] || { echo "Attendu 16 migrations reussies, trouve $MIGRATIONS"; exit 1; }
echo "   $TABLES tables, $MIGRATIONS migrations OK"

SORTIE=$(mktemp)
trap 'rm -f "$SORTIE"' EXIT

doit_echouer() {
    local libelle="$1" sql="$2" code=0
    set +e
    psql -v ON_ERROR_STOP=1 -c "$sql" >"$SORTIE" 2>&1
    code=$?
    set -e
    if [ "$code" -eq 0 ]; then
        echo "   ECHEC : $libelle (la base a accepte une operation interdite)"
        cat "$SORTIE"
        exit 1
    fi
    echo "   OK : $libelle"
}

echo "3) Invariants refuses par la base"
doit_echouer "stock physique jamais negatif" "
BEGIN;
INSERT INTO produit(id,code,nom,type,prix_standard,categorie_id,unite_id)
 VALUES ('00000000-0000-7000-8000-000000000201','TEST-STOCK','Test','STOCKABLE',0,'00000000-0000-7000-8000-000000000023','00000000-0000-7000-8000-000000000024');
INSERT INTO stock_depot(id,produit_id,depot_id,quantite_physique,quantite_reservee)
 VALUES ('00000000-0000-7000-8000-000000000211','00000000-0000-7000-8000-000000000201','00000000-0000-7000-8000-000000000011',1,2);
COMMIT;"

doit_echouer "une seule ligne de stock par produit et depot" "
BEGIN;
INSERT INTO stock_depot(id,produit_id,depot_id)
 VALUES ('00000000-0000-7000-8000-000000000212','00000000-0000-7000-8000-000000000201','00000000-0000-7000-8000-000000000011');
INSERT INTO stock_depot(id,produit_id,depot_id)
 VALUES ('00000000-0000-7000-8000-000000000213','00000000-0000-7000-8000-000000000201','00000000-0000-7000-8000-000000000011');
COMMIT;"

doit_echouer "mouvement de stock immuable" "
BEGIN;
INSERT INTO utilisateur(id,identifiant,nom_complet,mot_de_passe_hache)
 VALUES ('00000000-0000-7000-8000-000000000202','test_invariant','Test','hash-de-developpement');
INSERT INTO mouvement_stock(id,stock_depot_id,type,delta_physique,type_source,id_source,date_operation,auteur_id)
 VALUES ('00000000-0000-7000-8000-000000000214','00000000-0000-7000-8000-000000000211','AJUSTEMENT_POSITIF',1,'TEST','00000000-0000-7000-8000-000000000215',CURRENT_TIMESTAMP,'00000000-0000-7000-8000-000000000202');
UPDATE mouvement_stock SET motif='modification' WHERE id='00000000-0000-7000-8000-000000000214';
COMMIT;"

doit_echouer "somme des tranches egale au montant a payer" "
BEGIN;
INSERT INTO client(id,code,nom,categorie_commerciale_id)
 VALUES ('00000000-0000-7000-8000-000000000203','TEST-CLIENT','Test client','00000000-0000-7000-8000-000000000021');
INSERT INTO vente(id,numero,statut,mode_reglement,total,client_id,categorie_commerciale_id)
 VALUES ('00000000-0000-7000-8000-000000000216','VTE-TEST-1','BROUILLON','CREDIT',100,'00000000-0000-7000-8000-000000000203','00000000-0000-7000-8000-000000000021');
INSERT INTO echeancier(id,vente_id,montant_total)
 VALUES ('00000000-0000-7000-8000-000000000217','00000000-0000-7000-8000-000000000216',100);
INSERT INTO tranche(id,echeancier_id,rang,date_echeance,montant)
 VALUES ('00000000-0000-7000-8000-000000000218','00000000-0000-7000-8000-000000000217',1,CURRENT_DATE,60);
COMMIT;"

doit_echouer "affectation superieure au du de la vente" "
BEGIN;
INSERT INTO paiement_client(id,montant_recu,saisi_par)
 VALUES ('00000000-0000-7000-8000-000000000219',100,'00000000-0000-7000-8000-000000000202');
INSERT INTO vente(id,numero,statut,mode_reglement,total,client_id,categorie_commerciale_id)
 VALUES ('00000000-0000-7000-8000-000000000220','VTE-TEST-2','BROUILLON','COMPTANT',50,'00000000-0000-7000-8000-000000000203','00000000-0000-7000-8000-000000000021');
INSERT INTO affectation_paiement(id,paiement_id,vente_id,montant)
 VALUES ('00000000-0000-7000-8000-000000000221','00000000-0000-7000-8000-000000000219','00000000-0000-7000-8000-000000000220',60);
COMMIT;"

doit_echouer "reduction de creance superieure a l impaye" "
BEGIN;
INSERT INTO vente(id,numero,statut,mode_reglement,total,categorie_commerciale_id)
 VALUES ('00000000-0000-7000-8000-000000000222','VTE-TEST-3','BROUILLON','COMPTANT',50,'00000000-0000-7000-8000-000000000021');
INSERT INTO retour_client(id,vente_id,statut)
 VALUES ('00000000-0000-7000-8000-000000000223','00000000-0000-7000-8000-000000000222','BROUILLON');
INSERT INTO ajustement_creance(id,vente_id,retour_client_id,montant)
 VALUES ('00000000-0000-7000-8000-000000000224','00000000-0000-7000-8000-000000000222','00000000-0000-7000-8000-000000000223',60);
COMMIT;"

doit_echouer "quantite retournee superieure a la quantite livree" "
BEGIN;
INSERT INTO vente(id,numero,statut,mode_reglement,total,categorie_commerciale_id)
 VALUES ('00000000-0000-7000-8000-000000000225','VTE-TEST-4','BROUILLON','COMPTANT',100,'00000000-0000-7000-8000-000000000021');
INSERT INTO ligne_vente(id,vente_id,produit_id,depot_id,quantite_saisie,facteur_conversion,quantite_base,prix_initial,net)
 VALUES ('00000000-0000-7000-8000-000000000226','00000000-0000-7000-8000-000000000225','00000000-0000-7000-8000-000000000201','00000000-0000-7000-8000-000000000011',1,1,1,100,100);
INSERT INTO retour_client(id,vente_id,statut)
 VALUES ('00000000-0000-7000-8000-000000000227','00000000-0000-7000-8000-000000000225','ACCEPTE');
INSERT INTO ligne_retour_client(id,retour_client_id,ligne_vente_id,quantite)
 VALUES ('00000000-0000-7000-8000-000000000228','00000000-0000-7000-8000-000000000227','00000000-0000-7000-8000-000000000226',2);
COMMIT;"

doit_echouer "reference mobile money unique" "
BEGIN;
INSERT INTO paiement_client(id,mode_paiement_code,montant_recu,reference_normalisee,saisi_par)
 VALUES ('00000000-0000-7000-8000-000000000229','MOBILE_MONEY',100,'REF-TEST-1','00000000-0000-7000-8000-000000000202');
INSERT INTO paiement_client(id,mode_paiement_code,montant_recu,reference_normalisee,saisi_par)
 VALUES ('00000000-0000-7000-8000-000000000230','MOBILE_MONEY',50,'REF-TEST-1','00000000-0000-7000-8000-000000000202');
COMMIT;"

doit_echouer "verificateur different de l auteur" "
BEGIN;
INSERT INTO paiement_client(id,mode_paiement_code,montant_recu,statut_verification,saisi_par,verifie_par)
 VALUES ('00000000-0000-7000-8000-000000000232','MOBILE_MONEY',100,'VERIFIE','00000000-0000-7000-8000-000000000202','00000000-0000-7000-8000-000000000202');
COMMIT;"

doit_echouer "vente validee avec au moins une ligne" "
BEGIN;
INSERT INTO vente(id,numero,statut,mode_reglement,total,categorie_commerciale_id)
 VALUES ('00000000-0000-7000-8000-000000000231','VTE-TEST-5','VALIDEE','COMPTANT',10,'00000000-0000-7000-8000-000000000021');
COMMIT;"

echo "4) Un jeu coherent est accepte"
psql -v ON_ERROR_STOP=1 -c "
BEGIN;
INSERT INTO produit(id,code,nom,type,prix_standard,categorie_id,unite_id)
 VALUES ('00000000-0000-7000-8000-000000000201','TEST-STOCK','Test','STOCKABLE',0,'00000000-0000-7000-8000-000000000023','00000000-0000-7000-8000-000000000024');
INSERT INTO vente(id,numero,statut,mode_reglement,total,categorie_commerciale_id)
 VALUES ('00000000-0000-7000-8000-000000000240','VTE-OK-1','VALIDEE','COMPTANT',100,'00000000-0000-7000-8000-000000000021');
INSERT INTO ligne_vente(id,vente_id,produit_id,depot_id,quantite_saisie,facteur_conversion,quantite_base,prix_initial,net)
 VALUES ('00000000-0000-7000-8000-000000000241','00000000-0000-7000-8000-000000000240','00000000-0000-7000-8000-000000000201','00000000-0000-7000-8000-000000000011',1,1,1,100,100);
INSERT INTO facture(id,numero,periode,type,vente_id,nom_client_copie,total)
 VALUES ('00000000-0000-7000-8000-000000000242','FAC-OK-1',2026,'FACTURE','00000000-0000-7000-8000-000000000240','Test',100);
INSERT INTO echeancier(id,vente_id,montant_total)
 VALUES ('00000000-0000-7000-8000-000000000243','00000000-0000-7000-8000-000000000240',100);
INSERT INTO tranche(id,echeancier_id,rang,date_echeance,montant)
 VALUES ('00000000-0000-7000-8000-000000000244','00000000-0000-7000-8000-000000000243',1,CURRENT_DATE,100);
SET CONSTRAINTS ALL IMMEDIATE;
ROLLBACK;" >"$SORTIE" 2>&1 || { cat "$SORTIE"; exit 1; }
echo "   OK : jeu coherent accepte puis annule"

echo "Verification terminee : toutes les migrations et tous les invariants sont verifies."
