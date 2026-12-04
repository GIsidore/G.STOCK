import { HttpErrorResponse, HttpInterceptorFn } from '@angular/common/http';
import { inject } from '@angular/core';
import { Router } from '@angular/router';
import { catchError, throwError } from 'rxjs';
import { ApiError, normaliserErreur } from '../errors/api-error';
import { AuthService } from '../services/auth.service';

/** Convertit toute erreur HTTP en ApiError et applique les redirections d'authentification. */
export const errorInterceptor: HttpInterceptorFn = (requete, suite) => {
  const routeur = inject(Router);
  const auth = inject(AuthService);

  return suite(requete).pipe(
    catchError((erreur: HttpErrorResponse) => {
      const apiErreur: ApiError = normaliserErreur(erreur.status, erreur.error);
      const surConnexion = routeur.url.startsWith('/connexion');

      if (apiErreur.statut === 401 && !requete.url.includes('/auth/login')) {
        auth.effacerSession();
        if (!surConnexion) {
          void routeur.navigate(['/connexion'], { queryParams: { returnUrl: routeur.url } });
        }
      } else if (apiErreur.statut === 403 && !routeur.url.startsWith('/interdit')) {
        void routeur.navigate(['/interdit']);
      }
      return throwError(() => apiErreur);
    }),
  );
};
