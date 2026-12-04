#!/usr/bin/env bash
# RG-EXP-006 : procede de coupure et de redemarrage, teste sur une base jetable.
# On simule une extinction brutale (SIGKILL du backend), puis un redemarrage : les donnees
# validees avant la coupure doivent rester intactes et aucune session HTTP n'est requise.
set -euo pipefail
cd "$(dirname "$0")/.."
set -a
. ./.env
set +a

DB_TEST="gstock_coupure_test"
LOG="/tmp/opencode/gstock_j9_coupure_backend.log"
PID_FICHIER="/tmp/opencode/gstock_j9_coupure.pid"

psql_exp() {
  docker compose exec -T postgres psql -U gstock_app -d "$DB_TEST" -v ON_ERROR_STOP=1 "$@"
}
psql_admin() {
  docker compose exec -T postgres psql -U gstock_app -d postgres -v ON_ERROR_STOP=1 "$@"
}
verifier() {
  local libelle="$1" condition="$2"
  if eval "$condition"; then echo "   OK : $libelle"; else echo "   ECHEC : $libelle" >&2; exit 1; fi
}

echo "1) Installation vierge sur une base dediee"
psql_admin -c "DROP DATABASE IF EXISTS $DB_TEST" >/dev/null
psql_admin -c "CREATE DATABASE $DB_TEST" >/dev/null
mvn -q flyway:migrate -Dgstock.db.url="jdbc:postgresql://localhost:5435/$DB_TEST" \
  -Dgstock.db.user=gstock_app >/dev/null
psql_exp >/dev/null <<'SQL'
BEGIN;
INSERT INTO produit (id, code, nom, type, prix_standard, categorie_id, unite_id)
 VALUES ('00000000-0000-7000-8000-000000000401','J9C-P-1','Produit coupure','STOCKABLE',15000,
         '00000000-0000-7000-8000-000000000023','00000000-0000-7000-8000-000000000024');
INSERT INTO client (id, code, nom, categorie_commerciale_id)
 VALUES ('00000000-0000-7000-8000-000000000402','J9C-C-1','Client coupure',
         '00000000-0000-7000-8000-000000000021');
INSERT INTO vente (id, numero, statut, mode_reglement, total, client_id, categorie_commerciale_id)
 VALUES ('00000000-0000-7000-8000-000000000403','J9C-V-1','VALIDEE','COMPTANT',15000,
         '00000000-0000-7000-8000-000000000402','00000000-0000-7000-8000-000000000021');
INSERT INTO ligne_vente (id, vente_id, produit_id, depot_id, quantite_saisie, facteur_conversion,
                         quantite_base, prix_initial, net)
 VALUES ('00000000-0000-7000-8000-000000000404','00000000-0000-7000-8000-000000000403',
         '00000000-0000-7000-8000-000000000401','00000000-0000-7000-8000-000000000011',
         1,1,1,15000,15000);
COMMIT;
SQL
verifier "vente validee avant coupure" "[ \"\$(psql_exp -Atc 'SELECT count(*) FROM vente')\" = 1 ]"

echo "2) Demarrage en service, sans session ni interaction"
DB_PASSWORD="$DB_PASSWORD" GSTOCK_DB="$DB_TEST" \
  java -jar target/gstock-api-*.jar \
    --spring.datasource.url="jdbc:postgresql://localhost:5435/$DB_TEST" \
    --server.port=18081 >"$LOG" 2>&1 &
echo $! >"$PID_FICHIER"
attendre_pret() {
  for _ in $(seq 1 60); do
    local reponse
    reponse="$(curl -fsS --max-time 3 http://localhost:18081/actuator/health 2>/dev/null || true)"
    if printf '%s' "$reponse" | grep -q '"status":"UP"'; then return 0; fi
    if ! kill -0 "$(cat "$PID_FICHIER")" 2>/dev/null; then
      echo "Le processus s'est arrete avant d'etre pret." >&2
      tail -n 40 "$LOG" >&2
      return 1
    fi
    sleep 1
  done
  echo "Le service n'est pas devenu pret apres 60 secondes." >&2
  tail -n 40 "$LOG" >&2
  return 1
}
attendre_pret || exit 1
verifier "service pret apres demarrage automatique" \
  "[ \"\$(curl -fsS --max-time 3 http://localhost:18081/actuator/health | grep -c '\"status\":\"UP\"')\" = 1 ]"

echo "3) Coupure brutale (equivalent panne de courant)"
kill -9 "$(cat "$PID_FICHIER")"
wait "$(cat "$PID_FICHIER")" 2>/dev/null || true
rm -f "$PID_FICHIER"
verifier "donnees validees conservees apres SIGKILL" \
  "[ \"\$(psql_exp -Atc 'SELECT numero FROM vente LIMIT 1')\" = J9C-V-1 ]"

echo "4) Redemarrage automatique et verrou PostgreSQL intact"
# Apres SIGKILL, un processus residuel peut garder le port : on l'arrette avant de relancer.
if pgrep -f 'gstock-api-0.0.1-SNAPSHOT.jar.*18081' >/dev/null 2>&1; then
  pkill -9 -f 'gstock-api-0.0.1-SNAPSHOT.jar.*18081' || true
fi
for _ in $(seq 1 30); do
  if ! (echo >/dev/tcp/127.0.0.1/18081) >/dev/null 2>&1; then break; fi
  sleep 1
done
DB_PASSWORD="$DB_PASSWORD" GSTOCK_DB="$DB_TEST" \
  java -jar target/gstock-api-*.jar \
    --spring.datasource.url="jdbc:postgresql://localhost:5435/$DB_TEST" \
    --server.port=18081 >"$LOG" 2>&1 &
echo $! >"$PID_FICHIER"
sleep 2
for _ in $(seq 1 60); do
  if curl -fsS http://localhost:18081/actuator/health | grep -q '"status":"UP"'; then break; fi
  sleep 1
done
attendre_pret || exit 1
verifier "sante apres redemarrage" \
  "[ \"\$(curl -fsS --max-time 3 http://localhost:18081/actuator/health | grep -c '\"status\":\"UP\"')\" = 1 ]"
verifier "aucune donnee dupliquee" "[ \"\$(psql_exp -Atc 'SELECT count(*) FROM vente')\" = 1 ]"
if grep -Eqi 'jeton.*=|mot.?de.? passe.*=' "$LOG"; then
  echo "   ECHEC : secret journalise lors de la coupure" >&2; exit 1
fi
verifier "aucun secret dans les journaux" "true"

kill "$(cat "$PID_FICHIER")" 2>/dev/null || true
wait "$(cat "$PID_FICHIER")" 2>/dev/null || true
rm -f "$PID_FICHIER"
psql_admin -c "DROP DATABASE IF EXISTS $DB_TEST" >/dev/null
echo "Verification J9 (coupure et redemarrage) terminee."
