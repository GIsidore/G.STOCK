import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { Achats } from './achats/achats';
import { Catalogue } from './catalogue/catalogue';
import { Ventes } from './ventes/ventes';

describe('Création des référentiels depuis les écrans', () => {
  let http: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [provideHttpClient(), provideHttpClientTesting()],
    });
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => http.verify());

  it('Catalogue crée un produit avec les références lues au serveur puis l’affiche', () => {
    const fixture = TestBed.createComponent(Catalogue);
    fixture.detectChanges();
    http.expectOne('/api/v1/products').flush([]);

    const catalogue = fixture.componentInstance;
    catalogue.ouvrirCreation();
    http.expectOne('/api/v1/product-categories').flush([{ id: 'cat1', nom: 'GENERAL' }]);
    http.expectOne('/api/v1/measurement-units').flush([
      { id: 'un1', code: 'PIECE', libelle: 'Pièce', precisionDecimales: 0 },
    ]);

    catalogue.nouveauCode.set('P-9');
    catalogue.nouveauNom.set('Cahier interface');
    catalogue.nouveauPrix.set('2500');
    catalogue.creerProduit();

    const creation = http.expectOne('/api/v1/products');
    expect(creation.request.method).toBe('POST');
    expect(creation.request.body.id).toMatch(/-7[0-9a-f]{3}-[89ab]/);
    expect(creation.request.body).toMatchObject({
      code: 'P-9', nom: 'Cahier interface', type: 'STOCKABLE',
      prixStandard: '2500', categorieId: 'cat1', uniteId: 'un1',
    });
    creation.flush(
      { id: 'p9', code: 'P-9', nom: 'Cahier interface', type: 'STOCKABLE', prixStandard: '2500.00', actif: true },
      { status: 201, statusText: 'Created' },
    );
    http.expectOne('/api/v1/products').flush([
      { id: 'p9', code: 'P-9', nom: 'Cahier interface', type: 'STOCKABLE', prixStandard: 2500, actif: true },
    ]);
    fixture.detectChanges();
    expect((fixture.nativeElement as HTMLElement).textContent).toContain('Cahier interface');
    expect(catalogue.creationOuverte()).toBe(false);
  });

  it('Achats crée un fournisseur et le sélectionne aussitôt pour l’approvisionnement', () => {
    const fixture = TestBed.createComponent(Achats);
    fixture.detectChanges();
    http.expectOne('/api/v1/suppliers').flush([]);
    http.expectOne('/api/v1/products').flush([]);
    http.expectOne('/api/v1/depots').flush([]);
    http.expectOne('/api/v1/payment-methods').flush([]);
    http.expectOne('/api/v1/purchases').flush([]);

    const achats = fixture.componentInstance;
    achats.nouveauFournisseurCode.set('F-9');
    achats.nouveauFournisseurNom.set('Fournisseur interface');
    achats.nouveauFournisseurTelephone.set('0102030405');
    achats.creerFournisseur();

    const creation = http.expectOne('/api/v1/suppliers');
    expect(creation.request.method).toBe('POST');
    expect(creation.request.body.id).toMatch(/-7[0-9a-f]{3}-[89ab]/);
    expect(creation.request.body).toMatchObject({
      code: 'F-9', nom: 'Fournisseur interface', telephone: '0102030405',
    });
    creation.flush(
      { id: 'f9', code: 'F-9', nom: 'Fournisseur interface', telephone: '0102030405', actif: true },
      { status: 201, statusText: 'Created' },
    );
    http.expectOne('/api/v1/suppliers').flush([
      { id: 'f9', code: 'F-9', nom: 'Fournisseur interface', actif: true },
    ]);
    fixture.detectChanges();
    expect(achats.fournisseurId()).toBe('f9');
    expect((fixture.nativeElement as HTMLElement).textContent).toContain('Fournisseur interface');
  });

  it('Ventes crée un client et le sélectionne aussitôt pour la vente', () => {
    const fixture = TestBed.createComponent(Ventes);
    fixture.detectChanges();
    http.expectOne('/api/v1/clients').flush([]);
    http.expectOne('/api/v1/products').flush([]);
    http.expectOne('/api/v1/depots').flush([]);
    http.expectOne('/api/v1/sales').flush([]);

    const ventes = fixture.componentInstance;
    ventes.ouvrirCreationClient();
    http.expectOne('/api/v1/commercial-categories').flush([{ id: 'cc1', nom: 'Detail' }]);

    ventes.nouveauClientCode.set('C-9');
    ventes.nouveauClientNom.set('Client interface');
    ventes.nouveauClientTelephone.set('0506070809');
    ventes.nouveauClientPlafond.set('500000');
    ventes.creerClient();

    const creation = http.expectOne('/api/v1/clients');
    expect(creation.request.method).toBe('POST');
    expect(creation.request.body.id).toMatch(/-7[0-9a-f]{3}-[89ab]/);
    expect(creation.request.body).toMatchObject({
      code: 'C-9', nom: 'Client interface', telephone: '0506070809',
      plafondCredit: '500000', delaiPaiementJours: 7, categorieCommercialeId: 'cc1',
    });
    creation.flush(
      {
        id: 'c9', code: 'C-9', nom: 'Client interface', telephone: '0506070809',
        plafondCredit: '500000.00', delaiPaiementJours: 7, categorieCommercialeId: 'cc1', actif: true,
      },
      { status: 201, statusText: 'Created' },
    );
    http.expectOne('/api/v1/clients').flush([
      { id: 'c9', code: 'C-9', nom: 'Client interface', plafondCredit: 500000 },
    ]);
    fixture.detectChanges();
    expect(ventes.clientId()).toBe('c9');
    expect((fixture.nativeElement as HTMLElement).textContent).toContain('Client interface');
  });
});
