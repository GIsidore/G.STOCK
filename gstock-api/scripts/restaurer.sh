#!/usr/bin/env bash
# RG-EXP-002 et 003 : verification d'integrite avant restauration, puis controle apres coup.
# Usage : ./scripts/restaurer.sh <fichier.dump|nom de fichier>
set -euo pipefail
. "$(dirname "$0")/lib/exploitation.sh"

CIBLE="${1:-}"
[ -n "$CIBLE" ] || { echo "Indique le fichier de sauvegarde a restaurer." >&2; exit 1; }
NOM="$(basename "$CIBLE")"
FICHIER="$GSTOCK_BACKUP_DIR/$NOM"
if [ ! -f "$FICHIER" ]; then
  FICHIER="$GSTOCK_BACKUP_COPIE/$NOM"
fi
[ -f "$FICHIER" ] || { echo "Sauvegarde introuvable : $NOM" >&2; exit 1; }

# Le controle d'integrite porte sur le fichier reellement restaure, pas sur une copie supposee.
ATTENDU="$(awk '{print $1}' "$FICHIER.sha256" 2>/dev/null || true)"
[ -n "$ATTENDU" ] || { echo "Empreinte absente pour $NOM : restauration refusee." >&2; exit 1; }
CONSTATE="$(sha256sum "$FICHIER" | cut -d' ' -f1)"
if [ "$CONSTATE" != "$ATTENDU" ]; then
  echo "Integrite compromise pour $NOM : restauration refusee." >&2
  exit 1
fi
[ -f "$FICHIER.meta" ] || { echo "Metadata absente pour $NOM : restauration refusee." >&2; exit 1; }

TEMPORAIRE="$(mktemp "${TMPDIR:-/tmp}/gstock-restauration.XXXXXX")"
trap 'rm -f "$TEMPORAIRE"' EXIT
cat "$FICHIER" >"$TEMPORAIRE"

# --clean ne supprime que les objets presents dans la sauvegarde : un objet cree apres coup
# survivrait. On vide donc le schema public pour que la restauration soit exacte et complete.
psql_db -c "DROP SCHEMA public CASCADE; CREATE SCHEMA public; GRANT ALL ON SCHEMA public TO gstock_app;" >/dev/null
docker compose exec -T postgres pg_restore -U gstock_app -d "$GSTOCK_DB" \
  --no-owner --no-privileges <"$TEMPORAIRE"

if ! psql_db -Atc "SELECT to_regclass('public.flyway_schema_history') IS NOT NULL" | grep -q '^t$'; then
  echo "Restauration incomplete : historique Flyway absent." >&2
  exit 1
fi
if ! psql_db -Atc "SELECT count(*) > 0 FROM flyway_schema_history WHERE success" | grep -q '^t$'; then
  echo "Restauration incomplete : aucune migration reussie." >&2
  exit 1
fi

journaliser "SAUVEGARDE_RESTAUREE" "SAUVEGARDE" "$(psql_db -Atc 'SELECT uuidv7()')" "" \
  "$NOM;$CONSTATE" "Restauration de la base $GSTOCK_DB"
echo "Restauration verifiee : $NOM"
