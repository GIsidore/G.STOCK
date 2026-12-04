# G.STOCK — Interface web

Coquille Angular 21 (standalone, signals) et Tailwind 4 pour G.STOCK.
Interface intégralement française, conformément à la spécification V1.3.

## Démarrage

```bash
npm install
npm start             # http://localhost:4200, proxy /api vers http://localhost:8080
```

Le backend doit être démarré séparément (`mvn spring-boot:run` dans `..`).
En production, l'API est servie sur la même origine ; la variable runtime
`window.__GSTOCK_API_URL__` permet de surcharger `apiUrl` sans recompiler.

## Vérification

```bash
npm run build         # compilation de production
npm test -- --watch=false
```

## Conventions

- Noms métier en français, noms techniques en anglais ; composants standalone, `OnPush`, signals.
- Aucune dépendance d'icônes : `<app-icon>` utilise un petit registre SVG local, jamais d'emoji.
- Le jeton opaque est gardé dans `sessionStorage` (durée de l'onglet), jamais dans un cookie ni
  dans `localStorage`. Aucun droit n'est cru côté client : `GET /api/v1/auth/me` fait foi.
- Chaque requête API porte `X-Correlation-Id` ; les erreurs suivent le contrat
  `{ code, message, correlationId, details }` et sont affichées en français, sans trace technique.
- Les écrans métier sont livrés par tranches testées ; chaque tranche n'ajoute ses routes qu'une
  fois ses tests verts. Le tableau de bord et l'administration sont livrés avec leurs tests.
- Design system commun : surfaces, boutons, champs, badges de statut traduits, alertes et états
  vides partagent les mêmes classes `gst-*` ; les couleurs sémantiques sont toujours accompagnées
  d'un libellé. Deux réglages de confort (contraste renforcé, texte agrandi) sont propres à la
  session et ne changent ni les données ni les droits.
- `ApiService` est le seul accès HTTP des écrans : il n'examine jamais les permissions. Les clefs
  d'idempotence sont générées côté client (UUID v7) et envoyées sur les POST de validation.

## État

- J1 tranche 3 : coquille, navigation, connexion, erreurs, icônes et tests en place.
- J2 backend : terminé et vérifié (catalogue, stock, transferts, validation de vente).
- J3 backend : terminé et vérifié (achats, réceptions, frais d'approche, retours et paiements fournisseurs).
- J4 backend : terminé et vérifié (idempotence de vente, duplicata de facture, régularisation et désaffectation).
- J5 backend : terminé et vérifié (paiements, crédit, échéanciers et caisse).
- J6 backend : terminé et vérifié (retours, avoirs, annulations, clôture du reste à livrer et remboursements).
- J7 backend : terminé et vérifié (autorisations sur place, alerte vente sans paiement, exports
  périmétrés, imports simulés et impressions de documents de gestion).
- J8 : retiré en V1.3 (certification fiscale hors périmètre).
- J9 backend : terminé et vérifié (sauvegarde/restauration, mise à jour avec retour arrière,
  clôture de caisse avec sauvegarde, coupure/redémarrage, journaux techniques et santé base).
- J9 frontend : aucun écran d'exploitation ajouté ; la configuration technique reste hors du
  navigateur (variables d'environnement et fichiers protégés, RG-EXP-009).
- J10 : recette technique prête (canevas cas A à G et couverture `S-01` à `S-23` vérifiés) ;
  le déroulement sur deux postes du LAN et la signature du pilote restent à faire.
- Interface, tranche 1 : catalogue (recherche et prix en FCFA), consultation du stock par couple
  produit/dépôt, création et validation idempotente d'une vente, alertes avec traitement motivé.
- Interface, tranche 2 : achats (brouillon → réception → validation idempotente → règlement
  fournisseur), encaissements (client lu sur la vente), retours avec décision contrôlée, clôture
  de caisse avec sauvegarde annoncée, export CSV et import avec simulation obligatoire.
  Toutes les données viennent des endpoints de lecture du backend (`LectureController`) ; le
  périmètre dépôts/caisses est appliqué côté serveur, jamais calculé dans le navigateur.
  Les données d'administration sont désormais servies par le backend (voir plus bas).
- Interface, tranche 3 : crédit et échéanciers (exposition calculée par le serveur, avances
  signalées mais non déduites), livraisons (quantités relues ligne par ligne, enregistrement
  idempotent, impression du bon), annulations et clôture du reste à livrer (autorisation distincte
  obligatoire), remboursements (crédit client identifié, caisse explicite pour les espèces) et
  documents (facture, livraison, retour ; duplicata signalé). Clés de rejeu stables sur chaque POST.
- Ergonomie appliquée à tous les écrans : hiérarchie titrée, champs et boutons généreux, focus
  visible, navigation regroupée par tâche, états vides explicites, messages d'erreur métier en
  français et lien d'évitement vers le contenu principal.
- Création des référentiels : le catalogue crée un produit, la page Achats crée un fournisseur,
  la page Ventes crée un client. Chaque formulaire lit ses listes au serveur, envoie un UUID v7,
  rafraîchit la liste et sélectionne immédiatement le nouvel élément pour le document en cours.
  Les messages d'erreur restent ceux du backend (`messageMetier`/`ApiError`).
- Tableau de bord simplifié : trois actions (« Vendre », « Encaisser », « Contrôler le stock »),
  deux chiffres du mois et deux diagrammes servis par `GET /api/v1/dashboard/charts` (barres des
  ventes des sept derniers jours, anneau du stock valorisé par dépôt). Les séries et les indicateurs
  absents de la réponse ne sont pas affichés : aucune donnée n'est déduite ni estimée côté
  navigateur. Les états « aucune donnée » restent explicites.
- Administration guidée : « Que souhaitez-vous faire ? » ouvre une seule tâche à la fois et ne
  charge que ses données. Comptes (UUID v7, rôles, dépôts et caisses lus au serveur), paramètres
  historisés avec recherche et un seul éditeur affiché, journal d'audit et sauvegardes. Chaque
  tâche affiche le message du serveur si la permission manque ; le navigateur ne calcule aucun droit.
- Vérifications : `npm test -- --watch=false` (35 tests) et `npm run build` verts sans
  avertissement ; `mvn verify` vert côté backend (80 tests, dont 16 tests d'intégration de lecture).
