import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core';
import { messageMetier } from '../../core/errors/api-error';
import { AnnulationVente, ClotureReste, Vente } from '../../core/models/reference.model';
import { ApiService, uuidv7 } from '../../core/services/api.service';
import { Badge } from '../../shared/ui/badge/badge';
import { EtatVide } from '../../shared/ui/etat-vide/etat-vide';
import { PageHeader } from '../../shared/ui/page-header/page-header';

/** Écran Annulations : opérations irréversibles, motivées, autorisées et rejouables sans doublon. */
@Component({
  selector: 'app-annulations',
  templateUrl: './annulations.html',
  imports: [PageHeader, Badge, EtatVide],
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class Annulations {
  private readonly api = inject(ApiService);
  private cleAnnulation: string | null = null;
  private cleCloture: string | null = null;
  private idCloture = uuidv7();

  readonly ventes = signal<Vente[]>([]);
  readonly venteId = signal('');
  readonly motif = signal('');
  readonly motifCloture = signal('');
  readonly approbateurId = signal('');
  readonly motifAutorisation = signal('');
  readonly annulation = signal<AnnulationVente | null>(null);
  readonly cloture = signal<ClotureReste | null>(null);
  readonly erreur = signal<string | null>(null);

  constructor() {
    this.api.lire<Vente[]>('/v1/sales').subscribe({
      next: (ventes) => this.ventes.set(ventes.filter((vente) => vente.statut === 'VALIDEE')),
      error: (e) => this.erreur.set(messageMetier(e)),
    });
  }

  choisirVente(id: string): void {
    this.venteId.set(id);
    this.annulation.set(null);
    this.cloture.set(null);
    this.erreur.set(null);
    this.cleAnnulation = uuidv7();
    this.cleCloture = uuidv7();
    this.idCloture = uuidv7();
  }

  private autorisation(): { approbateurId: string; motifAutorisation: string } | null {
    if (!this.approbateurId() || !this.motifAutorisation()) return null;
    return { approbateurId: this.approbateurId(), motifAutorisation: this.motifAutorisation() };
  }

  annuler(): void {
    const vente = this.venteId();
    const autorisation = this.autorisation();
    if (!vente || !this.motif() || !autorisation || !this.cleAnnulation) {
      this.erreur.set('Indiquez un motif, un approbateur distinct et le motif de l’autorisation.');
      return;
    }
    this.erreur.set(null);
    this.api.envoyer<AnnulationVente>(`/v1/sales/${vente}/cancel`, {
      motif: this.motif(),
      ...autorisation,
    }, this.cleAnnulation).subscribe({
      next: (resultat) => this.annulation.set(resultat),
      error: (e) => this.erreur.set(messageMetier(e)),
    });
  }

  cloturer(): void {
    const vente = this.venteId();
    const autorisation = this.autorisation();
    if (!vente || !this.motifCloture() || !autorisation || !this.cleCloture) {
      this.erreur.set('Indiquez le motif, un approbateur distinct et le motif de l’autorisation.');
      return;
    }
    this.erreur.set(null);
    this.api.envoyer<ClotureReste>(`/v1/sales/${vente}/close-remainder`, {
      id: this.idCloture,
      motif: this.motifCloture(),
      ...autorisation,
    }, this.cleCloture).subscribe({
      next: (resultat) => this.cloture.set(resultat),
      error: (e) => this.erreur.set(messageMetier(e)),
    });
  }
}
