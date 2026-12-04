#!/usr/bin/env bash
# RG-EXP-004 : procedeur de recuperation testee. Restaure la sauvegarde faite avant mise a jour.
# Usage : ./scripts/retour_arriere.sh <sauvegarde PRE_MISE_A_JOUR>
set -euo pipefail
. "$(dirname "$0")/lib/exploitation.sh"

SAUVEGARDE="${1:-}"
[ -n "$SAUVEGARDE" ] || { echo "Indique la sauvegarde de retour arriere." >&2; exit 1; }
NOM="$(basename "$SAUVEGARDE")"
grep -q '^type=PRE_MISE_A_JOUR$' "$GSTOCK_BACKUP_DIR/$NOM.meta" || {
  echo "La sauvegarde $NOM n'est pas une sauvegarde préalable à une mise à jour." >&2
  exit 1
}
./scripts/restaurer.sh "$NOM"
journaliser "MISE_A_JOUR_ANNULEE" "MISE_A_JOUR" "$(psql_db -Atc 'SELECT uuidv7()')" \
  "" "$NOM" "Retour arriere applique apres mise a jour"
echo "Retour arriere termine : $NOM"
