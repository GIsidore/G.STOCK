import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { AuthService } from '../../core/services/auth.service';
import { Icon } from '../../shared/ui/icon/icon';

/** Pages sans métier : 404 et accès refusé. Aucun détail technique n'est affiché. */
@Component({
  selector: 'app-page-systeme',
  imports: [RouterLink, Icon],
  template: `
    <div class="mx-auto flex max-w-xl flex-col items-center py-16 text-center">
      <div class="grid size-16 place-items-center rounded-3xl bg-marine-50 text-marine-700">
        <app-icon [nom]="estRefus() ? 'administration' : 'catalogue'" class="size-8" />
      </div>
      <p class="mt-6 text-xs font-semibold uppercase tracking-widest text-teal-700">G.STOCK</p>
      <h1 class="mt-2 text-3xl font-semibold tracking-tight text-marine-900">{{ titre() }}</h1>
      <p class="mt-3 text-sm leading-relaxed text-slate-600">{{ message() }}</p>
      @if (auth.estAuthentifie()) {
        <p class="mt-4 text-sm text-slate-600">Contactez votre administrateur si vous pensez avoir besoin d’un accès.</p>
      }
      <a
        routerLink="/connexion"
        class="mt-8 inline-flex items-center gap-2 rounded-xl bg-marine-800 px-5 py-3 text-sm font-semibold text-white hover:bg-marine-900"
      >
        Retour à la connexion
        <app-icon nom="fleche" class="size-4" />
      </a>
    </div>
  `,
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class PageSysteme {
  protected readonly auth = inject(AuthService);
  private readonly route = inject(ActivatedRoute);

  protected readonly titre = signal(String(this.route.snapshot.data['titre'] ?? 'Information'));
  protected readonly message = signal(this.calculerMessage());
  protected readonly estRefus = signal(this.titre().toLowerCase().includes('refusé') || this.route.snapshot.queryParamMap.get('raison') === 'aucun-acces');

  private calculerMessage(): string {
    if (this.route.snapshot.queryParamMap.get('raison') === 'aucun-acces') {
      return "Aucune fonctionnalité n’est associée à votre compte pour le moment.";
    }
    return String(this.route.snapshot.data['message'] ?? "Vous n'avez pas accès à cet écran avec votre compte actuel.");
  }
}
