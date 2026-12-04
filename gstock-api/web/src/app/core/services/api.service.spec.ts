import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { firstValueFrom } from 'rxjs';
import { ApiService, uuidv7 } from './api.service';

describe('ApiService', () => {
  let service: ApiService;
  let http: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [provideHttpClient(), provideHttpClientTesting()],
    });
    service = TestBed.inject(ApiService);
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => http.verify());

  it('lit les references depuis le backend sans jamais les inventer', async () => {
    const promesse = firstValueFrom(service.lire<{ nom: string }[]>('/v1/products'));
    http.expectOne('/api/v1/products').flush([{ nom: 'Cahier' }]);
    expect((await promesse)[0].nom).toBe('Cahier');
  });

  it('envoie la cle d idempotence sur une validation', () => {
    service.envoyer('/v1/sales/1/validate', {}, 'cle-de-test').subscribe();
    const requete = http.expectOne('/api/v1/sales/1/validate');
    expect(requete.request.method).toBe('POST');
    expect(requete.request.headers.get('Idempotency-Key')).toBe('cle-de-test');
    requete.flush({});
  });

  it('n envoie pas de cle sur un POST non idempotent', () => {
    service.envoyer('/v1/sales', { identifiant: 'x' }).subscribe();
    const requete = http.expectOne('/api/v1/sales');
    expect(requete.request.headers.has('Idempotency-Key')).toBe(false);
    requete.flush({}, { status: 201, statusText: 'Created' });
  });

  it('genere des UUID v7 pour les identifiants de documents', () => {
    const un = uuidv7();
    const deux = uuidv7();
    expect(un).toMatch(
      /^[0-9a-f]{8}-[0-9a-f]{4}-7[0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}$/,
    );
    expect(un).not.toBe(deux);
  });
});
