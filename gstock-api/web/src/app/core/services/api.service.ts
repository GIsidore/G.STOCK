import { HttpClient, HttpHeaders } from '@angular/common/http';
import { inject, Injectable } from '@angular/core';
import { Observable } from 'rxjs';
import { environment } from '../../../environments/environment';

/**
 * Accès API unique des écrans métier. Les droits ne sont jamais décidés ici : le backend
 * vérifie chaque permission et chaque périmètre. Ce service ne fait que transmettre les
 * requêtes et les erreurs, telles quelles, à l'interface.
 */
@Injectable({ providedIn: 'root' })
export class ApiService {
  private readonly http = inject(HttpClient);

  lire<T>(chemin: string): Observable<T> {
    return this.http.get<T>(`${environment.apiUrl}${chemin}`);
  }

  /** Les exports sont du texte brut ; le navigateur ne gère pas l'en-tête Bearer d'un lien simple. */
  lireTexte(chemin: string): Observable<string> {
    return this.http.get(`${environment.apiUrl}${chemin}`, { responseType: 'text' });
  }

  envoyer<T>(chemin: string, corps: unknown, cleIdempotence?: string): Observable<T> {
    const headers = cleIdempotence
      ? new HttpHeaders({ 'Idempotency-Key': cleIdempotence })
      : undefined;
    return this.http.post<T>(`${environment.apiUrl}${chemin}`, corps, { headers });
  }

  /** Modification d'une ressource existante ; les règles restent vérifiées par le backend. */
  modifier<T>(chemin: string, corps: unknown): Observable<T> {
    return this.http.put<T>(`${environment.apiUrl}${chemin}`, corps);
  }
}

/** UUID v7 : identifiant généré côté client pour les créations de documents (D-28). */
export function uuidv7(): string {
  const octets = new Uint8Array(16);
  crypto.getRandomValues(octets);
  const millisecondes = BigInt(Date.now());
  octets[0] = Number((millisecondes >> 40n) & 0xffn);
  octets[1] = Number((millisecondes >> 32n) & 0xffn);
  octets[2] = Number((millisecondes >> 24n) & 0xffn);
  octets[3] = Number((millisecondes >> 16n) & 0xffn);
  octets[4] = Number((millisecondes >> 8n) & 0xffn);
  octets[5] = Number(millisecondes & 0xffn);
  octets[6] = 0x70 | (octets[6] & 0x0f);
  octets[8] = 0x80 | (octets[8] & 0x3f);
  const hex = Array.from(octets, (o) => o.toString(16).padStart(2, '0')).join('');
  return `${hex.slice(0, 8)}-${hex.slice(8, 12)}-${hex.slice(12, 16)}-${hex.slice(16, 20)}-${hex.slice(20)}`;
}
