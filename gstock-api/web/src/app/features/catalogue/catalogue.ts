import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core';
import { messageMetier } from '../../core/errors/api-error';
import {
  CategorieProduit,
  Produit,
  ProduitCree,
  UniteMesure,
} from '../../core/models/reference.model';
import { ApiService, uuidv7 } from '../../core/services/api.service';

/** Écran Catalogue : lit le référentiel et crée un produit sans inventer de prix ni de permission. */
@Component({
  selector: 'app-catalogue',
  templateUrl: './catalogue.html',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class Catalogue {
  private readonly api = inject(ApiService);

  readonly produits = signal<Produit[]>([]);
  readonly recherche = signal('');
  readonly erreur = signal<string | null>(null);
  readonly succes = signal<string | null>(null);
  readonly charged = signal(false);

  readonly creationOuverte = signal(false);
  readonly categories = signal<CategorieProduit[]>([]);
  readonly unites = signal<UniteMesure[]>([]);
  readonly nouveauCode = signal('');
  readonly nouveauNom = signal('');
  readonly nouveauType = signal<'STOCKABLE' | 'SERVICE'>('STOCKABLE');
  readonly nouveauPrix = signal('');
  readonly categorieId = signal('');
  readonly uniteId = signal('');

  readonly visibles = computed(() => {
    const terme = this.recherche().trim().toLocaleLowerCase('fr');
    return this.produits().filter((p) =>
      !terme || `${p.nom} ${p.code}`.toLocaleLowerCase('fr').includes(terme),
    );
  });

  constructor() {
    this.charger();
  }

  charger(): void {
    this.api.lire<Produit[]>('/v1/products').subscribe({
      next: (produits) => {
        this.produits.set(produits);
        this.charged.set(true);
        this.erreur.set(null);
      },
      error: (e) => this.erreur.set(messageMetier(e)),
    });
  }

  ouvrirCreation(): void {
    this.creationOuverte.update((ouvert) => !ouvert);
    this.succes.set(null);
    this.erreur.set(null);
    if (!this.creationOuverte() || (this.categories().length > 0 && this.unites().length > 0)) return;
    this.api.lire<CategorieProduit[]>('/v1/product-categories').subscribe({
      next: (categories) => {
        this.categories.set(categories);
        if (categories.length > 0) this.categorieId.set(categories[0].id);
      },
      error: (e) => this.erreur.set(messageMetier(e)),
    });
    this.api.lire<UniteMesure[]>('/v1/measurement-units').subscribe({
      next: (unites) => {
        this.unites.set(unites);
        if (unites.length > 0) this.uniteId.set(unites[0].id);
      },
      error: (e) => this.erreur.set(messageMetier(e)),
    });
  }

  creerProduit(): void {
    const code = this.nouveauCode().trim();
    const nom = this.nouveauNom().trim();
    const prix = this.nouveauPrix().trim();
    if (!code || !nom || !prix || !this.categorieId() || !this.uniteId()) {
      this.erreur.set('Renseignez le code, la désignation, le prix, la catégorie et l’unité.');
      return;
    }
    this.erreur.set(null);
    this.api.envoyer<ProduitCree>('/v1/products', {
      id: uuidv7(),
      code,
      nom,
      type: this.nouveauType(),
      prixStandard: prix,
      categorieId: this.categorieId(),
      uniteId: this.uniteId(),
    }).subscribe({
      next: (produit) => {
        this.succes.set(`Produit ${produit.nom} créé. Il est maintenant sélectionnable dans une vente.`);
        this.creationOuverte.set(false);
        this.nouveauCode.set('');
        this.nouveauNom.set('');
        this.nouveauPrix.set('');
        this.charger();
      },
      error: (e) => this.erreur.set(messageMetier(e)),
    });
  }

  prix(produit: Produit): string {
    return `${produit.prixStandard.toLocaleString('fr-FR', { maximumFractionDigits: 0 })} FCFA`;
  }
}
