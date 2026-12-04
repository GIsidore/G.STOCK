import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core';
import { messageMetier } from '../../core/errors/api-error';
import {
  CategorieCommerciale,
  Client,
  ClientCree,
  Depot,
  Produit,
  Vente,
} from '../../core/models/reference.model';
import { ApiService, uuidv7 } from '../../core/services/api.service';

interface VenteCreee {
  id: string;
  statut: string;
  total: string;
}

interface VenteValidee {
  id: string;
  numero: string;
  statut: string;
  factureNumero: string;
  total: string;
}

/** Écran Ventes : création d'un brouillon puis validation idempotente, sans contourner le backend. */
@Component({
  selector: 'app-ventes',
  templateUrl: './ventes.html',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class Ventes {
  private readonly api = inject(ApiService);

  readonly clients = signal<Client[]>([]);
  readonly produits = signal<Produit[]>([]);
  readonly depots = signal<Depot[]>([]);
  readonly ventes = signal<Vente[]>([]);
  readonly clientId = signal('');
  readonly modeReglement = signal('COMPTANT');
  readonly produitId = signal('');
  readonly depotId = signal('');
  readonly quantite = signal('1');
  readonly prixUnitaire = signal('');
  readonly remiseGlobale = signal('');
  readonly brouillon = signal<VenteCreee | null>(null);
  readonly validee = signal<VenteValidee | null>(null);
  readonly erreur = signal<string | null>(null);
  readonly succes = signal<string | null>(null);
  readonly enCours = signal(false);

  readonly creationClientOuverte = signal(false);
  readonly categoriesCommerciales = signal<CategorieCommerciale[]>([]);
  readonly nouveauClientCode = signal('');
  readonly nouveauClientNom = signal('');
  readonly nouveauClientTelephone = signal('');
  readonly nouveauClientPlafond = signal('');
  readonly nouveauClientDelai = signal('7');
  readonly categorieCommercialeId = signal('');

  constructor() {
    this.api.lire<Client[]>('/v1/clients').subscribe({ next: (c) => this.clients.set(c) });
    this.api.lire<Produit[]>('/v1/products').subscribe({ next: (p) => this.produits.set(p) });
    this.api.lire<Depot[]>('/v1/depots').subscribe({ next: (d) => this.depots.set(d) });
    this.api.lire<Vente[]>('/v1/sales').subscribe({ next: (v) => this.ventes.set(v) });
  }

  private cleIdempotence: string | null = null;

  choisirProduit(id: string): void {
    this.produitId.set(id);
    const produit = this.produits().find((p) => p.id === id);
    this.prixUnitaire.set(produit ? String(produit.prixStandard) : '');
  }

  ouvrirCreationClient(): void {
    this.creationClientOuverte.update((ouvert) => !ouvert);
    this.succes.set(null);
    this.erreur.set(null);
    if (!this.creationClientOuverte() || this.categoriesCommerciales().length > 0) return;
    this.api.lire<CategorieCommerciale[]>('/v1/commercial-categories').subscribe({
      next: (categories) => {
        this.categoriesCommerciales.set(categories);
        if (categories.length > 0) this.categorieCommercialeId.set(categories[0].id);
      },
      error: (e) => this.echec(e),
    });
  }

  creerClient(): void {
    const code = this.nouveauClientCode().trim();
    const nom = this.nouveauClientNom().trim();
    if (!code || !nom || !this.categorieCommercialeId()) {
      this.erreur.set('Renseignez le code, le nom et la catégorie commerciale du client.');
      return;
    }
    this.erreur.set(null);
    this.api.envoyer<ClientCree>('/v1/clients', {
      id: uuidv7(),
      code,
      nom,
      telephone: this.nouveauClientTelephone().trim() || null,
      plafondCredit: this.nouveauClientPlafond().trim() || null,
      delaiPaiementJours: Number(this.nouveauClientDelai()),
      categorieCommercialeId: this.categorieCommercialeId(),
    }).subscribe({
      next: (client) => {
        this.succes.set(`Client ${client.nom} créé et sélectionné pour la vente.`);
        this.creationClientOuverte.set(false);
        this.nouveauClientCode.set('');
        this.nouveauClientNom.set('');
        this.nouveauClientTelephone.set('');
        this.nouveauClientPlafond.set('');
        this.api.lire<Client[]>('/v1/clients').subscribe((liste) => {
          this.clients.set(liste);
          this.clientId.set(client.id);
        });
      },
      error: (e) => this.echec(e),
    });
  }

  creer(): void {
    this.succes.set(null);
    this.erreur.set(null);
    this.validee.set(null);
    this.enCours.set(true);
    const requete = {
      id: uuidv7(),
      clientId: this.clientId(),
      modeReglement: this.modeReglement(),
      lignes: [
        {
          produitId: this.produitId(),
          depotId: this.depotId(),
          quantite: this.quantite(),
          prixUnitaire: this.prixUnitaire(),
        },
      ],
      ...(this.remiseGlobale() ? { remiseGlobale: this.remiseGlobale() } : {}),
    };
    this.api.envoyer<VenteCreee>('/v1/sales', requete).subscribe({
      next: (creee) => {
        this.brouillon.set(creee);
        // Une seule clé par tentative de validation : un renvoi rejoue la même opération.
        this.cleIdempotence = uuidv7();
        this.enCours.set(false);
        this.api.lire<Vente[]>('/v1/sales').subscribe({ next: (v) => this.ventes.set(v) });
      },
      error: (e) => this.echec(e),
    });
  }

  valider(): void {
    const brouillon = this.brouillon();
    if (!brouillon || !this.cleIdempotence) return;
    this.erreur.set(null);
    this.enCours.set(true);
    this.api
      .envoyer<VenteValidee>(`/v1/sales/${brouillon.id}/validate`, {}, this.cleIdempotence)
      .subscribe({
        next: (validee) => {
          this.validee.set(validee);
          this.brouillon.set(null);
          this.cleIdempotence = null;
          this.enCours.set(false);
          this.api.lire<Vente[]>('/v1/sales').subscribe({ next: (v) => this.ventes.set(v) });
        },
        error: (e) => this.echec(e),
      });
  }

  private echec(erreur: unknown): void {
    this.erreur.set(messageMetier(erreur));
    this.enCours.set(false);
  }
}
