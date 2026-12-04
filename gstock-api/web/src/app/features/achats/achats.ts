import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core';
import { messageMetier } from '../../core/errors/api-error';
import {
  Achat,
  Depot,
  Fournisseur,
  FournisseurCree,
  LigneAchat,
  ModePaiement,
  Produit,
} from '../../core/models/reference.model';
import { ApiService, uuidv7 } from '../../core/services/api.service';

interface AchatCree {
  id: string;
  statut: string;
  total: string;
}

interface Reception {
  id: string;
  achatId: string;
  statut: string;
  coutTotal: string;
}

interface PaiementFournisseur {
  id: string;
  achatId: string;
  montant: string;
  soldeRestant: string;
}

/** Écran Achats : brouillon, réception, validation idempotente et règlement fournisseur. */
@Component({
  selector: 'app-achats',
  templateUrl: './achats.html',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class Achats {
  private readonly api = inject(ApiService);
  private cleIdempotence: string | null = null;

  readonly fournisseurs = signal<Fournisseur[]>([]);
  readonly produits = signal<Produit[]>([]);
  readonly depots = signal<Depot[]>([]);
  readonly modesPaiement = signal<ModePaiement[]>([]);
  readonly achats = signal<Achat[]>([]);
  readonly lignesAchat = signal<LigneAchat[]>([]);

  readonly fournisseurId = signal('');
  readonly produitId = signal('');
  readonly quantiteCommandee = signal('1');
  readonly prixUnitaire = signal('');
  readonly depotId = signal('');
  readonly ligneAchatId = signal('');
  readonly quantiteRecue = signal('1');
  readonly natureFrais = signal('');
  readonly montantFrais = signal('');
  readonly modePaiementCode = signal('');
  readonly referencePaiement = signal('');
  readonly montantPaiement = signal('');

  readonly achat = signal<AchatCree | null>(null);
  readonly reception = signal<Reception | null>(null);
  readonly paiement = signal<PaiementFournisseur | null>(null);
  readonly erreur = signal<string | null>(null);
  readonly succes = signal<string | null>(null);
  readonly enCours = signal(false);

  readonly creationFournisseurOuverte = signal(false);
  readonly nouveauFournisseurCode = signal('');
  readonly nouveauFournisseurNom = signal('');
  readonly nouveauFournisseurTelephone = signal('');

  constructor() {
    this.api.lire<Fournisseur[]>('/v1/suppliers').subscribe({ next: (l) => this.fournisseurs.set(l) });
    this.api.lire<Produit[]>('/v1/products').subscribe({ next: (l) => this.produits.set(l) });
    this.api.lire<Depot[]>('/v1/depots').subscribe({ next: (l) => this.depots.set(l.filter((d) => d.actif)) });
    this.api.lire<ModePaiement[]>('/v1/payment-methods').subscribe({ next: (l) => this.modesPaiement.set(l) });
    this.actualiserAchats();
  }

  private actualiserAchats(): void {
    this.api.lire<Achat[]>('/v1/purchases').subscribe({ next: (l) => this.achats.set(l) });
  }

  private echec(erreur: unknown): void {
    this.erreur.set(messageMetier(erreur));
    this.enCours.set(false);
  }

  creerFournisseur(): void {
    const code = this.nouveauFournisseurCode().trim();
    const nom = this.nouveauFournisseurNom().trim();
    const telephone = this.nouveauFournisseurTelephone().trim();
    if (!code || !nom) {
      this.erreur.set('Renseignez le code et le nom du fournisseur.');
      return;
    }
    this.erreur.set(null);
    this.api.envoyer<FournisseurCree>('/v1/suppliers', {
      id: uuidv7(),
      code,
      nom,
      telephone: telephone || null,
    }).subscribe({
      next: (fournisseur) => {
        this.succes.set(`Fournisseur ${fournisseur.nom} créé et sélectionné pour l’achat.`);
        this.creationFournisseurOuverte.set(false);
        this.nouveauFournisseurCode.set('');
        this.nouveauFournisseurNom.set('');
        this.nouveauFournisseurTelephone.set('');
        this.api.lire<Fournisseur[]>('/v1/suppliers').subscribe((liste) => {
          this.fournisseurs.set(liste);
          this.fournisseurId.set(fournisseur.id);
        });
      },
      error: (e) => this.echec(e),
    });
  }

  creerAchat(): void {
    const fournisseur = this.fournisseurs().find((f) => f.id === this.fournisseurId());
    if (!fournisseur || !this.produitId()) {
      this.erreur.set('Choisissez un fournisseur et un produit.');
      return;
    }
    this.erreur.set(null);
    this.enCours.set(true);
    this.api.envoyer<AchatCree>('/v1/purchases', {
      id: uuidv7(),
      fournisseurId: fournisseur.id,
      nomFournisseur: fournisseur.nom,
      lignes: [{
        produitId: this.produitId(),
        quantiteCommandee: this.quantiteCommandee(),
        prixUnitaire: this.prixUnitaire(),
      }],
    }).subscribe({
      next: (achat) => {
        this.achat.set(achat);
        this.reception.set(null);
        this.paiement.set(null);
        this.enCours.set(false);
        this.actualiserAchats();
        this.chargerLignes(achat.id);
      },
      error: (e) => this.echec(e),
    });
  }

  chargerLignes(achatId: string): void {
    this.api.lire<LigneAchat[]>(`/v1/purchases/${achatId}/lines`).subscribe({
      next: (lignes) => {
        this.lignesAchat.set(lignes);
        if (lignes.length > 0) this.ligneAchatId.set(lignes[0].id);
      },
      error: (e) => this.echec(e),
    });
  }

  creerReception(): void {
    const achat = this.achat();
    if (!achat || !this.depotId() || !this.ligneAchatId()) {
      this.erreur.set('Créez un achat, puis choisissez un dépôt et une ligne à réceptionner.');
      return;
    }
    this.erreur.set(null);
    const frais = this.montantFrais()
      ? [{ nature: this.natureFrais() || 'Transport', montant: this.montantFrais(), methodeRepartition: 'VALEUR' }]
      : [];
    this.api.envoyer<Reception>(`/v1/purchases/${achat.id}/receptions`, {
      id: uuidv7(),
      depotId: this.depotId(),
      lignes: [{ ligneAchatId: this.ligneAchatId(), quantite: this.quantiteRecue() }],
      fraisApproche: frais,
    }).subscribe({
      next: (reception) => {
        this.reception.set(reception);
        this.cleIdempotence = uuidv7();
        this.erreur.set(null);
      },
      error: (e) => this.echec(e),
    });
  }

  validerReception(): void {
    const reception = this.reception();
    if (!reception || !this.cleIdempotence) return;
    this.erreur.set(null);
    this.api.envoyer<Reception>(`/v1/receptions/${reception.id}/validate`, {}, this.cleIdempotence)
      .subscribe({
        next: (validee) => {
          this.reception.set(validee);
          this.actualiserAchats();
        },
        error: (e) => this.echec(e),
      });
  }

  payerFournisseur(): void {
    const achat = this.achat();
    if (!achat || !this.modePaiementCode() || !this.montantPaiement()) {
      this.erreur.set('Choisissez un mode de paiement et indiquez un montant.');
      return;
    }
    this.erreur.set(null);
    this.api.envoyer<PaiementFournisseur>(`/v1/purchases/${achat.id}/payments`, {
      id: uuidv7(),
      modePaiementCode: this.modePaiementCode(),
      montant: this.montantPaiement(),
      reference: this.referencePaiement() || null,
    }).subscribe({
      next: (paiement) => {
        this.paiement.set(paiement);
        this.actualiserAchats();
      },
      error: (e) => this.echec(e),
    });
  }
}
