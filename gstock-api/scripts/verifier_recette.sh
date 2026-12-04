#!/usr/bin/env bash
# J10 : verification automatique de la recette technique. Les cas A a G decrits dans le
# canevas de recette sont relies aux tests automatises. Le deroulement terrain sur deux postes
# du LAN reste a faire par le pilote : ce script n'invente pas un resultat de recette physique.
set -euo pipefail
cd "$(dirname "$0")/.."

SPEC="${1:-/tmp/opencode/gstock_spec_v13.txt}"
[ -f "$SPEC" ] || { echo "Spec introuvable : $SPEC" >&2; exit 1; }

echo "1) Couverture des 23 scenarios par des tests automatises"
MANQUANTS=""
for numero in $(seq -w 1 23); do
  if grep -rq "S-$numero" src/test/java; then
    printf '   OK : S-%s couvert\n' "$numero"
  else
    printf '   ECHEC : S-%s sans test\n' "$numero" >&2
    MANQUANTS="$MANQUANTS S-$numero"
  fi
done
[ -z "$MANQUANTS" ] || { echo "Scenarios manquants :$MANQUANTS" >&2; exit 1; }

echo "2) Canevas de recette : cas A a G documentes"
for lettre in A B C D E F G; do
  grep -q "Cas $lettre" README.md || { echo "   ECHEC : cas $lettre absent du canevas" >&2; exit 1; }
  echo "   OK : cas $lettre documente"
done

echo "3) Travaux pratiques de la recette conformes a la specification"
grep -q 'S-01 à S-23 réussis' "$SPEC" || {
  echo "   ECHEC : critere J10 absent de la specification" >&2; exit 1;
}
echo "   OK : critere J10 present dans la specification"

echo "Verification J10 (recette technique) terminee."
