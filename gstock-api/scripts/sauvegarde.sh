#!/usr/bin/env bash
# RG-EXP-001 et 002 : sauvegarde logique chiffree par empreinte, copie sur un support distinct,
# retention de 14 versions et journalisation. Usage : ./scripts/sauvegarde.sh [TYPE]
set -euo pipefail
. "$(dirname "$0")/lib/exploitation.sh"

TYPE="${1:-${GSTOCK_TYPE_SAUVEGARDE:-QUOTIDIENNE}}"
verifier_type "$TYPE"
verifier_identifiant "$GSTOCK_BACKUP_ACTEUR"

mkdir -p "$GSTOCK_BACKUP_DIR" "$GSTOCK_BACKUP_COPIE"
chmod 700 "$GSTOCK_BACKUP_DIR" "$GSTOCK_BACKUP_COPIE"

NOM="sauvegarde-${TYPE}-$(date -u +%Y%m%dT%H%M%S%N).dump"
TEMPORAIRE="$(mktemp "$GSTOCK_BACKUP_DIR/.en-cours.XXXXXX")"
trap 'rm -f "$TEMPORAIRE"' EXIT

pg_dump_db >"$TEMPORAIRE"
[ -s "$TEMPORAIRE" ] || { echo "La sauvegarde est vide." >&2; exit 1; }
EMPREINTE="$(sha256sum "$TEMPORAIRE" | cut -d' ' -f1)"
TAILLE="$(stat -c %s "$TEMPORAIRE")"

mv "$TEMPORAIRE" "$GSTOCK_BACKUP_DIR/$NOM"
chmod 600 "$GSTOCK_BACKUP_DIR/$NOM"
cp "$GSTOCK_BACKUP_DIR/$NOM" "$GSTOCK_BACKUP_COPIE/$NOM"
chmod 600 "$GSTOCK_BACKUP_COPIE/$NOM"

for repertoire in "$GSTOCK_BACKUP_DIR" "$GSTOCK_BACKUP_COPIE"; do
  printf '%s  %s\n' "$EMPREINTE" "$NOM" >"$repertoire/$NOM.sha256"
  printf 'type=%s\ncree_le=%s\ntaille_octets=%s\nempreinte_sha256=%s\nbase=%s\n' \
    "$TYPE" "$(date -u +%Y-%m-%dT%H:%M:%SZ)" "$TAILLE" "$EMPREINTE" "$GSTOCK_DB" \
    >"$repertoire/$NOM.meta"
  chmod 600 "$repertoire/$NOM.sha256" "$repertoire/$NOM.meta"
done

ID_SAUVEGARDE="$(psql_db -Atc 'SELECT uuidv7()')"
journaliser "SAUVEGARDE_CREEE" "SAUVEGARDE" "$ID_SAUVEGARDE" "" \
  "$NOM;$EMPREINTE" "Sauvegarde $TYPE de la base $GSTOCK_DB"

# RG-EXP-001 : seules les 14 dernieres versions sont conservees, sur les deux supports.
A_SUPPRIMER="$(find "$GSTOCK_BACKUP_DIR" -maxdepth 1 -type f -name 'sauvegarde-*.dump' \
  -printf '%T@ %f\n' | sort -n | head -n -"$GSTOCK_BACKUP_RETENTION" | cut -d' ' -f2- || true)"
if [ -n "$A_SUPPRIMER" ]; then
  while IFS= read -r ancien; do
    for repertoire in "$GSTOCK_BACKUP_DIR" "$GSTOCK_BACKUP_COPIE"; do
      rm -f "$repertoire/$ancien" "$repertoire/$ancien.sha256" "$repertoire/$ancien.meta"
    done
  done <<<"$A_SUPPRIMER"
fi

echo "$GSTOCK_BACKUP_DIR/$NOM"
