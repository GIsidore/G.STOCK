import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { ActivatedRoute, Router } from '@angular/router';
import {
  ApiError,
  conseilAutorisation,
  estVerrouillage,
  estApiError,
  messageMetier,
} from '../../core/errors/api-error';
import { AuthService } from '../../core/services/auth.service';
import { Icon } from '../../shared/ui/icon/icon';

@Component({
  selector: 'app-login',
  imports: [FormsModule, Icon],
  templateUrl: './login.html',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class Login {
  private readonly auth = inject(AuthService);
  private readonly routeur = inject(Router);
  private readonly route = inject(ActivatedRoute);

  protected readonly identifiant = signal('');
  protected readonly motDePasse = signal('');
  protected readonly enCours = signal(false);
  protected readonly erreur = signal<ApiError | null>(null);

  protected readonly messageErreur = computed(() => {
    const erreur = this.erreur();
    return erreur ? messageMetier(erreur) : null;
  });
  protected readonly conseil = computed(() => conseilAutorisation(this.erreur()));
  protected readonly verrouille = computed(() => estVerrouillage(this.erreur()));
  protected readonly champs = computed(() => this.erreur()?.champs ?? []);

  protected soumettre(): void {
    if (this.enCours()) {
      return;
    }
    this.erreur.set(null);
    this.enCours.set(true);
    this.auth
      .connexion({
        identifiant: this.identifiant().trim(),
        motDePasse: this.motDePasse(),
      })
      .subscribe({
        next: () => void this.routeur.navigateByUrl(this.pageDestination()),
        error: (echec: unknown) => {
          this.erreur.set(
            estApiError(echec)
              ? echec
              : new ApiError(0, 'ERREUR_CONNEXION', 'Impossible de joindre le serveur G.STOCK.'),
          );
          this.motDePasse.set('');
        },
        complete: () => this.enCours.set(false),
      });
  }

  /** Une redirection ouverte est refusée : seule une URL interne commence par un seul « / ». */
  private pageDestination(): string {
    const retour = this.route.snapshot.queryParamMap.get('returnUrl');
    return retour && retour.startsWith('/') && !retour.startsWith('//')
      ? retour
      : '/tableau-de-bord';
  }
}
