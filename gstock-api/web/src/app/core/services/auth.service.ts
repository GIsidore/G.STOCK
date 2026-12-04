import { HttpClient } from '@angular/common/http';
import { computed, inject, Injectable, signal } from '@angular/core';
import { Observable, catchError, map, of, tap } from 'rxjs';
import { environment } from '../../../environments/environment';
import { ConnexionRequete, ConnexionReponse, UtilisateurCourant } from '../models/utilisateur.model';

const CLE_SESSION = 'gstock.jeton';

/**
 * Le jeton opaque vient du serveur : il est gardé dans sessionStorage (durée de l'onglet),
 * jamais écrit dans un cookie ni dans localStorage. Aucun droit n'est lu depuis le client :
 * les permissions affichées sont celles renvoyées par le backend.
 */
@Injectable({ providedIn: 'root' })
export class AuthService {
  private readonly http = inject(HttpClient);
  private readonly jetonInterne = signal<string | null>(sessionStorage.getItem(CLE_SESSION));

  readonly utilisateur = signal<UtilisateurCourant | null>(null);
  readonly estAuthentifie = computed(() => this.jetonInterne() !== null && this.utilisateur() !== null);
  readonly nomAffiche = computed(() => this.utilisateur()?.nomComplet ?? '');

  /** Jeton à placer dans Authorization: Bearer. */
  jeton(): string | null {
    return this.jetonInterne();
  }

  connexion(requete: ConnexionRequete): Observable<UtilisateurCourant> {
    return this.http
      .post<ConnexionReponse>(`${environment.apiUrl}/v1/auth/login`, requete)
      .pipe(
        tap((reponse) => {
          sessionStorage.setItem(CLE_SESSION, reponse.jeton);
          this.jetonInterne.set(reponse.jeton);
          this.utilisateur.set(reponse.utilisateur);
        }),
        map((reponse) => reponse.utilisateur),
      );
  }

  /** Appelé au démarrage : restaure l'identité depuis le serveur, jamais depuis le stockage local. */
  restaurerSession(): Observable<UtilisateurCourant | null> {
    if (this.jetonInterne() === null) {
      return of(null);
    }
    return this.http.get<UtilisateurCourant>(`${environment.apiUrl}/v1/auth/me`).pipe(
      tap((utilisateur) => this.utilisateur.set(utilisateur)),
      catchError(() => {
        this.effacerSession();
        return of(null);
      }),
    );
  }

  deconnexion(): Observable<void> {
    return this.http.post<void>(`${environment.apiUrl}/v1/auth/logout`, {}).pipe(
      catchError(() => of(void 0)),
      tap(() => this.effacerSession()),
    );
  }

  effacerSession(): void {
    sessionStorage.removeItem(CLE_SESSION);
    this.jetonInterne.set(null);
    this.utilisateur.set(null);
  }

  aPermission(code: string): boolean {
    return this.utilisateur()?.permissions.includes(code) ?? false;
  }

  aAuMoinsUnePermission(codes: readonly string[]): boolean {
    const permissions = this.utilisateur()?.permissions ?? [];
    return codes.some((code) => permissions.includes(code));
  }
}
