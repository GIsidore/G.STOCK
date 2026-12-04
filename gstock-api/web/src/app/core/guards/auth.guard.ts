import { inject } from '@angular/core';
import { CanActivateFn, Router } from '@angular/router';
import { AuthService } from '../services/auth.service';

/** Protège le shell applicatif ; l'identité a déjà été restaurée par l'initialiseur. */
export const authGuard: CanActivateFn = (_route, etat) => {
  const auth = inject(AuthService);
  if (auth.estAuthentifie()) {
    return true;
  }
  const routeur = inject(Router);
  return routeur.createUrlTree(['/connexion'], { queryParams: { returnUrl: etat.url } });
};
