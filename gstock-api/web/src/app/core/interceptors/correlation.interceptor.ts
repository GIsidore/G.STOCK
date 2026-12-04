import { HttpInterceptorFn } from '@angular/common/http';
import { environment } from '../../../environments/environment';

/**
 * Chaque appel API porte un identifiant de correlation : le backend le reprend dans sa réponse
 * et dans ses journaux, ce qui permet de relier une erreur affichée à la trace serveur.
 */
export const correlationInterceptor: HttpInterceptorFn = (requete, suite) => {
  if (!requete.url.startsWith(environment.apiUrl)) {
    return suite(requete);
  }
  const identifiant = globalThis.crypto?.randomUUID?.() ?? `web-${Date.now()}`;
  return suite(requete.clone({ setHeaders: { 'X-Correlation-Id': identifiant } }));
};
