import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { Administration } from './administration/administration';
import { TableauDeBord } from './tableau-de-bord/tableau-de-bord';
import { AuthService } from '../core/services/auth.service';

describe('Tableau de bord et administration', () => {
  let http: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [provideHttpClient(), provideHttpClientTesting(), provideRouter([])],
    });
    http = TestBed.inject(HttpTestingController);
    const auth = TestBed.inject(AuthService);
    auth.utilisateur.set({
      id: 'u1',
      identifiant: 'admin',
      nomComplet: 'Administrateur Test',
      roles: [],
      permissions: ['TABLEAU_BORD_LIRE'],
    });
  });

  afterEach(() => http.verify());

  it('simplifie le tableau de bord et affiche deux diagrammes servis par le backend', () => {
    const fixture = TestBed.createComponent(TableauDeBord);
    fixture.detectChanges();
    http.expectOne('/api/v1/dashboard/summary').flush({
      ventesAujourdhui: 3,
      ventesMois: 27,
      chiffreAffairesMois: '8450000.00',
      valeurStock: '12600000.00',
      creancesRestantes: '1250000.00',
      paiementsAVerifier: 2,
      livraisonsEnAttente: 5,
      alertesStock: 4,
    });
    http.expectOne('/api/v1/dashboard/charts').flush({
      ventesParJour: [
        { libelle: 'lun. 24', valeur: '2' },
        { libelle: 'mar. 25', valeur: '4' },
        { libelle: 'mer. 26', valeur: '1' },
        { libelle: 'jeu. 27', valeur: '6' },
        { libelle: 'ven. 28', valeur: '3' },
        { libelle: 'sam. 29', valeur: '0' },
        { libelle: 'dim. 30', valeur: '5' },
      ],
      stockParDepot: [
        { libelle: 'Dépôt principal', valeur: '12600000.00' },
        { libelle: 'Dépôt secondaire', valeur: '4200000.00' },
      ],
    });
    fixture.detectChanges();

    const element = fixture.nativeElement as HTMLElement;
    const texte = element.textContent ?? '';
    expect(element.querySelectorAll('[data-action-rapide]')).toHaveLength(3);
    expect(element.querySelectorAll('svg.gst-graphique')).toHaveLength(1);
    expect(element.querySelectorAll('.gst-camembert')).toHaveLength(1);
    expect(texte).toContain('Ventes des 7 derniers jours');
    expect(texte).toContain('Stock par dépôt');
    expect(texte).toContain('8 450 000 FCFA');
    expect(texte).toContain('À faire maintenant');
  });

  it('affiche une seule tâche d’administration à la fois, avec des données lues au serveur', () => {
    const fixture = TestBed.createComponent(Administration);
    fixture.detectChanges();
    const element = fixture.nativeElement as HTMLElement;
    const admin = fixture.componentInstance;

    http.expectNone('/api/v1/admin/users');
    http.expectNone('/api/v1/admin/parameters');
    expect(element.textContent).toContain('Que souhaitez-vous faire ?');

    element.querySelector<HTMLButtonElement>('[data-action="comptes"]')!.click();
    fixture.detectChanges();
    http.expectOne('/api/v1/admin/users').flush([
      { id: 'u1', identifiant: 'admin', nomComplet: 'Administrateur', actif: true, roles: ['ADMINISTRATEUR'] },
    ]);
    http.expectOne('/api/v1/admin/roles').flush([
      { id: 'r1', nom: 'ADMINISTRATEUR', predefini: true, permissions: ['UTILISATEUR_GERER'] },
      { id: 'r2', nom: 'VENDEUR', predefini: true, permissions: ['VENTE_CREER'] },
    ]);
    http.expectOne('/api/v1/admin/permissions').flush([
      { code: 'UTILISATEUR_GERER', description: 'Gerer les utilisateurs' },
    ]);
    http.expectOne('/api/v1/admin/depots').flush([
      { id: 'd1', code: 'PRINCIPAL', nom: 'Dépôt principal', actif: true },
    ]);
    http.expectOne('/api/v1/admin/caisses').flush([
      { id: 'c1', code: 'CENTRALE', nom: 'Caisse centrale', actif: true },
    ]);
    fixture.detectChanges();
    expect(element.querySelector('[data-panel="comptes"]')).not.toBeNull();
    expect(element.querySelector('[data-panel="parametres"]')).toBeNull();
    expect(element.querySelector('[data-panel="journal"]')).toBeNull();
    expect(element.textContent).toContain('Administrateur');

    admin.nouvelIdentifiant.set('vendeur2');
    admin.nouveauNom.set('Vendeur deux');
    admin.nouveauMotDePasse.set('MotDePasseFort123!');
    admin.nouveauxRoles.set(['r2']);
    admin.nouveauxDepots.set(['d1']);
    admin.nouvellesCaisses.set(['c1']);
    admin.creerUtilisateur();
    const creation = http.expectOne('/api/v1/admin/users');
    expect(creation.request.method).toBe('POST');
    expect(creation.request.body.id).toMatch(/-7[0-9a-f]{3}-[89ab]/);
    expect(creation.request.body).toMatchObject({
      identifiant: 'vendeur2', nomComplet: 'Vendeur deux', roles: ['r2'],
      depots: ['d1'], caisses: ['c1'],
    });
    expect(creation.request.body.motDePasse).toBe('MotDePasseFort123!');
    creation.flush(
      { id: 'u2', identifiant: 'vendeur2', nomComplet: 'Vendeur deux', actif: true, roles: ['VENDEUR'] },
      { status: 201, statusText: 'Created' },
    );
    http.expectOne('/api/v1/admin/users').flush([
      { id: 'u1', identifiant: 'admin', nomComplet: 'Administrateur', actif: true, roles: ['ADMINISTRATEUR'] },
      { id: 'u2', identifiant: 'vendeur2', nomComplet: 'Vendeur deux', actif: true, roles: ['VENDEUR'] },
    ]);
    fixture.detectChanges();
    expect(element.textContent).toContain('Vendeur deux');

    element.querySelector<HTMLButtonElement>('[data-retour]')!.click();
    fixture.detectChanges();
    element.querySelector<HTMLButtonElement>('[data-action="parametres"]')!.click();
    fixture.detectChanges();
    http.expectOne('/api/v1/admin/parameters').flush([
      { id: 'p1', cle: 'VALIDITE_DEVIS_JOURS', valeur: '30', portee: 'ENTREPRISE', aFixer: false, version: 0 },
      { id: 'p2', cle: 'SEUIL_JUSTIFICATIF_DECAISSEMENT', valeur: '0', portee: 'ENTREPRISE', aFixer: true, version: 0 },
    ]);
    fixture.detectChanges();
    expect(element.querySelector('[data-panel="comptes"]')).toBeNull();
    expect(element.querySelectorAll('[data-editeur-parametre]')).toHaveLength(0);
    element.querySelector<HTMLButtonElement>('[data-parametre="p1"]')!.click();
    fixture.detectChanges();
    expect(element.querySelectorAll('[data-editeur-parametre]')).toHaveLength(1);

    admin.valeurParametre.set('31');
    admin.motifParametre.set('Délai validé');
    admin.modifierParametre('p1');
    const modification = http.expectOne('/api/v1/admin/parameters/p1');
    expect(modification.request.method).toBe('PUT');
    expect(modification.request.body).toEqual({ valeur: '31', motif: 'Délai validé' });
    modification.flush({ id: 'p1', cle: 'VALIDITE_DEVIS_JOURS', valeur: '31', version: 1 });
    http.expectOne('/api/v1/admin/parameters').flush([
      { id: 'p1', cle: 'VALIDITE_DEVIS_JOURS', valeur: '31', portee: 'ENTREPRISE', aFixer: false, version: 1 },
      { id: 'p2', cle: 'SEUIL_JUSTIFICATIF_DECAISSEMENT', valeur: '0', portee: 'ENTREPRISE', aFixer: true, version: 0 },
    ]);
    fixture.detectChanges();
    expect(element.textContent).toContain('31');

    element.querySelector<HTMLButtonElement>('[data-retour]')!.click();
    fixture.detectChanges();
    element.querySelector<HTMLButtonElement>('[data-action="journal"]')!.click();
    fixture.detectChanges();
    http.expectOne('/api/v1/admin/audit-log').flush([
      { id: 'a1', action: 'VALIDATION_VENTE', typeObjet: 'VENTE', date: '2026-11-28T10:00:00Z', acteur: 'admin' },
    ]);
    fixture.detectChanges();
    expect(element.querySelector('[data-panel="journal"]')).not.toBeNull();
    expect(element.textContent).toContain('VALIDATION_VENTE');

    element.querySelector<HTMLButtonElement>('[data-retour]')!.click();
    fixture.detectChanges();
    element.querySelector<HTMLButtonElement>('[data-action="sauvegardes"]')!.click();
    fixture.detectChanges();
    http.expectOne('/api/v1/admin/backups').flush([]);
    fixture.detectChanges();
    expect(element.querySelector('[data-panel="sauvegardes"]')).not.toBeNull();
    expect(element.querySelector('[data-panel="journal"]')).toBeNull();
  });
});
