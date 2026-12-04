import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { Catalogue } from './catalogue/catalogue';
import { Notifications } from './notifications/notifications';
import { StockEcran } from './stock/stock';
import { Ventes } from './ventes/ventes';

describe('Écrans métier (tranche interface 1)', () => {
  let http: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [provideHttpClient(), provideHttpClientTesting()],
    });
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => http.verify());

  it('Catalogue affiche les produits renvoyés par le backend et filtre en français', () => {
    const fixture = TestBed.createComponent(Catalogue);
    fixture.detectChanges();
    http.expectOne('/api/v1/products').flush([
      {
        id: '1',
        code: 'P-1',
        nom: 'Cahier A4',
        type: 'STOCKABLE',
        prixStandard: 1500,
        actif: true,
      },
      {
        id: '2',
        code: 'P-2',
        nom: 'Stylo bleu',
        type: 'STOCKABLE',
        prixStandard: 500,
        actif: true,
      },
    ]);
    fixture.detectChanges();
    const texte = (fixture.nativeElement as HTMLElement).textContent ?? '';
    expect(texte).toContain('Cahier A4');
    expect(texte).toMatch(/1[\u202f\u00a0 ]500 FCFA/);

    fixture.componentInstance.recherche.set('stylo');
    fixture.detectChanges();
    expect((fixture.nativeElement as HTMLElement).textContent).not.toContain('Cahier A4');
  });

  it('Stock n’affiche un disponible que sur réponse du serveur', () => {
    const fixture = TestBed.createComponent(StockEcran);
    fixture.detectChanges();
    http.expectOne('/api/v1/products').flush([]);
    http.expectOne('/api/v1/depots').flush([{ id: 'd1', code: 'P', nom: 'Principal', actif: true }]);
    fixture.detectChanges();
    expect((fixture.nativeElement as HTMLElement).textContent).toContain('Consulter le stock');

    fixture.componentInstance.produitId.set('p1');
    fixture.componentInstance.depotId.set('d1');
    fixture.componentInstance.consulter();
    http.expectOne('/api/v1/stock?produitId=p1&depotId=d1').flush({
      produitId: 'p1',
      depotId: 'd1',
      quantitePhysique: '3.000',
      quantiteReservee: '1.000',
      quantiteEnControle: '0.000',
      quantiteBloquee: '0.000',
      quantiteDisponible: '2.000',
      cump: '1000.0000',
      valeurStock: '3000.00',
    });
    fixture.detectChanges();
    expect((fixture.nativeElement as HTMLElement).textContent).toContain('2.000');
  });

  it('Ventes crée un brouillon avec un UUID v7 puis valide avec la même clé d’idempotence', () => {
    const fixture = TestBed.createComponent(Ventes);
    fixture.detectChanges();
    http.expectOne('/api/v1/clients').flush([{ id: 'c1', code: 'C1', nom: 'Client', plafondCredit: null }]);
    http.expectOne('/api/v1/products').flush([
      { id: 'p1', code: 'P1', nom: 'Produit', type: 'STOCKABLE', prixStandard: 15000, actif: true },
    ]);
    http.expectOne('/api/v1/depots').flush([{ id: 'd1', code: 'D1', nom: 'Dépôt', actif: true }]);
    http.expectOne('/api/v1/sales').flush([]);

    const composant = fixture.componentInstance;
    composant.clientId.set('c1');
    composant.choisirProduit('p1');
    composant.depotId.set('d1');
    composant.creer();
    const creation = http.expectOne('/api/v1/sales');
    const corps = creation.request.body;
    expect(corps.id).toMatch(/-7[0-9a-f]{3}-[89ab]/);
    expect(corps.lignes[0].prixUnitaire).toBe('15000');
    creation.flush({ id: 'v1', statut: 'BROUILLON', total: '15000', remiseTotale: '0' }, { status: 201, statusText: 'Created' });
    http.expectOne('/api/v1/sales').flush([]);
    fixture.detectChanges();

    composant.valider();
    const validation = http.expectOne('/api/v1/sales/v1/validate');
    const cle = validation.request.headers.get('Idempotency-Key');
    expect(cle).toBeTruthy();
    // Une réponse perdue puis renvoyée doit réutiliser la même clé (RG-GEN-006).
    validation.flush({ code: 'RESEAU', message: 'Réponse perdue' }, { status: 503, statusText: 'Service Unavailable' });
    composant.valider();
    const renvoi = http.expectOne('/api/v1/sales/v1/validate');
    expect(renvoi.request.headers.get('Idempotency-Key')).toBe(cle);
    renvoi.flush({ id: 'v1', numero: 'VTE-1', statut: 'VALIDEE', factureNumero: 'FAC-1', total: '15000' });
    http.expectOne('/api/v1/sales').flush([]);
    fixture.detectChanges();
    expect((fixture.nativeElement as HTMLElement).textContent).toContain('VTE-1');
  });

  it('Alertes distingue la lecture du traitement motivé', () => {
    const fixture = TestBed.createComponent(Notifications);
    fixture.detectChanges();
    http.expectOne('/api/v1/notifications').flush([
      {
        id: 'n1',
        type: 'VENTE_SANS_PAIEMENT',
        priorite: 'HAUTE',
        typeObjetLie: null,
        idObjetLie: null,
        creeLe: '2026-11-28T00:00:00Z',
        luLe: null,
        traiteeLe: null,
        motifCloture: null,
      },
    ]);
    fixture.detectChanges();
    let texte = (fixture.nativeElement as HTMLElement).textContent ?? '';
    expect(texte).toContain('Vente sans paiement');

    fixture.componentInstance.motif.set('Paiement reçu');
    fixture.componentInstance.traiter(fixture.componentInstance.alertes()[0]);
    const traitement = http.expectOne('/api/v1/notifications/n1/traiter');
    expect(traitement.request.body).toEqual({ motif: 'Paiement reçu' });
    traitement.flush({ id: 'n1', type: 'VENTE_SANS_PAIEMENT' });
    http.expectOne('/api/v1/notifications').flush([]);
    fixture.detectChanges();
    texte = (fixture.nativeElement as HTMLElement).textContent ?? '';
    expect(texte).toContain('Aucune alerte en cours');
  });
});
