import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core';
import { messageMetier } from '../../core/errors/api-error';
import { DocumentImpression } from '../../core/models/reference.model';
import { ApiService } from '../../core/services/api.service';
import { Badge } from '../../shared/ui/badge/badge';
import { Icon } from '../../shared/ui/icon/icon';
import { PageHeader } from '../../shared/ui/page-header/page-header';

/** Écran Documents : tirages journalisés, premier tirage original puis duplicata. */
@Component({
  selector: 'app-documents',
  templateUrl: './documents.html',
  imports: [PageHeader, Badge, Icon],
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class Documents {
  private readonly api = inject(ApiService);

  readonly types = [
    { code: 'FACTURE', libelle: 'Facture', chemin: '/v1/invoices' },
    { code: 'LIVRAISON', libelle: 'Bon de livraison', chemin: '/v1/deliveries' },
    { code: 'RETOUR', libelle: 'Retour client', chemin: '/v1/returns' },
  ] as const;

  readonly type = signal<string>('FACTURE');
  readonly numero = signal('');
  readonly document = signal<DocumentImpression | null>(null);
  readonly erreur = signal<string | null>(null);

  imprimer(): void {
    const type = this.types.find((element) => element.code === this.type());
    const numero = this.numero().trim();
    if (!type || !numero) {
      this.erreur.set('Choisissez un type de document et saisissez son numéro.');
      return;
    }
    this.erreur.set(null);
    this.api.lire<DocumentImpression>(`${type.chemin}/${encodeURIComponent(numero)}/print`).subscribe({
      next: (document) => this.document.set(document),
      error: (e) => this.erreur.set(messageMetier(e)),
    });
  }
}
