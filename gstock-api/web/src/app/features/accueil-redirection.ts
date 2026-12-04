import { inject } from '@angular/core';
import { CanActivateFn, Router } from '@angular/router';
import { AuthService } from '../core/services/auth.service';
import { premiereRouteAutorisee } from '../core/utils/route-accueil';

/** Envoie l'utilisateur sur le premier écran qu'il a le droit d'ouvrir (évite la page « accès refusé » au démarrage). */
export const accueilRedirectionGuard: CanActivateFn = () => {
  const auth = inject(AuthService);
  const routeur = inject(Router);
  const destination = premiereRouteAutorisee(auth);
  if (destination) return routeur.createUrlTree([destination]);
  return routeur.createUrlTree(['/interdit'], { queryParams: { raison: 'aucun-acces' } });
};
