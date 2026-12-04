# G.STOCK — API

Socle de l'application G.STOCK (Spring Boot 4 / Java 21 / PostgreSQL / Flyway).
L'interface Angular 21 est sous `web/` (voir `web/README.md`).

## Sources d'autorité

- `../G_STOCK___Spécification_métier_V1_3.docx` : règles `RG-xxx`, décisions `D-xx`, scénarios `S-xx`.
- `../G.STOCK — Modèle conceptuel V1.3.2.md` : structure (70 classes), énumérations, invariants, décisions `M-xx`.
- Le rendu HTML V1.3 est archivé et ignoré (TVA, IFU, certification fiscale supprimés en V1.3).

## Décisions déjà arrêtées

| Sujet | Décision |
|---|---|
| Entreprise | Une seule entreprise par base, aucun `entreprise_id` dans les tables métier (D-13). |
| Identifiants | UUID v7 généré côté client pour les créations de documents (D-28). |
| Authentification | Jeton opaque Bearer, stocké haché dans `session_utilisateur` (D-08, RG-SEC-004). Pas de JWT. |
| Stock | `mouvement_stock` est la source de vérité, `stock_depot` une projection (M-02). |
| Stock | Trois deltas (physique, contrôle, bloqué) ; `valeur_stock` porte la valeur, le CUMP en est dérivé (M-03, M-13). |
| Vente | Réservation à la validation ; sortie de stock uniquement à la livraison (D-02). |
| Facture | Émise à la validation de la vente, contenu figé, mention « Document de gestion, non fiscal » (D-32). |
| Créance | Toute réduction est tracée par `ajustement_creance` immuable (D-34). |
| Autorisation sur place | Trace immuable portée par la requête, sans statut ni expiration (D-23, M-20). |
| Montants | `NUMERIC(18,2)` ; coûts unitaires `NUMERIC(18,4)` ; quantités `NUMERIC(14,3)` ; arrondi `HALF_UP` (D-05). |
| Pièces jointes | `cle_stockage` opaque, sans chemin de fichier exposé (D-35). |
| Paramètres | Valeurs DEV conservatrices, marquées `a_fixer = TRUE` et libellées « A fixer avec le pilote ». |
| Lieu du droits | Chargés depuis la base à chaque requête ; aucun rôle ni permission dans le jeton (RG-SEC-001). |
| Mot de passe | BCrypt force 12 ; jamais journalisé. Administrateur initial fourni par environnement ou généré dans un fichier 0600. |
| Erreurs | Format unique `{code, message, correlationId, details}` ; aucun SQL ni stack trace dans la réponse. |
| Idempotence | Réservation en `REQUIRES_NEW`, réponse mémorisée 24 h ; `V15` permet l'écriture de la réponse sans toucher à `V12`. |
| Sérialisation | Boot 4 modulaire : Jackson 3 (`tools.jackson`), starter `json` ajouté explicitement. |

## Démarrage

```bash
cp .env.example .env      # puis remplacer le mot de passe
# mettre DB_PASSWORD dans .env
docker compose up -d --wait
mvn flyway:migrate
```

PostgreSQL écoute sur `127.0.0.1:5435` (port 5433 est `bibliotheque-api`, 5434 est `sgrh`).

## Vérification automatisée

```bash
./scripts/verifier_migrations.sh
mvn verify                 # Docker requis : Testcontainers PostgreSQL pour les *IT
```

`mvn verify` exécute les tests unitaires `*Test` (Surefire) puis les tests d'intégration `*IT`
(Failsafe) : authentification, erreurs, idempotence, audit, outbox, numérotation, santé, contrat
OpenAPI et les scénarios de J2 à J7, dont `S-01`, `S-14`, `S-10`, `S-11` et `S-17`. Les tests `MockMvc` déclarent
explicitement le filtre de corrélation : `webAppContextSetup` ne charge pas les filtres `@Component`
automatiquement.

Le script :

1. repart d'une base vierge (`flyway:clean`, `flyway:migrate`) ;
2. vérifie les 74 tables et les 16 migrations réussies ;
3. vérifie que 10 opérations interdites sont refusées par la base (stock négatif, doublon de stock,
   écriture sur un mouvement, somme des tranches, sur-affectation, réduction de créance excessive,
   retour supérieur à la livraison, référence mobile money dupliquée, auto-vérification d'un paiement,
   vente validée sans ligne) ;
4. vérifie qu'un jeu cohérent est accepté puis l'annule.

## État des jalons

- J0 : cadrage terminé (spec V1.3 + modèle V1.3.2 lus et arbitrés).
- J1 tranche 1 : **terminé et vérifié** — schéma physique complet et migrations.
- J1 tranche 2 : **terminé et vérifié** — socle Spring Boot : sécurité Bearer opaque, gestionnaire
  d'erreurs, `Idempotency-Key`, audit, outbox, numérotation verrouillée, OpenAPI code-first et santé.
  17 tests verts (`mvn verify`) ; docs Swagger fermées par défaut, ouvertes avec `--spring.profiles.active=dev`.

- J1 tranche 3 : **terminé** — coquille Angular 21 standalone + Tailwind 4 sous `web/` :
  connexion au jeton opaque, navigation française, pages d'erreur et emplacements réservés J2 à J7.
  `npm run build` et `npm test -- --watch=false` verts (7 tests frontend).
- J2 : **terminé et vérifié** — catalogue minimal et stock.
  - `POST /api/v1/products` : identifiant UUID v7 client, code unique, type `SERVICE` non stockable.
  - `POST /api/v1/stock-movements` et `GET /api/v1/stock` : projection alimentée uniquement par des
    mouvements source, disponible = physique − réservé − en contrôle − bloqué.
  - `POST /api/v1/stock-transfers` puis `/validate` : transfert atomique A → B au CUMP source,
    valeur totale conservée, rejeu idempotent, refus sans effet si le disponible est insuffisant (`S-14`).
  - `POST /api/v1/sales/{id}/validate` : deux ventes concurrentes sur la dernière pièce, une seule
    validée et l'autre `STOCK_INSUFFISANT` (`S-01`) ; réservation active, aucune sortie de stock,
    facture émise à la validation.
- J3 : **terminé et vérifié** — achats, réceptions, frais d'approche, retours et paiements fournisseurs
  (27 tests verts au total : 26 IT + 1 test unitaire).
  - `POST /api/v1/purchases` : achat en brouillon, lignes figées, aucun stock créé.
  - `POST /api/v1/purchases/{id}/receptions` puis `/api/v1/receptions/{id}/validate` : réception
    partielle, validation idempotente, frais répartis à la valeur, CUMP recalculé ; le paiement ne
    modifie jamais le stock.
  - `POST /api/v1/purchases/{id}/payments` : solde par achat, sans effet sur les mouvements de stock.
  - `POST /api/v1/supplier-returns` : sortie au CUMP courant, avoir au prix d'achat, refus sans effet
    si la quantité dépasse le reçu ; rejeu idempotent.
  - Un numéro déjà attribué n'est jamais réattribué, même si le compteur de la base de test repart à zéro.
- J4 : **terminé et vérifié** — scénarios `S-02`, `S-06`, `S-12`, `S-20` et `S-22` (31 tests verts au total).
  - `POST /api/v1/sales/{id}/validate` : rejeu avec la même `Idempotency-Key` sans double réservation
    ni double facture (`S-02`) ; numéros `VTE` et `FAC` jamais réattribués (`S-20`).
  - `GET /api/v1/invoices/{numero}/print` : original puis duplicata journalisé, mention
    « Document de gestion, non fiscal » (`S-22`).
  - `POST /api/v1/stock/regularisations` : cause déclarée, approbateur distinct, correction puis
    sortie atomiques et alerte au Responsable (`S-06`).
  - `POST /api/v1/stock/reservations/{id}/deallocate` : la ligne passe `A_APPROVISIONNER` et la
    réservation est tracée avant tout ajustement négatif (`S-12`).
- J5 : **terminé et vérifié** — scénarios `S-03`, `S-04`, `S-05`, `S-08`, `S-18`, `S-19` et `S-23`
  (38 tests verts au total).
  - `POST /api/v1/payments` : excédent en avance client et opération de caisse en espèces (`S-05`) ;
   solde d'ouverture soldé sans créer de vente ni de facture (`S-19`) ; référence mobile money
   normalisée et unique (`S-08`).
  - `POST /api/v1/payments/{id}/verify` : vérification par un second utilisateur, le saisisseur étant
    refusé (`S-18`).
  - `POST /api/v1/deliveries` : livraison à crédit après acompte minimum et échéancier, exposition
    calculée (`S-03`) ; acompte insuffisant bloqué puis dérogation tracée avec approbateur distinct
    (`S-04`).
  - `GET /api/v1/clients/{id}/exposition` et `GET /api/v1/sales/{id}/installments` : soldes et
    échéanciers calculés, réductions de créance imputées aux dernières tranches (`S-23`).
- J6 : **terminé et vérifié** — scénarios `S-07`, `S-09`, `S-13`, `S-15`, `S-16` et `S-21`
  (44 tests verts au total).
  - `POST /api/v1/returns` : valeur au net réellement facturé, retour successif déduction faite des
    précédents (`S-09`) ; réduction de créance limitée à l'impayé, crédit du solde et remboursement
    maximal (`S-15`) ; avoir `AVR` lié à la facture inchangée (`S-21`).
  - `POST /api/v1/refunds` : décaissement adossé à un crédit client ; refus `CREDIT_CLIENT_INSUFFISANT`
    sans crédit disponible (`S-16`), opération de caisse dans la session ouverte désignée.
  - `POST /api/v1/sales/{id}/cancel` : annulation motivée et tracée ; livré net positif refusé
    (`S-13`) ; après clôture de caisse, la clôture n'est pas réécrite et le remboursement est imputé
    à la session ouverte suivante (`S-07`).
  - `POST /api/v1/sales/{id}/close-remainder` : libère la réservation résiduelle, réduit la créance
    et émet l'avoir (`S-13`).
- J7 : **terminé et vérifié** — scénarios `S-10`, `S-11` et `S-17`, exports périmétrés, imports
  simulés et impressions des documents de gestion (51 tests verts au total, `mvn verify` EXIT=0).
  - `POST /api/v1/sales` : création en brouillon avec lignes et remise ; au-delà du plafond du rôle,
    un bloc `(identifiant, motDePasse, motif)` vérifie BCrypt et la permission de l'approbateur
    (`RG-VTE-006`). L'approbateur doit être distinct du demandeur (`AUTORISATION_INVALIDE`, `S-10`).
  - `autorisation_sur_place` : trace immuable, sans statut ni expiration ; un bloc rejoué sur une
    autre opération est refusé `AUTORISATION_REQUISE` (`S-17`). Aucun mot de passe n'est conservé.
  - `GET /api/v1/notifications` : alerte `VENTE_SANS_PAIEMENT` au Responsable après
    `ALERTE_VENTE_SANS_PAIEMENT_JOURS` (7 jours en DEV) ; lecture et traitement distincts, sans
    annulation ni libération de la réservation (`S-11`).
  - `GET /api/v1/reports/ventes/export?format=csv` : lignes limitées aux dépôts du périmètre et
    export journalisé `EXPORT_RAPPORT` (`RG-REP-003`, `RG-SEC-011`).
  - `POST /api/v1/imports` puis `/simulate` et `/confirm` : empreinte interdisant un second tirage,
    rapport par ligne ; produits avec rejets tolérés, stocks initiaux en tout ou rien, mouvement
    `ENTREE_STOCK_INITIAL` à coût obligatoire (`RG-IMP-001` à `005`).
  - `GET /api/v1/deliveries/{numero}/print` et `/returns/{numero}/print` : mentions
    « Document de gestion, non fiscal », original puis duplicata, tirages journalisés.
  - V16 conserve le contenu de l'import avec son empreinte pour rejouer la simulation à l'identique.
- J8 : retiré en V1.3 (certification fiscale hors périmètre) ; le numéro de jalon n'est pas réutilisé.
- J9 : **terminé et vérifié** — exploitation (56 tests verts au total, `mvn verify` EXIT=0).
  - `scripts/sauvegarde.sh` : `pg_dump` chiffré par empreinte SHA-256, copie sur support distinct,
    permissions 600, métadonnées, rétention de 14 versions et journalisation `SAUVEGARDE_CREEE`
    (`RG-EXP-001`, `RG-EXP-002`).
  - `scripts/restaurer.sh` : contrôle d'intégrité du fichier réellement restauré, remplacement
    complet du schéma `public`, vérification de l'historique Flyway et journalisation
    `SAUVEGARDE_RESTAUREE` ; une sauvegarde corrompue est refusée (`RG-EXP-003`).
  - `scripts/mise_a_jour.sh` et `scripts/retour_arriere.sh` : paquet hors ligne, empreinte,
    version minimale, refus de rétrogradation, sauvegarde préalable, migrations journalisées et
    récupération testée (`RG-EXP-004`).
  - `POST /api/v1/cash-sessions/close` : clôture de caisse, calcul de l'écart et demande de
    sauvegarde automatique (`RG-EXP-001`, `RG-EXP-006`).
  - `scripts/verifier_coupure.sh` : démarrage en service sans session, `SIGKILL`, redémarrage,
    contrôle des données et absence de secret dans les journaux (`RG-EXP-006`).
  - `logback-spring.xml` : journaux techniques distincts du journal d'audit en base, rotation à
    90 jours, 100 Mo par fichier, aucun corps de requête ni jeton journalisé (`RG-EXP-007`).
  - `/actuator/health`, `/readiness`, `/liveness` : l'indicateur `base` interroge PostgreSQL et
    renvoie `DOWN` si la base est injoignable (`RG-EXP-008`).
  - `.env` exclu de Git ; base, secrets et ports par variables d'environnement (`RG-EXP-009`).
- J10 : **recette technique prête** — les 23 scénarios `S-01` à `S-23` sont couverts par des tests
  automatisés (60 tests verts) et le canevas ci-dessous décrit les cas A à G. Le déroulement sur
  deux postes du LAN et la signature du pilote restent à faire : aucun résultat terrain n'est simulé.
- Interface, tranche 1 : **terminée** — `GET /api/v1/products`, `/clients`, `/depots` et `/sales`
  (`LectureController`) alimentent les écrans catalogue, stock, ventes et alertes. La liste des
  ventes est filtrée par le périmètre de dépôts du serveur (`RG-SEC-003`). `LectureReferenceIT`
  vérifie ces lectures.
- Interface, tranche 2 : **terminée** — lectures supplémentaires dans `LectureController` :
  `/suppliers`, `/payment-methods`, `/purchases`, `/purchases/{id}/lines`, `/sales/{id}/lines` et
  `/cash-sessions/active`, ainsi que `clientId` sur `/sales`. Les lignes de vente sont filtrées
  par dépôts et les sessions de caisse par caisses (`RG-SEC-003`) ; chaque endpoint porte une
  `@PreAuthorize`. `LectureMetierIT` (5 tests) et `LectureReferenceIT` (4 tests) sont verts.
  Les écrans correspondants (achats, encaissements, retours, caisse, rapports/imports) utilisent
  uniquement `ApiService` ; les clés d'idempotence sont stables en cas de rejeu réseau.
  Vérifications : `mvn verify` (65 tests), `npm test -- --watch=false` (20 tests) et
  `npm run build` verts (voir `web/README.md`).
- Interface, tranche 3 : **terminée** — écrans crédit/échéanciers (exposition et tranches lues au
  serveur), livraisons (sortie de stock motivée, clé de rejeu stable, bon imprimé), annulations et
  clôture du reste à livrer (motif et autorisation distincte), remboursements (crédit client
  identifié, session de caisse explicite) et documents (original puis duplicata). Aucune lecture
  supplémentaire n'a été ajoutée au backend : les endpoints J5/J6/J7 existants suffisent.
- Ergonomie : palette marine/teal à contraste élevé, composants partagés (`PageHeader`, `Badge`,
  `EtatVide`), libellés de statut traduits, cibles tactiles larges, focus visible, lien d'évitement,
  navigation regroupée par tâche et réglages de confort (contraste renforcé, texte agrandi) propres
  à la session. Ces réglages ne modifient ni les données ni les droits.
  Vérifications finales : `mvn verify` (65 tests), `npm test -- --watch=false` (30 tests) et
  `npm run build` verts sans avertissement (voir `web/README.md`).
- Correction de l'anomalie de création : **terminée et vérifiée** — un produit, un fournisseur ou
  un client peuvent être créés depuis l'écran concerné puis sélectionnés immédiatement dans une
  vente ou un approvisionnement.
  - `POST /api/v1/suppliers` (`ACHAT_GERER`) et `POST /api/v1/clients` (`CLIENT_GERER`) : UUID v7
    fourni par le client, code unique, plafond facultatif, délai dans les paliers 7/15/30 jours
    et catégorie commerciale lue au serveur ; aucune valeur métier n'est inventée côté navigateur.
  - Lectures de formulaire : `/product-categories`, `/measurement-units` et
    `/commercial-categories`, chacune protégée par `@PreAuthorize`.
  - `ReferentielIT` (4 tests) et `creation-referentiels.spec.ts` (3 tests) couvrent la création,
    le code en doublon, le refus d'un UUID non v7, le délai invalide, le rafraîchissement des listes
    et la sélection automatique du nouvel élément.
  - Vérifications intermédiaires : `mvn verify` (69 tests), `npm test -- --watch=false` (33 tests)
    et `npm run build` verts sans avertissement.
- Tableau de bord et administration : **terminés et vérifiés** — l'accueil n'est plus une page
  d'étapes mais une synthèse calculée par le serveur, et l'administration est un module complet.
  - `GET /api/v1/dashboard/summary` : ventes du jour et du mois, chiffre d'affaires, valeur du
    stock, crédits restants, paiements à vérifier, livraisons en attente et ruptures de disponible.
    Chaque indicateur est filtré par les permissions (`RG-SEC-002`) et les dépôts/caisses
    (`RG-SEC-003`) du compte ; un champ non autorisé est absent de la réponse.
  - `GET /api/v1/dashboard/charts` : séries réelles des deux diagrammes du tableau de bord
    (ventes validées des sept derniers jours, stock valorisé par dépôt). Les séries non autorisées
    sont absentes ; aucun chiffre n'est fabriqué dans le navigateur.
  - Interface volontairement courte : trois actions évidentes (« Vendre », « Encaisser »,
    « Contrôler le stock »), deux diagrammes et deux chiffres du mois ; l'administration n'ouvre
    qu'une tâche à la fois et n'charge que les données de cette tâche.
  - `GET /api/v1/admin/users`, `POST /api/v1/admin/users` : comptes sans secret exposé, UUID v7
    client, rôles et périmètres vérifiés côté serveur, doublon refusé en `VALIDATION_ECHEC`.
  - `GET /api/v1/admin/depots`, `GET /api/v1/admin/caisses` : périmètres attribuables lus au
    serveur et proposés dans le formulaire de création de compte.
  - `GET /api/v1/admin/roles`, `GET /api/v1/admin/permissions` : catalogue lu au serveur.
  - `GET /api/v1/admin/parameters`, `PUT /api/v1/admin/parameters/{id}` : modification motivée,
    `version + 1`, insertion dans `historique_configuration` et ligne de journal d'audit.
  - `GET /api/v1/admin/audit-log`, `GET /api/v1/admin/backups` : activité horodatée et fichiers
    détectés, chacun derrière sa permission minimale.
  - `TableauDeBordIT` (5 tests) et `AdministrationIT` (6 tests) couvrent les chiffres réels, les
    diagrammes, les périmètres, la session obligatoire, la création de compte avec dépôt et caisse,
    les refus, l'historisation et les interdictions ; `tableau-de-bord-admin.spec.ts` (2 tests)
    couvre les parcours simplifiés et les écrits.
  - Vérifications finales : `mvn verify` (80 tests), `npm test -- --watch=false` (35 tests) et
    `npm run build` verts sans avertissement.

## Canevas de recette pilote (J10)

Chaque cas est rejouable par un opérateur sur le poste 1 puis sur le poste 2 du LAN ; la même
base est partagée. La colonne « Preuve » indique le test automatisé qui valide la règle avant
le passage manuel.

| Cas | Parcours métier | Scénarios | Preuve automatisée |
|---|---|---|---|
| Cas A | Vente concurrente : deux postes valident le dernier article en stock | `S-01` | `ScenarioS01IT` |
| Cas B | Réponse de validation perdue puis renvoi avec la même `Idempotency-Key` | `S-02`, `S-20` | `ScenarioS02IT`, `ScenarioS20IT` |
| Cas C | Vente à crédit, acompte, échéancier, paiement et exposition | `S-03`, `S-04`, `S-05` | `ScenarioS03IT`, `ScenarioS04IT`, `ScenarioS05IT` |
| Cas D | Paiement mobile, vérification par un autre caissier, référence unique | `S-08`, `S-18`, `S-19` | `ScenarioS08IT`, `ScenarioS18IT`, `ScenarioS19IT` |
| Cas E | Retours, avoirs, remboursements et clôture du reste à livrer | `S-09`, `S-13`, `S-15`, `S-16`, `S-21`, `S-23` | `ScenarioS09IT`, `ScenarioS13IT`, `ScenarioS15IT`, `ScenarioS16IT`, `ScenarioS21IT`, `ScenarioS23IT` |
| Cas F | Stock : transfert, régularisation, désaffectation et alerte vente sans paiement | `S-06`, `S-11`, `S-12`, `S-14`, `S-17` | `ScenarioS06IT`, `ScenarioS11IT`, `ScenarioS12IT`, `ScenarioS14IT`, `ScenarioS17IT` |
| Cas G | Sécurité et documents : auto-approbation refusée, annulation en caisse clôturée, duplicata, clôture et exports | `S-07`, `S-10`, `S-22` | `ScenarioS07IT`, `ScenarioS10IT`, `FactureDuplicataIT` |

Critère de sortie : `S-01` à `S-23` réussis sur les deux postes, puis signature du procès-verbal
par le pilote. `./scripts/verifier_recette.sh` vérifie la couverture technique ; il ne remplace
pas la signature terrain.

### Vérification J9

```bash
./scripts/verifier_exploitation.sh   # sauvegarde, rétention, restauration, mise à jour, retour arrière
mvn package -DskipTests
./scripts/verifier_coupure.sh        # coupure brutal puis redémarrage, base jetable
```

La production reste à installer selon `RG-EXP-005` (installateur natif Windows, services
PostgreSQL et application, interface Angular servie par Spring Boot sur un seul port). Ce point
dépend du PC du pilote et n'est pas simulé par ces scripts.
