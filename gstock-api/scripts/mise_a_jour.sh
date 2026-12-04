#!/usr/bin/env bash
# RG-EXP-004 : paquet hors ligne, contrôle de version, d'intégrité et de compatibilité,
# sauvegarde préalable, migrations journalisées. Usage : ./scripts/mise_a_jour.sh <manifest.txt> [--dry-run]
set -euo pipefail
. "$(dirname "$0")/lib/exploitation.sh"

MANIFEST="${1:-}"
MODE="${2:-APPLIQUER}"
[ -f "$MANIFEST" ] || { echo "Manifeste introuvable : $MANIFEST" >&2; exit 1; }
DOSSIER="$(dirname "$MANIFEST")"

lire() {
  awk -F= -v cle="$1" '$1 == cle { sub(/^[^=]*=/, ""); print; exit }' "$MANIFEST"
}
VERSION="$(lire version)"
VERSION_MIN="$(lire version_minimum)"
NOM_PAQUET="$(lire paquet)"
[ -n "$VERSION" ] && [ -n "$VERSION_MIN" ] && [ -n "$NOM_PAQUET" ] || {
  echo "Manifeste incomplet (version, version_minimum, paquet)." >&2; exit 1;
}
PAQUET="$DOSSIER/$NOM_PAQUET"
[ -f "$PAQUET" ] || { echo "Paquet introuvable : $PAQUET" >&2; exit 1; }

ATTENDU="$(awk '{print $1}' "$DOSSIER/manifest.sha256" 2>/dev/null || true)"
CONSTATE="$(sha256sum "$PAQUET" | cut -d' ' -f1)"
[ -n "$ATTENDU" ] || { echo "Empreinte du paquet absente." >&2; exit 1; }
if [ "$ATTENDU" != "$CONSTATE" ]; then
  echo "Intégrité du paquet compromise : mise à jour refusée." >&2
  exit 1
fi

superieure_ou_egale() {
  [ "$(printf '%s\n%s\n' "$2" "$1" | sort -V | tail -n1)" = "$1" ]
}
superieure() {
  superieure_ou_egale "$1" "$2" && [ "$1" != "$2" ]
}
ACTUELLE="$(psql_db -Atc "SELECT valeur FROM parametre WHERE cle = 'VERSION_INSTALLATION' AND id_cible IS NULL LIMIT 1" || true)"
ACTUELLE="${ACTUELLE:-0.0.0}"
if ! superieure_ou_egale "$ACTUELLE" "$VERSION_MIN"; then
  echo "Incompatibilité : la version installée $ACTUELLE est inférieure à $VERSION_MIN." >&2
  exit 1
fi
if ! superieure "$VERSION" "$ACTUELLE"; then
  echo "La version cible $VERSION n'est pas supérieure à $ACTUELLE (rétrogradation refusée)." >&2
  exit 1
fi
MIGRATIONS="$DOSSIER/migrations"
[ -d "$MIGRATIONS" ] || { echo "Dossier de migrations absent du paquet." >&2; exit 1; }

echo "Contrôles OK : $ACTUELLE -> $VERSION (empreinte $CONSTATE)"
if [ "$MODE" = "--dry-run" ]; then
  echo "MODE_CONTROLE_SEUL"
  exit 0
fi

# RG-EXP-004 : sauvegarde préalable sur les deux supports avant toute écriture.
SAUVEGARDE="$(./scripts/sauvegarde.sh PRE_MISE_A_JOUR)"
NOM_SAUVEGARDE="$(basename "$SAUVEGARDE")"
URL="jdbc:postgresql://localhost:5435/$GSTOCK_DB"

mvn -q flyway:migrate \
  -Dgstock.db.url="$URL" \
  -Dgstock.db.user=gstock_app \
  -Dflyway.locations="filesystem:$MIGRATIONS"

if psql_db -Atc "SELECT EXISTS(SELECT 1 FROM parametre WHERE cle = 'VERSION_INSTALLATION' AND id_cible IS NULL)" \
    | grep -q '^t$'; then
  psql_db -c "UPDATE parametre SET valeur = '$VERSION', version = version + 1
              WHERE cle = 'VERSION_INSTALLATION' AND id_cible IS NULL" >/dev/null
else
  psql_db -c "INSERT INTO parametre (id, cle, valeur, portee, type_cible, a_fixer, commentaire)
              VALUES (uuidv7(), 'VERSION_INSTALLATION', '$VERSION', 'ENTREPRISE', 'ENTREPRISE', FALSE,
                      'Version applicative installée')" >/dev/null
fi

journaliser "MISE_A_JOUR_APPLIQUEE" "MISE_A_JOUR" "$(psql_db -Atc 'SELECT uuidv7()')" \
  "$ACTUELLE" "$VERSION" "Paquet $NOM_PAQUET; sauvegarde $NOM_SAUVEGARDE"
echo "Mise à jour appliquée : $ACTUELLE -> $VERSION (retour arrière : $NOM_SAUVEGARDE)"
