import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { Achats } from './achats/achats';
import { Caisse } from './caisse/caisse';
import { Paiements } from './paiements/paiements';
import { Rapports } from './rapports/rapports';
import { Retours } from './retours/retours';

describe('Écrans métier (tranche interface 2)', () => {
  let http: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [provideHttpClient(), provideHttpClientTesting()],
    });
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => http.verify());

  it('Achats crée un achat, une réception puis valide avec une clé stable', () => {
    const fixture = TestBed.createComponent(Achats);
    fixture.detectChanges();
    http.expectOne('/api/v1/suppliers').flush([
      { id: 'f1', code: 'F1', nom: 'Fournisseur', actif: true },
    ]);
    http.expectOne('/api/v1/products').flush([
      { id: 'p1', code: 'P1', nom: 'Produit', type: 'STOCKABLE', prixStandard: 10000, actif: true },
    ]);
    http.expectOne('/api/v1/depots').flush([{ id: 'd1', code: 'D1', nom: 'Dépôt', actif: true }]);
    http.expectOne('/api/v1/payment-methods').flush([
      { code: 'ESPECES', libelle: 'Espèces', especes: true, referenceObligatoire: false, actif: true },
    ]);
    http.expectOne('/api/v1/purchases').flush([]);

    const achats = fixture.componentInstance;
    achats.fournisseurId.set('f1');
    achats.produitId.set('p1');
    achats.depotId.set('d1');
    achats.creerAchat();
    const creation = http.expectOne('/api/v1/purchases');
    expect(creation.request.body.id).toMatch(/-7[0-9a-f]{3}-[89ab]/);
    expect(creation.request.body.nomFournisseur).toBe('Fournisseur');
    creation.flush({ id: 'a1', statut: 'BROUILLON', total: '10000' }, { status: 201, statusText: 'Created' });
    http.expectOne('/api/v1/purchases').flush([]);
    http.expectOne('/api/v1/purchases/a1/lines').flush([
      { id: 'la1', produitId: 'p1', quantiteCommandee: '1.000', quantiteRecue: '0.000', prixUnitaire: '10000.00' },
    ]);
    fixture.detectChanges();
    expect((fixture.nativeElement as HTMLElement).textContent).toContain('a1');

    achats.ligneAchatId.set('la1');
    achats.creerReception();
    const reception = http.expectOne('/api/v1/purchases/a1/receptions');
    expect(reception.request.body.lignes[0].ligneAchatId).toBe('la1');
    reception.flush({ id: 'r1', achatId: 'a1', statut: 'BROUILLON', coutTotal: '10000.00' }, { status: 201, statusText: 'Created' });

    achats.validerReception();
    const validation = http.expectOne('/api/v1/receptions/r1/validate');
    const cle = validation.request.headers.get('Idempotency-Key');
    expect(cle).toBeTruthy();
    validation.flush({ code: 'RESEAU', message: 'Réponse perdue' }, { status: 503, statusText: 'Service Unavailable' });
    achats.validerReception();
    const renvoi = http.expectOne('/api/v1/receptions/r1/validate');
    expect(renvoi.request.headers.get('Idempotency-Key')).toBe(cle);
    renvoi.flush({ id: 'r1', achatId: 'a1', statut: 'VALIDEE', coutTotal: '10000.00' });
    http.expectOne('/api/v1/purchases').flush([]);
    fixture.detectChanges();
    expect((fixture.nativeElement as HTMLElement).textContent).toContain('VALIDEE');
  });

  it('Paiements affecte un encaissement à la vente sélectionnée sans inventer le client', () => {
    const fixture = TestBed.createComponent(Paiements);
    fixture.detectChanges();
    http.expectOne('/api/v1/sales').flush([
      { id: 'v1', clientId: 'c1', numero: 'VTE-1', statut: 'VALIDEE', modeReglement: 'CREDIT', total: 15000, creeLe: '2026-11-28T00:00:00Z' },
    ]);
    http.expectOne('/api/v1/payment-methods').flush([
      { code: 'ESPECES', libelle: 'Espèces', especes: true, referenceObligatoire: false, actif: true },
    ]);

    const paiements = fixture.componentInstance;
    paiements.venteId.set('v1');
    paiements.modePaiementCode.set('ESPECES');
    paiements.montantRecu.set('15000');
    paiements.enregistrer();
    const requete = http.expectOne('/api/v1/payments');
    expect(requete.request.body.clientId).toBe('c1');
    expect(requete.request.body.venteId).toBe('v1');
    expect(requete.request.body.id).toMatch(/-7[0-9a-f]{3}-[89ab]/);
    requete.flush({
      id: 'pay1', modePaiementCode: 'ESPECES', statutVerification: 'A_VERIFIER',
      montantRecu: '15000', montantImpute: '15000', montantRendu: '0', montantAvance: '0',
    }, { status: 201, statusText: 'Created' });
    fixture.detectChanges();
    expect((fixture.nativeElement as HTMLElement).textContent).toContain('15000');
  });

  it('Retours lit les lignes facturées puis envoie la décision avec une clé stable', () => {
    const fixture = TestBed.createComponent(Retours);
    fixture.detectChanges();
    http.expectOne('/api/v1/sales').flush([
      { id: 'v1', clientId: 'c1', numero: 'VTE-1', statut: 'VALIDEE', modeReglement: 'COMPTANT', total: 15000, creeLe: '2026-11-28T00:00:00Z' },
    ]);

    const retours = fixture.componentInstance;
    retours.choisirVente('v1');
    http.expectOne('/api/v1/sales/v1/lines').flush([
      { id: 'lv1', produitId: 'p1', depotId: 'd1', quantiteBase: '1.000', net: '15000.00', quantiteLivree: '1.000' },
    ]);
    retours.quantite('lv1', '1');
    retours.decision.set('REMISE_EN_VENTE');
    retours.enregistrer();
    const creation = http.expectOne('/api/v1/returns');
    expect(creation.request.body.lignes).toEqual({ lv1: '1' });
    expect(creation.request.headers.get('Idempotency-Key')).toBeTruthy();
    const cle = creation.request.headers.get('Idempotency-Key');
    creation.flush({ code: 'RESEAU', message: 'Réponse perdue' }, { status: 503, statusText: 'Service Unavailable' });
    retours.enregistrer();
    const renvoi = http.expectOne('/api/v1/returns');
    expect(renvoi.request.headers.get('Idempotency-Key')).toBe(cle);
    renvoi.flush({
      id: 'ret1', numero: 'RET-1', venteId: 'v1', valeur: '15000.00', reductionCreance: '15000.00',
      creditId: 'cr1', creditMontant: '15000.00', avoirNumero: 'AVR-1',
    }, { status: 201, statusText: 'Created' });
    fixture.detectChanges();
    expect((fixture.nativeElement as HTMLElement).textContent).toContain('AVR-1');
  });

  it('Caisse clôture la session ouverte avec le motif d’écart', () => {
    const fixture = TestBed.createComponent(Caisse);
    fixture.detectChanges();
    http.expectOne('/api/v1/cash-sessions/active').flush([
      { id: 's1', caisseId: 'ca1', fondInitial: '50000.00', ouverteLe: '2026-11-28T00:00:00Z' },
    ]);

    const caisse = fixture.componentInstance;
    caisse.sessionId.set('s1');
    caisse.montantCompte.set(50000);
    caisse.motifEcart.set('Aucun écart');
    caisse.cloturer();
    const requete = http.expectOne('/api/v1/cash-sessions/close');
    expect(requete.request.body).toEqual({ sessionId: 's1', montantCompte: 50000, motifEcart: 'Aucun écart' });
    requete.flush({ sessionId: 's1', statut: 'CLOTUREE', ecart: '0.00', sauvegardeDeclenchee: 'OUI' });
    fixture.detectChanges();
    expect((fixture.nativeElement as HTMLElement).textContent).toContain('sauvegarde');
  });

  it('Rapports exporte en texte puis simule avant de confirmer un import', () => {
    const fixture = TestBed.createComponent(Rapports);
    fixture.detectChanges();

    const rapports = fixture.componentInstance;
    rapports.exporter();
    const exportRequete = http.expectOne(
      (r) => r.urlWithParams === '/api/v1/reports/ventes/export?format=csv',
    );
    exportRequete.flush('numero;date;client;depot;total\nVTE-1;...');
    expect(rapports.csv()).toContain('numero;date;client;depot;total');

    rapports.typeDonnees.set('PRODUIT');
    rapports.nomFichier.set('produits.csv');
    rapports.contenu.set('code;nom;prix\nP9;Cahier;1500');
    rapports.preparer();
    const preparation = http.expectOne('/api/v1/imports');
    expect(preparation.request.body.typeDonnees).toBe('PRODUIT');
    preparation.flush({ id: 'i1', typeDonnees: 'PRODUIT', statut: 'PREPARE', valides: 0, erreurs: 0, conflits: 0 }, { status: 201, statusText: 'Created' });

    rapports.simuler();
    http.expectOne('/api/v1/imports/i1/simulate').flush({
      id: 'i1', typeDonnees: 'PRODUIT', statut: 'SIMULE', valides: 1, erreurs: 0, conflits: 0,
      lignes: [{ numero: 2, statut: 'VALIDE', message: 'Ligne valide.' }],
    });
    fixture.detectChanges();
    expect((fixture.nativeElement as HTMLElement).textContent).toContain('Ligne valide.');

    rapports.confirmer();
    http.expectOne('/api/v1/imports/i1/confirm').flush({ id: 'i1', statut: 'EXECUTE', importes: 1, ignores: 0 });
    fixture.detectChanges();
    expect((fixture.nativeElement as HTMLElement).textContent).toContain('1');
  });
});
