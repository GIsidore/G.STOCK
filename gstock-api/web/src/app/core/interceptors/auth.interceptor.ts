import { HttpInterceptorFn } from '@angular/common/http';
import { inject } from '@angular/core';
import { environment } from '../../../environments/environment';
import { AuthService } from '../services/auth.service';

/** Ajoute le jeton opaque sur les seuls appels API ; aucun cookie de session, aucun CSRF. */
export const authInterceptor: HttpInterceptorFn = (requete, suite) => {
  const jeton = inject(AuthService).jeton();
  if (!jeton || !requete.url.startsWith(environment.apiUrl)) {
    return suite(requete);
  }
  return suite(requete.clone({ setHeaders: { Authorization: `Bearer ${jeton}` } }));
};
