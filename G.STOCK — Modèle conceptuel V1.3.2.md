# G.STOCK — Modèle conceptuel V1.3.2

Huit schémas de classes, un par domaine, alignés sur la spécification V1.3.2 : fiscalité retirée, facturation simple conservée, réduction de créance matérialisée. Ils traduisent la spécification métier avant le modèle physique.

- [Accès et configuration](#01-acces-configuration)
- [Traçabilité et support](#02-tracabilite-support)
- [Catalogue](#03-catalogue)
- [Stock](#04-stock)
- [Ventes, livraison et facturation](#05-ventes-livraison-facturation)
- [Retours, échanges et annulations](#06-retours-echanges-annulations)
- [Clients, paiements, crédit et caisse](#07-clients-paiements-credit-caisse)
- [Achats et fournisseurs](#08-achats-fournisseurs)
- [Amendements](#amendements)
- [Énumérations](#enums)
- [Invariants](#invariants)
- [Décisions](#decisions)

## Lire les diagrammes

- Un rectangle avec attributs est défini dans ce schéma ; un rectangle sans attribut est défini dans un autre schéma.
- Le losange plein marque une composition : la partie disparaît avec le tout. La flèche marque une association orientée.
- Cardinalités : 1, 0..1 (facultatif), 0..\* (aucun ou plusieurs), 1..\* (au moins un).
- Les noms de classes et d’attributs n’ont pas d’accents : ce sont les futurs identifiants du code. Les attributs listés sont les attributs clés, pas toutes les colonnes.

## Accès et configuration

Qui peut agir, où, et avec quels paramètres. Une installation correspond à une entreprise ; les rôles se cumulent ; les périmètres de dépôts et de caisses limitent chaque utilisateur.

```mermaid
classDiagram
    class Entreprise {
        +UUID id
        +String nom
        +String adresse
        +String telephone
        +String devise
        +int decimalesDevise
    }
    class Utilisateur {
        +UUID id
        +String identifiant
        +String nomComplet
        +String motDePasseHache
        +bool actif
        +int tentativesEchouees
        +Instant verrouJusqua
        +int version
    }
    class Role {
        +UUID id
        +String nom
        +bool predefini
    }
    class Permission {
        +String code
        +String description
    }
    class SessionUtilisateur {
        +UUID id
        +String jetonHache
        +Instant creeLe
        +Instant derniereActivite
        +Instant revoqueeLe
    }
    class Depot {
        +UUID id
        +String code
        +String nom
        +bool actif
    }
    class Caisse {
        +UUID id
        +String nom
        +bool active
    }
    class Parametre {
        +String cle
        +String valeur
        +String portee
        +String typeCible
        +String idCible
        +int version
    }
    class HistoriqueConfiguration {
        +UUID id
        +String ancienneValeur
        +String nouvelleValeur
        +String motif
        +Instant date
    }
    Entreprise "1" --> "1..*" Depot : possède
    Depot "1" --> "0..*" Caisse : héberge
    Utilisateur "*" -- "1..*" Role : a pour rôles
    Role "*" -- "*" Permission : accorde
    Utilisateur "1" --> "0..*" SessionUtilisateur : ouvre
    Utilisateur "*" -- "*" Depot : accède à
    Utilisateur "*" -- "*" Caisse : accède à
    Parametre "1" --> "0..*" HistoriqueConfiguration : est historisé par
    HistoriqueConfiguration "*" --> "1" Utilisateur : auteur
```

## Traçabilité et support

Audit, autorisations sur place, notifications, événements pour le patron absent, idempotence, numérotation, pièces jointes et imports.

```mermaid
classDiagram
    class JournalAudit {
        +UUID id
        +String action
        +String typeObjet
        +UUID idObjet
        +String valeurAvant
        +String valeurApres
        +String motif
        +Instant date
    }
    class AutorisationSurPlace {
        +UUID id
        +String typeAction
        +String typeObjet
        +UUID idObjet
        +String valeursOperation
        +String motif
        +Instant date
    }
    class Notification {
        +UUID id
        +String type
        +String priorite
        +String typeObjetLie
        +UUID idObjetLie
        +Instant echeance
        +Instant luLe
        +Instant traiteeLe
    }
    class EvenementOutbox {
        +UUID id
        +String type
        +String charge
        +Instant creeLe
        +Instant publieLe
    }
    class CleIdempotence {
        +String cle
        +String empreinteRequete
        +String reponse
        +Instant creeLe
    }
    class CompteurNumerotation {
        +String typeDocument
        +String periode
        +long dernierNumero
    }
    class PieceJointe {
        +UUID id
        +String nomOriginal
        +String cleStockage
        +String typeMime
        +long taille
        +String typeObjet
        +UUID idObjet
        +Instant ajouteeLe
    }
    class ImportFichier {
        +UUID id
        +String typeDonnees
        +String fichierSource
        +StatutImport statut
        +Instant creeLe
        +Instant executeLe
    }
    class LigneImportFichier {
        +int numeroLigne
        +String statut
        +String message
    }
    JournalAudit "*" --> "1" Utilisateur : acteur
    AutorisationSurPlace "*" --> "1" Utilisateur : demandeur
    AutorisationSurPlace "*" --> "1" Utilisateur : approbateur
    Notification "*" --> "0..1" Utilisateur : destinataire
    Notification "*" --> "0..1" Role : destinataire
    PieceJointe "*" --> "1" Utilisateur : ajoutée par
    ImportFichier "1" *-- "0..*" LigneImportFichier : détaille
    ImportFichier "*" --> "1" Utilisateur : lancé par
```

## Catalogue

Produits stockés dans leur unité de base, conditionnements à conversion fixe, codes-barres uniques, tarifs par catégorie avec date d’effet, photos.

```mermaid
classDiagram
    class ModeleProduit {
        +UUID id
        +String libelle
    }
    class CategorieProduit {
        +UUID id
        +String nom
    }
    class UniteMesure {
        +UUID id
        +String code
        +int precisionDecimales
    }
    class Produit {
        +UUID id
        +String code
        +String nom
        +TypeProduit type
        +Decimal prixStandard
        +bool actif
        +int version
    }
    class Conditionnement {
        +UUID id
        +String libelle
        +Decimal facteurConversion
        +Decimal prixVente
        +bool actif
    }
    class CodeBarres {
        +String code
        +bool interne
    }
    class CategorieCommerciale {
        +UUID id
        +String nom
    }
    class TarifProduit {
        +UUID id
        +Decimal prix
        +Instant dateEffet
    }
    class PhotoProduit {
        +UUID id
        +bool principale
        +int ordre
    }
    ModeleProduit "0..1" --> "0..*" Produit : regroupe les variantes
    CategorieProduit "1" --> "0..*" Produit : classe
    UniteMesure "1" --> "0..*" Produit : unité de base
    Produit "1" *-- "0..*" Conditionnement : se vend en
    Produit "1" *-- "0..*" CodeBarres : identifié par
    CodeBarres "*" --> "0..1" Conditionnement : désigne
    Produit "1" --> "0..*" TarifProduit : tarifé par
    CategorieCommerciale "1" --> "0..*" TarifProduit : catégorie visée
    TarifProduit "*" --> "0..1" Conditionnement : prix du conditionnement
    Produit "1" *-- "0..*" PhotoProduit : illustré par
    PhotoProduit "*" --> "1" PieceJointe : fichier
```

## Stock

Stock par dépôt, mouvements justifiés, réservations, transferts et inventaires. Le stock physique ne devient jamais négatif.

```mermaid
classDiagram
    class StockDepot {
        +UUID id
        +Decimal quantitePhysique
        +Decimal quantiteReservee
        +Decimal quantiteEnControle
        +Decimal quantiteBloquee
        +Decimal valeurStock
        +Decimal cump
        +int version
    }
    class MouvementStock {
        +UUID id
        +TypeMouvement type
        +Decimal deltaPhysique
        +Decimal deltaEnControle
        +Decimal deltaBloque
        +Decimal coutUnitaire
        +Decimal deltaValeur
        +String motif
        +String typeSource
        +UUID idSource
        +Instant dateOperation
        +Instant dateValidation
    }
    class Reservation {
        +UUID id
        +Decimal quantite
        +Decimal quantiteConsommee
        +StatutReservation statut
    }
    class TransfertStock {
        +UUID id
        +String numero
        +StatutTransfert statut
        +Instant date
    }
    class LigneTransfert {
        +Decimal quantite
        +Decimal cumpSource
    }
    class Inventaire {
        +UUID id
        +String numero
        +StatutInventaire statut
        +Instant demarreLe
        +Instant valideLe
    }
    class LigneInventaire {
        +Decimal stockTheorique
        +Decimal quantiteComptee
        +Decimal mouvementsPendantComptage
        +Decimal ecart
        +Decimal correctionValidee
        +String motif
    }
    Produit "1" --> "0..*" StockDepot : stocké dans
    Depot "1" --> "0..*" StockDepot : contient
    MouvementStock "*" --> "1" StockDepot : modifie
    MouvementStock "*" --> "1" Utilisateur : auteur
    Reservation "*" --> "1" StockDepot : immobilise
    Reservation "*" --> "1" LigneVente : pour la ligne
    TransfertStock "*" --> "1" Depot : dépôt source
    TransfertStock "*" --> "1" Depot : dépôt cible
    TransfertStock "1" *-- "1..*" LigneTransfert : contient
    LigneTransfert "*" --> "1" Produit
    Inventaire "*" --> "1" Depot : porte sur
    Inventaire "1" *-- "0..*" LigneInventaire : contient
    LigneInventaire "*" --> "1" Produit
    LigneInventaire "1" --> "0..1" MouvementStock : génère l ajustement
    class DesaffectationReservation {
        +UUID id
        +Decimal quantite
        +String motif
        +Instant date
    }
    Reservation "1" --> "0..*" DesaffectationReservation : réduite par
    DesaffectationReservation "*" --> "0..1" MouvementStock : mouvement déclencheur
    DesaffectationReservation "*" --> "1" Utilisateur : auteur
```

## Ventes, livraison et facturation

Un devis se convertit en vente ; la vente réserve et émet une facture, la livraison sort le stock ; un avoir corrige une facture.

```mermaid
classDiagram
    class Devis {
        +UUID id
        +String numero
        +StatutDevis statut
        +Date dateEmission
        +Date dateValidite
        +String nomClientCopie
        +Decimal total
        +int version
    }
    class LigneDevis {
        +Decimal quantite
        +Decimal prixUnitaire
        +Decimal remise
        +Decimal net
    }
    class Vente {
        +UUID id
        +String numero
        +StatutVente statut
        +ModeReglement modeReglement
        +Instant dateValidation
        +String nomClientCopie
        +Decimal remiseGlobale
        +Decimal total
        +int version
    }
    class LigneVente {
        +UUID id
        +Decimal quantiteSaisie
        +Decimal facteurConversion
        +Decimal quantiteBase
        +Decimal prixInitial
        +Decimal remiseAppliquee
        +Decimal net
        +Decimal quantiteLivree
        +Decimal quantiteCloturee
        +StatutLivraisonLigne statutLivraison
    }
    class Livraison {
        +UUID id
        +String numero
        +Instant dateLivraison
        +String adresse
        +String contact
        +String livreur
    }
    class LigneLivraison {
        +Decimal quantite
        +Decimal coutReference
    }
    class Facture {
        +UUID id
        +String numero
        +TypeFacture type
        +String nomClientCopie
        +Decimal total
        +Instant emiseLe
    }
    Client "0..1" --> "0..*" Devis : demande
    Client "0..1" --> "0..*" Vente : achète
    CategorieCommerciale "1" --> "0..*" Vente : tarif appliqué
    Devis "1" *-- "1..*" LigneDevis : contient
    LigneDevis "*" --> "1" Produit
    Devis "0..1" --> "0..1" Vente : converti en
    Vente "1" *-- "1..*" LigneVente : contient
    LigneVente "*" --> "1" Produit
    LigneVente "*" --> "0..1" Conditionnement
    LigneVente "*" --> "1" Depot : dépôt de sortie
    Vente "1" --> "0..*" Livraison : livrée par
    Livraison "1" *-- "1..*" LigneLivraison : contient
    LigneLivraison "*" --> "1" LigneVente : livre
    LigneLivraison "1" --> "0..1" MouvementStock : sortie de stock
    Vente "1" --> "0..*" Facture : facturée par
    Facture "*" --> "0..1" Facture : corrige
```

## Retours, échanges et annulations

Un retour est contrôlé avant toute remise en stock ; un échange est un retour plus une nouvelle vente ; une annulation passe par des opérations compensatrices ; toute réduction de créance est tracée.

```mermaid
classDiagram
    class RetourClient {
        +UUID id
        +String numero
        +StatutRetour statut
        +String motif
        +Instant date
    }
    class LigneRetourClient {
        +Decimal quantite
        +DecisionRetour decision
        +Decimal montantRemboursable
        +Decimal coutFige
    }
    class Echange {
        +UUID id
        +Decimal differencePrix
    }
    class AnnulationVente {
        +UUID id
        +String motif
        +Instant date
    }
    Vente "1" --> "0..*" RetourClient : fait l objet de
    RetourClient "1" *-- "1..*" LigneRetourClient : contient
    LigneRetourClient "*" --> "1" LigneVente : ligne d origine
    LigneRetourClient "1" --> "0..*" MouvementStock : génère
    RetourClient "1" --> "0..1" Echange : peut devenir
    Echange "*" --> "1" Vente : nouvelle vente
    RetourClient "1" --> "0..1" Facture : avoir émis
    Vente "1" --> "0..1" AnnulationVente : peut être annulée par
    AnnulationVente "*" --> "1" Utilisateur : auteur
    AnnulationVente "*" --> "0..1" AutorisationSurPlace : autorisée par
    class ClotureResteALivrer {
        +UUID id
        +String motif
        +Instant date
    }
    Vente "1" --> "0..*" ClotureResteALivrer : peut être soldée par
    ClotureResteALivrer "*" --> "1" Utilisateur : auteur
    ClotureResteALivrer "*" --> "0..1" AutorisationSurPlace : autorisée par
    ClotureResteALivrer "1" --> "0..1" Facture : avoir émis
    AnnulationVente "1" --> "0..1" Facture : avoir émis
    class AjustementCreance {
        +UUID id
        +Decimal montant
        +Instant date
    }
    AjustementCreance "*" --> "1" Vente : réduit le dû de
    RetourClient "1" --> "0..1" AjustementCreance : réduit la créance
    ClotureResteALivrer "1" --> "0..1" AjustementCreance : réduit la créance
```

## Clients, paiements, crédit et caisse

Les paiements sont affectés aux ventes et le statut des tranches se calcule par cumul ; avances et avoirs de retour forment un seul crédit client ; la caisse ne voit que les espèces.

```mermaid
classDiagram
    class Client {
        +UUID id
        +String code
        +String nom
        +String telephone
        +Decimal plafondCredit
        +int delaiPaiementJours
        +bool actif
        +int version
    }
    class ModePaiement {
        +String code
        +bool especes
        +bool referenceObligatoire
    }
    class PaiementClient {
        +UUID id
        +Decimal montantRecu
        +Decimal montantRendu
        +Decimal montantImpute
        +Instant date
        +String operateur
        +String referenceNormalisee
        +String numeroPayeur
        +StatutPaiement statut
        +StatutVerification statutVerification
    }
    class AffectationPaiement {
        +UUID id
        +Decimal montant
    }
    class Echeancier {
        +UUID id
        +Decimal montantTotal
    }
    class Tranche {
        +int rang
        +Date dateEcheance
        +Decimal montant
    }
    class CreditClient {
        +UUID id
        +TypeCredit type
        +Decimal montantInitial
        +Decimal montantRestant
    }
    class UtilisationCredit {
        +UUID id
        +Decimal montant
        +Instant date
    }
    class RemboursementClient {
        +UUID id
        +Decimal montant
        +StatutRemboursement statut
        +Instant realiseLe
    }
    class SessionCaisse {
        +UUID id
        +Decimal fondInitial
        +StatutSession statut
        +Instant ouverteLe
        +Instant clotureeLe
        +Decimal montantTheorique
        +Decimal montantCompte
        +Decimal ecart
        +String motifEcart
    }
    class OperationCaisse {
        +UUID id
        +TypeOperationCaisse type
        +Decimal montant
        +String motif
        +Instant date
    }
    Client "0..1" --> "0..*" PaiementClient : verse
    Client "*" --> "1" CategorieCommerciale : catégorie commerciale
    PaiementClient "*" --> "1" ModePaiement : mode
    PaiementClient "*" --> "1" Utilisateur : saisi par
    PaiementClient "*" --> "0..1" Utilisateur : vérifié par
    PaiementClient "*" --> "0..1" Vente : paiement de vente
    PaiementClient "1" --> "0..*" AffectationPaiement : réparti en
    AffectationPaiement "*" --> "0..1" Vente : solde
    AffectationPaiement "*" --> "0..1" SoldeInitial : solde
    Vente "1" --> "0..1" Echeancier : payée selon
    Echeancier "1" *-- "1..*" Tranche : découpé en
    Client "1" --> "0..*" CreditClient : dispose de
    CreditClient "*" --> "0..1" PaiementClient : issu d un excédent
    CreditClient "*" --> "0..1" RetourClient : issu d un retour
    CreditClient "1" --> "0..*" UtilisationCredit : consommé par
    UtilisationCredit "*" --> "1" Vente : appliqué à
    RemboursementClient "*" --> "1" Client : bénéficiaire
    RemboursementClient "*" --> "1" CreditClient : consomme le crédit
    SessionCaisse "*" --> "1" Caisse : ouverte sur
    SessionCaisse "*" --> "1" Utilisateur : responsable
    SessionCaisse "1" *-- "0..*" OperationCaisse : enregistre
    OperationCaisse "0..1" --> "0..1" PaiementClient : espèces reçues
    OperationCaisse "0..1" --> "0..1" RemboursementClient : espèces rendues
    OperationCaisse "0..1" --> "0..1" PaiementFournisseur : espèces versées
    class SoldeInitial {
        +UUID id
        +NatureSoldeInitial nature
        +Decimal montant
        +Date dateOuverture
        +Date dateEcheance
    }
    Client "1" --> "0..*" SoldeInitial : solde d ouverture
```

## Achats et fournisseurs

L’achat est distinct de la réception ; seule une réception validée entre en stock ; les frais d’approche sont répartis sur les lignes.

```mermaid
classDiagram
    class Fournisseur {
        +UUID id
        +String code
        +String nom
        +String telephone
        +bool actif
        +int version
    }
    class Achat {
        +UUID id
        +String numero
        +StatutAchat statut
        +Date dateAchat
        +String nomFournisseurCopie
        +Decimal total
        +int version
    }
    class LigneAchat {
        +Decimal quantiteCommandee
        +Decimal facteurConversion
        +Decimal prixUnitaire
        +Decimal quantiteRecue
    }
    class Reception {
        +UUID id
        +String numero
        +StatutReception statut
        +Instant dateReception
    }
    class LigneReception {
        +Decimal quantiteBase
        +Decimal coutMarchandise
        +Decimal fraisApprocheRepartis
        +Decimal coutRevientUnitaire
    }
    class FraisApproche {
        +UUID id
        +String nature
        +Decimal montant
        +String methodeRepartition
    }
    class RetourFournisseur {
        +UUID id
        +String numero
        +StatutRetourFournisseur statut
        +Instant date
    }
    class LigneRetourFournisseur {
        +Decimal quantite
    }
    class AvoirFournisseur {
        +UUID id
        +Decimal montant
        +String statut
    }
    class PaiementFournisseur {
        +UUID id
        +Decimal montant
        +Instant date
        +String reference
    }
    Fournisseur "1" --> "0..*" Achat : fournit
    Achat "1" *-- "1..*" LigneAchat : contient
    LigneAchat "*" --> "1" Produit
    Achat "1" --> "0..*" Reception : reçu en
    Reception "*" --> "1" Depot : dépôt de réception
    Reception "1" *-- "1..*" LigneReception : contient
    LigneReception "*" --> "1" LigneAchat : reçoit
    LigneReception "1" --> "0..1" MouvementStock : entrée de stock
    Reception "1" *-- "0..*" FraisApproche : frais directs
    Achat "0..1" --> "0..*" PaiementFournisseur : réglé par
    Fournisseur "1" --> "0..*" SoldeInitial : solde d ouverture
    PaiementFournisseur "*" --> "0..1" SoldeInitial : solde
    PaiementFournisseur "*" --> "1" ModePaiement : mode
    RetourFournisseur "*" --> "1" Reception : porte sur
    RetourFournisseur "1" *-- "1..*" LigneRetourFournisseur : contient
    LigneRetourFournisseur "*" --> "1" LigneReception : retourne
    LigneRetourFournisseur "1" --> "0..1" MouvementStock : sortie de stock
    RetourFournisseur "1" --> "0..*" AvoirFournisseur : donne lieu à
```

## Amendements issus de l’audit (V1.2) et de la V1.3

Changements par rapport à la version précédente des schémas. La colonne Décision renvoie aux questions Q de l’audit et aux décisions D de la spécification.

| Classes | Modification | Décision |
| --- | --- | --- |
| StockDepot, MouvementStock | valeurStock ajoutée, le CUMP en découle. Mouvement : coutUnitaire, deltaValeur, dateOperation, dateValidation ; types ENTREE_STOCK_INITIAL et AJUSTEMENT_VALEUR | Q4 |
| Reservation, DesaffectationReservation | Plus d’expiration ; quantiteConsommee ajoutée ; nouvelle classe qui trace chaque désaffectation | Q1, Q2, Q13 |
| LigneVente, ClotureResteALivrer | quantiteCloturee ajoutée ; état À_APPROVISIONNER ; nouvelle classe pour la clôture du reste à livrer | Q2, Q3 |
| Vente | modeReglement : COMPTANT, ACOMPTE_PUIS_SOLDE, CREDIT | Q8 |
| AutorisationSurPlace | empreinteOperation, valeurMax, expireLe, consommeeLe ; statuts CONSOMMEE et EXPIREE (remplacé en V1.3, voir plus bas) | Q7 |
| RemboursementClient | Lien obligatoire vers CreditClient ; lien vers le retour supprimé | Q5 |
| PaiementClient | montantRecu, montantRendu, montantImpute ; operateur, referenceNormalisee, numeroPayeur ; statutVerification ; saisi par et vérifié par | Q9, AN-11 |
| SoldeInitial, AffectationPaiement, PaiementFournisseur | Nouvelle classe de solde d’ouverture (client ou fournisseur) ; un paiement peut la solder comme une vente | Q11 |
| Produit, TauxTvaProduit, Client | Taux de TVA versionné par date d’effet ; codeRegimeTva sur le produit, regimeTva sur le client (retiré en V1.3, voir plus bas) | AN-19 |
| Entreprise, Produit, Client, Fournisseur, TauxTvaProduit | TVA et IFU retirés : TauxTvaProduit supprimée ; ifu, regimeTva, codeRegimeTva et modeSaisiePrix supprimés ; adresse et telephone ajoutés à Entreprise pour l’impression des factures | D-06 (remplacé), D-31 |
| Devis, LigneDevis, Vente, LigneVente, Achat | Un seul montant net : total et net remplacent totalHt, totalTva, totalTtc, netHt, tauxTva et netTtc ; ifuClientCopie supprimé | D-06 (remplacé), D-31 |
| Facture | statutCertification, referenceFiscale et codeQr supprimés ; numeroInterne devient numero ; nomClientCopie et total ajoutés ; avoir aussi pour une annulation de vente | D-07 (remplacé), D-32 |
| AutorisationSurPlace | Classe réduite à une trace immuable (typeAction, typeObjet, idObjet, valeursOperation, motif, date) ; plus de statut, d’empreinte, d’expiration ni de consommation ; approbateur obligatoire | D-23 (remplacé) |
| NoteClient | Supprimée avec les litiges | D-31 |
| AffectationPaiement, SoldeInitial, Echeancier | Lien AffectationPaiement vers Tranche supprimé (statut de tranche calculé par cumul) ; échéancier sur solde initial remplacé par l’attribut dateEcheance | D-33 |
| AjustementCreance | Nouvelle classe : réduction de créance d’un retour ou d’une clôture du reste à livrer, liée à la vente | D-34 |
| PieceJointe | nomStockage devient cleStockage : clé opaque de l’interface de stockage (disque local ou stockage objet), jamais un chemin absolu | D-35, RG-EXP-012 |
| Parametre | typeCible et idCible ajoutés (idCible est un texte : UUID d’un rôle, client ou produit, ou code d’un type de document ou d’une catégorie) : une valeur de portée Rôle, Client, Produit, Type de document ou Catégorie désigne sa cible | Section 10 |
| Client | Lien vers CategorieCommerciale ajouté (manquait au modèle : la catégorie d’une vente est celle du client, RG-VTE-003 ; catégorie « Détail » sans client) | RG-VTE-003 |

## Énumérations

Valeurs autorisées des types et statuts cités dans les diagrammes. Les transitions permises sont définies à la section 6 de la spécification.

| Énumération | Valeurs |
| --- | --- |
| TypeProduit | STOCKABLE, SERVICE |
| TypeMouvement | ENTREE_RECEPTION, SORTIE_LIVRAISON, ENTREE_RETOUR_CLIENT, CONTROLE_VERS_VENDABLE, CONTROLE_VERS_BLOQUE, SORTIE_RETOUR_FOURNISSEUR, SORTIE_PERTE, AJUSTEMENT_POSITIF, AJUSTEMENT_NEGATIF, TRANSFERT_SORTIE, TRANSFERT_ENTREE, REGULARISATION, ENTREE_STOCK_INITIAL, AJUSTEMENT_VALEUR |
| StatutDevis | BROUILLON, EMIS, CONVERTI, EXPIRE, REFUSE |
| StatutVente | BROUILLON, VALIDEE, ANNULEE, ABANDONNEE |
| StatutLivraisonLigne | A_LIVRER, PARTIELLEMENT_LIVREE, LIVREE (livré + clôturé = vendu), A_APPROVISIONNER, ANNULEE |
| StatutReservation | ACTIVE, CONSOMMEE, LIBEREE (aucune expiration automatique) |
| StatutRetour | BROUILLON, CONTROLE, ACCEPTE, REFUSE |
| DecisionRetour | REMISE_EN_VENTE, DECLASSE, ENDOMMAGE, PERDU |
| TypeFacture | FACTURE, AVOIR |
| StatutPaiement | ENREGISTRE, COMPENSE |
| StatutRemboursement | DEMANDE, REALISE |
| TypeCredit | AVANCE, AVOIR_RETOUR |
| StatutSession | OUVERTE, CLOTUREE |
| TypeOperationCaisse | ENCAISSEMENT, DECAISSEMENT, REMBOURSEMENT |
| StatutAchat | BROUILLON, VALIDE, ANNULE (l’état de réception est calculé : non reçu, partiel, complet) |
| StatutReception | BROUILLON, VALIDEE |
| StatutRetourFournisseur | BROUILLON, VALIDE |
| StatutTransfert | BROUILLON, VALIDE |
| StatutInventaire | PREPARE, COMPTAGE, RAPPROCHEMENT, EN_ATTENTE_AUTORISATION, VALIDE |
| StatutImport | PREPARE, SIMULE, CONFIRME, EXECUTE |
| ModeReglement | COMPTANT, ACOMPTE_PUIS_SOLDE, CREDIT |
| StatutVerification | DECLARE, VERIFIE |
| NatureSoldeInitial | CREANCE_CLIENT, DETTE_FOURNISSEUR |

## Invariants garantis par le modèle

Chaque règle de gestion doit être tenue par la base chaque fois que c’est possible, et par le code sous verrou sinon.

| Invariant | Règle | Mécanisme prévu |
| --- | --- | --- |
| Le stock physique et le disponible ne sont jamais négatifs | RG-STK-001, 002 | CHECK (physique ≥ 0 et physique ≥ réservé + en contrôle + bloqué) sur StockDepot ; verrou de ligne lors de chaque mouvement |
| Une seule ligne de stock par produit et par dépôt | RG-STK-003 | UNIQUE (produit, dépôt) sur StockDepot |
| Codes produit et codes-barres uniques dans l’installation | RG-CAT-004 | UNIQUE sur Produit.code et CodeBarres.code |
| Tout mouvement a un document source | RG-STK-003 | NOT NULL (typeSource, idSource) ; aucun UPDATE ni DELETE sur MouvementStock |
| Quantité livrée ≤ quantité vendue | RG-LIV-002 | CHECK sur LigneVente ; verrou de la ligne pendant la livraison |
| Quantité retournée ≤ livrée − retours antérieurs | RG-RET-001 | Contrôle applicatif sous verrou de la ligne de vente (une somme ne s’exprime pas en CHECK simple) |
| Affectations ≤ montant du paiement et ≤ solde de la vente | RG-PAI-004 | Contrôle applicatif sous verrou ; trigger différé en filet de sécurité |
| Somme des tranches = montant à payer à crédit | RG-PAI-006 | Contrainte différée (trigger) vérifiée en fin de transaction |
| Référence mobile money unique par mode de paiement | RG-PAI-010 | UNIQUE partiel (mode, référence) lorsque la référence n’est pas nulle |
| Une seule session ouverte par caisse | RG-CAI-001 | UNIQUE partiel (caisse) lorsque statut = OUVERTE |
| Numéro unique par type de document et par période | RG-NUM-001 | UNIQUE (type, période, numéro) ; CompteurNumerotation verrouillé dans la transaction |
| Une requête rejouée ne crée pas de doublon | RG-GEN-006 | Clé primaire sur CleIdempotence ; empreinte comparée à chaque rejeu |
| Un document validé n’est ni modifié ni supprimé | RG-GEN-004 | Triggers refusant UPDATE et DELETE sur les lignes validées ; corrections par nouvelles lignes liées |
| Le journal d’audit est en écriture seule | RG-SEC-008 | Rôle SQL applicatif sans UPDATE ni DELETE sur JournalAudit |
| Une vente validée a au moins une ligne | RG-VTE-002 | Contrainte différée (trigger) |
| Les fiches modifiables détectent les conflits | RG-GEN-008 | Colonne version NOT NULL ; @Version côté JPA |
| Les lignes de document conservent leurs valeurs historiques | RG-GEN-003 | Colonnes de copie (prix, remise, conversion, coût) NOT NULL sur chaque ligne |
| Un utilisateur a au moins un rôle | RG-SEC-001 | Contrôle applicatif à la création et à la modification |
| valeurStock reste cohérente avec la quantité | RG-STK-015 | CHECK (valeurStock ≥ 0) et (quantité physique = 0 ⇒ valeurStock = 0) ; le dernier mouvement solde le résidu d’arrondi |
| Livré + clôturé ≤ vendu | RG-LIV-009 | CHECK (quantiteLivree + quantiteCloturee ≤ quantiteBase) sur LigneVente |
| Un crédit client ne devient jamais négatif | RG-RET-009 | CHECK (montantRestant ≥ 0) sur CreditClient ; verrou à chaque consommation |
| Une autorisation sur place n’a d’effet que dans la requête qui la porte | RG-SEC-006, RG-SEC-013 | Vérification applicative dans la transaction de l’opération (permission ; approbateur différent du demandeur, sauf propriétaire seul marqué) ; aucun UPDATE ni DELETE sur AutorisationSurPlace |
| Le vérificateur d’un paiement n’est pas son auteur | RG-PAI-014 | CHECK (vérifié par ≠ saisi par) |
| Une affectation vise exactement une vente ou un solde initial | RG-OUV-001 | CHECK sur AffectationPaiement : un seul des deux liens est non nul |
| La clé de création d’un document est permanente | RG-GEN-013 | Identifiant UUID v7 généré côté client, utilisé comme clé primaire |
| Une seule facture de type FACTURE par vente validée ; numéro unique par type et par période | RG-FAC-001, RG-NUM-001 | UNIQUE partiel (vente) lorsque type = FACTURE ; UNIQUE (type, période, numéro) ; CompteurNumerotation verrouillé dans la transaction de validation |
| Le total des avoirs d’une facture ne dépasse pas son montant | RG-FAC-003 | Contrôle applicatif sous verrou de la facture ; trigger différé en filet de sécurité |
| Une réduction de créance ne dépasse pas l’impayé de la vente | RG-RET-010 | Contrôle applicatif sous verrou de la vente ; aucun UPDATE ni DELETE sur AjustementCreance |

## Décisions de modélisation

M-01 à M-12 sont validées ; M-13 à M-18 découlent des décisions Q1 à Q14 de l’audit, validées ; M-19 à M-21 découlent des décisions D-31 à D-34 de la V1.3 ; M-22 découle de la décision D-35 de la V1.3.1. M-17 est retirée. Chaque décision indique l’alternative écartée.

| N° | Décision | Raison | Alternative écartée |
| --- | --- | --- | --- |
| M-01 | Une seule classe CreditClient, de type AVANCE ou AVOIR_RETOUR | Même usage dans les deux cas (appliqué à une vente ou remboursé) : un seul circuit à tester | Deux classes séparées |
| M-02 | StockDepot est une projection (physique, réservé, en contrôle, bloqué, CUMP) mise à jour dans la même transaction que le mouvement | Lecture rapide et contraintes CHECK possibles ; MouvementStock reste la source de vérité | Calculer à la volée depuis les mouvements (plus lent, aucune contrainte en base) |
| M-03 | Un mouvement porte trois deltas : physique, en contrôle, bloqué | Les passages du contrôle vers vendable ou bloqué sont tracés sans toucher le physique | Se limiter au type de mouvement |
| M-04 | Le tarif est versionné par date d’effet dans TarifProduit | Le prix applicable est le dernier tarif dont la date d’effet précède la validation ; pas de table de programmation séparée | Table dédiée de prix programmés |
| M-05 | L’identité du client ou du fournisseur est copiée en colonnes sur chaque document (nomClientCopie…) | Respecte RG-GEN-003 sans table d’instantanés supplémentaire | Table d’instantanés |
| M-06 | La facture est une classe distincte de la vente (type FACTURE ou AVOIR) | Porte son propre numéro et permet d’émettre des avoirs et des duplicatas sans toucher la vente ; une référence fiscale pourra s’y ajouter par colonnes (V1.3) | La vente comme seul document, sans avoir ni numéro de facture propre |
| M-07 | Pas de classe Lot en V1 | RG-STK-013 est retiré en V1.3, lots et FEFO sont reportés ; une référence facultative de lot pourra s’ajouter au mouvement | Créer LotStock dès maintenant |
| M-08 | Références polymorphes (typeObjet, idObjet) pour l’audit, les pièces jointes, les notifications, les autorisations et la source des mouvements | Évite des dizaines de clés étrangères ; les liens métier forts restent de vraies clés étrangères | Tables de liaison par type d’objet |
| M-09 | Pas d’héritage JPA : types et statuts par énumérations | Schéma SQL lisible et migrations simples | Héritage JOINED |
| M-10 | L’état de réception d’un achat est calculé, jamais saisi | Évite une incohérence avec les quantités reçues | Statut stocké et synchronisé |
| M-11 | La TVA est hors V1, pour les achats comme pour les ventes (V1.3) | Pas de comptabilité en V1 ; un seul montant net par ligne et par document | Modéliser la TVA déductible dès maintenant |
| M-12 | Aucune colonne entreprise_id dans les tables métier | Décision D-13 : une seule entreprise par base ; les UUID v7 et les événements préparent la consolidation en ligne | L’ajouter à chaque classe métier |
| M-13 | StockDepot porte valeurStock en plus du CUMP ; le CUMP en est dérivé | Évite la dérive d’arrondi et rend vérifiable que transferts et retours ne créent ni ne détruisent de valeur | CUMP seul, arrondi à 4 décimales |
| M-14 | Une classe DesaffectationReservation trace chaque réduction de réservation | Q2 : la désaffectation guidée doit laisser une trace consultable | Se limiter au journal d’audit |
| M-15 | Une classe ClotureResteALivrer matérialise la clôture du reste à livrer | Q3 : opération distincte de l’annulation, avec avoir et autorisation | Un simple statut sur la vente |
| M-16 | SoldeInitial peut être soldé comme une vente (affectation de paiement) | Q11 : reprise des créances et dettes existantes sans fausser le chiffre d’affaires | Ventes d’ouverture fictives |
| M-17 | Retirée en V1.3 : taux de TVA versionné (TauxTvaProduit) | TVA hors périmètre (D-31) ; l’identifiant n’est pas réutilisé | Sans objet |
| M-18 | PaiementClient distingue montant reçu, rendu et imputé | AN-11 : la caisse enregistre reçu moins rendu, sans avance fictive | Un seul montant |
| M-19 | AjustementCreance matérialise toute réduction de créance (retour accepté, clôture du reste à livrer) | Sans elle, le solde d’une vente (dû − affectations) devient faux après un retour ; une seule source pour calculer les tranches | Recalculer le dû à la volée depuis les retours et les clôtures |
| M-20 | AutorisationSurPlace est une trace immuable sans statut ; les identifiants de l’approbateur voyagent dans la requête de l’opération | Liaison à l’opération et usage unique par construction ; aucune expiration à gérer | Cycle de vie complet (demande, accord, consommation, expiration) |
| M-21 | Le statut d’une tranche est calculé en cumulant les paiements de la vente ; aucun lien entre paiement et tranche | Évite les réaffectations quand un retour réduit le dû ; moins de tables et de contrôles | Affecter chaque paiement à une tranche |
| M-22 | PieceJointe ne porte qu’une clé de stockage opaque, lue et écrite derrière une interface de stockage | Le même modèle sert un disque local et un stockage objet en hébergé, sans migration de données | Chemin de fichier absolu stocké en base |

Les schémas intègrent les décisions Q1 à Q14 et D-31 à D-35. Prochaine étape : le modèle physique (jalon J1) à partir de la spécification V1.3.1.