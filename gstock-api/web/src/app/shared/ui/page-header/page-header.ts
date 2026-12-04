import { ChangeDetectionStrategy, Component, input } from '@angular/core';

/** En-tête de page unique : titre, intention et emplacement des actions principales. */
@Component({
  selector: 'app-page-header',
  templateUrl: './page-header.html',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class PageHeader {
  readonly titre = input.required<string>();
  readonly sousTitre = input('');
}
