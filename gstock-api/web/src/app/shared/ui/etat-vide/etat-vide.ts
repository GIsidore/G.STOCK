import { ChangeDetectionStrategy, Component, input } from '@angular/core';

/** État vide explicite : l'utilisateur sait toujours pourquoi rien ne s'affiche et quoi faire. */
@Component({
  selector: 'app-etat-vide',
  template: `
    <p class="gst-etat-vide" role="status">
      <span class="size-2.5 shrink-0 rounded-full bg-teal-600" aria-hidden="true"></span>
      <span>{{ message() }}</span>
    </p>
  `,
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class EtatVide {
  readonly message = input.required<string>();
}
