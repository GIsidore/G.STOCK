import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core';
import { messageMetier } from '../../core/errors/api-error';
import { DocumentImpression, LigneVente, Livraison, Vente } from '../../core/models/reference.model';
import { ApiService, uuidv7 } from '../../core/services/api.service';
import { Badge } from '../../shared/ui/badge/badge';
import { EtatVide } from '../../shared/ui/etat-vide/etat-vide';
import { PageHeader } from '../../shared/ui/page-header/page-header';

/** Écran Livraisons : sortie de stock uniquement ici, jamais à la validation de la vente. */
@Component({
  selector: 'app-livraisons',
  templateUrl: './livraisons.html',
  imports: [PageHeader, Badge, EtatVide],
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class Livraisons {
  private readonly api = inject(ApiService);
  private cleIdempotence: string | null = null;
  private idBrouillon = uuidv7();

  readonly ventes = signal<Vente[]>([]);
  readonly lignes = signal<LigneVente[]>([]);
  readonly quantites = signal<Partial<Record<string, string>>>({});
  readonly venteId = signal('');
  readonly adresse = signal('');
  readonly contact = signal('');
  readonly livreur = signal('');
  readonly approbateurId = signal('');
  readonly motifAutorisation = signal('');
  readonly motif = signal('');
  readonly livraison = signal<Livraison | null>(null);
  readonly document = signal<DocumentImpression | null>(null);
  readonly erreur = signal<string | null>(null);
  readonly enCours = signal(false);

  constructor() {
    this.api.lire<Vente[]>('/v1/sales').subscribe({
      next: (ventes) => this.ventes.set(ventes.filter((vente) => vente.statut === 'VALIDEE')),
      error: (e) => this.erreur.set(messageMetier(e)),
    });
  }

  choisirVente(id: string): void {
    this.venteId.set(id);
    this.lignes.set([]);
    this.quantites.set({});
    this.livraison.set(null);
    this.document.set(null);
    this.erreur.set(null);
    this.cleIdempotence = uuidv7();
    this.idBrouillon = uuidv7();
    if (!id) return;
    this.api.lire<LigneVente[]>(`/v1/sales/${id}/lines`).subscribe({
      next: (lignes) => this.lignes.set(lignes),
      error: (e) => this.erreur.set(messageMetier(e)),
    });
  }

  quantite(ligneId: string, valeur: string): void {
    this.quantites.update((quantites) => ({ ...quantites, [ligneId]: valeur }));
  }

  restant(ligne: LigneVente): string {
    const reste = Number(ligne.quantiteBase) - Number(ligne.quantiteLivree);
    return (reste > 0 ? reste : 0).toFixed(3);
  }

  livrer(): void {
    const lignes = Object.fromEntries(
      Object.entries(this.quantites()).filter(([, quantite]) => (quantite ?? '').trim() !== ''),
    );
    if (!this.venteId() || Object.keys(lignes).length === 0 || !this.cleIdempotence) {
      this.erreur.set('Choisissez une vente et indiquez la quantité livrée d’au moins une ligne.');
      return;
    }
    this.erreur.set(null);
    this.enCours.set(true);
    const derogation = this.approbateurId()
      ? { approbateurId: this.approbateurId(), motifAutorisation: this.motifAutorisation() || null }
      : {};
    this.api.envoyer<Livraison>('/v1/deliveries', {
      id: this.idBrouillon,
      venteId: this.venteId(),
      lignes,
      adresse: this.adresse() || null,
      contact: this.contact() || null,
      livreur: this.livreur() || null,
      motif: this.motif() || null,
      ...derogation,
    }, this.cleIdempotence).subscribe({
      next: (livraison) => {
        this.livraison.set(livraison);
        this.enCours.set(false);
      },
      error: (e) => {
        this.erreur.set(messageMetier(e));
        this.enCours.set(false);
      },
    });
  }

  imprimer(): void {
    const numero = this.livraison()?.numero;
    if (!numero) return;
    this.erreur.set(null);
    this.api.lire<DocumentImpression>(`/v1/deliveries/${encodeURIComponent(numero)}/print`).subscribe({
      next: (document) => this.document.set(document),
      error: (e) => this.erreur.set(messageMetier(e)),
    });
  }
}
