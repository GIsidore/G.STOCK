import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { firstValueFrom } from 'rxjs';
import { AuthService } from './auth.service';

describe('AuthService', () => {
  let service: AuthService;
  let http: HttpTestingController;

  beforeEach(() => {
    sessionStorage.clear();
    TestBed.configureTestingModule({
      providers: [provideHttpClient(), provideHttpClientTesting()],
    });
    service = TestBed.inject(AuthService);
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => {
    http.verify();
    sessionStorage.clear();
  });

  const reponse = {
    jeton: 'jeton-opaque-de-test',
    type: 'Bearer',
    expireDansMinutes: 30,
    utilisateur: {
      id: '11111111-1111-4111-8111-111111111111',
      identifiant: 'admin',
      nomComplet: 'Administrateur',
      roles: ['ADMINISTRATEUR'],
      permissions: ['UTILISATEUR_LIRE'],
    },
  };

  it('conserve le jeton opaque pour la session de l onglet uniquement', async () => {
    const promesse = firstValueFrom(
      service.connexion({ identifiant: 'admin', motDePasse: 'secret' }),
    );
    const requete = http.expectOne('/api/v1/auth/login');
    expect(requete.request.method).toBe('POST');
    expect(requete.request.body).toEqual({ identifiant: 'admin', motDePasse: 'secret' });
    requete.flush(reponse);

    const utilisateur = await promesse;
    expect(utilisateur.nomComplet).toBe('Administrateur');
    expect(service.jeton()).toBe('jeton-opaque-de-test');
    expect(service.estAuthentifie()).toBe(true);
    expect(service.aPermission('UTILISATEUR_LIRE')).toBe(true);
    expect(sessionStorage.getItem('gstock.jeton')).toBe('jeton-opaque-de-test');
    expect(localStorage.getItem('gstock.jeton')).toBeNull();
  });

  it('reste non authentifie si le serveur refuse le jeton au demarrage', async () => {
    sessionStorage.setItem('gstock.jeton', 'jeton-perime');
    // Le jeton est lu a la construction : on instancie un service frais dans le contexte d'injection.
    const serviceFrais = TestBed.runInInjectionContext(() => new AuthService());

    const promesse = firstValueFrom(serviceFrais.restaurerSession());
    http.expectOne('/api/v1/auth/me').flush('invalide', { status: 401, statusText: 'Unauthorized' });
    expect(await promesse).toBeNull();
    expect(serviceFrais.estAuthentifie()).toBe(false);
    expect(sessionStorage.getItem('gstock.jeton')).toBeNull();
  });

  it('revoque le jeton cote serveur puis le supprime localement', () => {
    service.connexion({ identifiant: 'admin', motDePasse: 'secret' }).subscribe();
    http.expectOne('/api/v1/auth/login').flush(reponse);
    expect(service.jeton()).toBe('jeton-opaque-de-test');

    let termine = false;
    service.deconnexion().subscribe({ complete: () => (termine = true) });
    const requete = http.expectOne('/api/v1/auth/logout');
    expect(requete.request.method).toBe('POST');
    requete.flush(null, { status: 204, statusText: 'No Content' });

    expect(termine).toBe(true);
    expect(service.jeton()).toBeNull();
    expect(service.utilisateur()).toBeNull();
  });
});
