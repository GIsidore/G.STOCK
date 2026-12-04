import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { Annulations } from './annulations/annulations';
import { Credits } from './credits/credits';
import { Documents } from './documents/documents';
import { Livraisons } from './livraisons/livraisons';
import { Remboursements } from './remboursements/remboursements';

describe('Écrans métier (tranche interface 3)', () => {
  let http: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [provideHttpClient(), provideHttpClientTesting()],
    });
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => http.verify());

  it('Crédit affiche exposition et échéancier lus au serveur', () => {
    const fixture = TestBed.createComponent(Credits);
    fixture.detectChanges();
    http.expectOne('/api/v1/clients').flush([
      { id: 'c1', code: 'C1', nom: 'Client', plafondCredit: 500000 },
    ]);
    http.expectOne('/api/v1/sales').flush([
      { id: 'v1', clientId: 'c1', numero: 'VTE-1', statut: 'VALIDEE', modeReglement: 'CREDIT', total: 150000, creeLe: '2026-11-28T00:00:00Z' },
    ]);

    const credits = fixture.componentInstance;
    credits.choisirClient('c1');
    http.expectOne('/api/v1/clients/c1/exposition').flush({
      clientId: 'c1', exposition: '120000.00', plafond: '500000.00', avances: '0.00',
    });

    credits.choisirVente('v1');
    http.expectOne('/api/v1/sales/v1/installments').flush([
      { id: 't1', rang: 1, dateEcheance: '2026-12-28', montant: '75000.00', montantAjuste: '75000.00', montantPaye: '75000.00', restant: '0.00', statut: 'SOLDEE' },
      { id: 't2', rang: 2, dateEcheance: '2027-01-28', montant: '75000.00', montantAjuste: '75000.00', montantPaye: '0.00', restant: '75000.00', statut: 'DUE' },
    ]);
    fixture.detectChanges();
    const texte = (fixture.nativeElement as HTMLElement).textContent ?? '';
    expect(texte).toContain('120000.00');
    expect(texte).toContain('Soldée');
    expect(texte).toContain('Due');
  });

  it('Livraisons enregistre avec une clé stable puis imprime le bon', () => {
    const fixture = TestBed.createComponent(Livraisons);
    fixture.detectChanges();
    http.expectOne('/api/v1/sales').flush([
      { id: 'v1', clientId: 'c1', numero: 'VTE-1', statut: 'VALIDEE', modeReglement: 'COMPTANT', total: 15000, creeLe: '2026-11-28T00:00:00Z' },
    ]);

    const livraisons = fixture.componentInstance;
    livraisons.choisirVente('v1');
    http.expectOne('/api/v1/sales/v1/lines').flush([
      { id: 'lv1', produitId: 'p1', depotId: 'd1', quantiteBase: '2.000', net: '15000.00', quantiteLivree: '0.000' },
    ]);
    livraisons.quantite('lv1', '2');
    livraisons.livrer();
    const creation = http.expectOne('/api/v1/deliveries');
    expect(creation.request.body.id).toMatch(/-7[0-9a-f]{3}-[89ab]/);
    expect(creation.request.body.venteId).toBe('v1');
    expect(creation.request.body.lignes).toEqual({ lv1: '2' });
    const cle = creation.request.headers.get('Idempotency-Key');
    expect(cle).toBeTruthy();
    creation.flush({ code: 'RESEAU', message: 'Réponse perdue' }, { status: 503, statusText: 'Service Unavailable' });
    livraisons.livrer();
    const renvoi = http.expectOne('/api/v1/deliveries');
    expect(renvoi.request.headers.get('Idempotency-Key')).toBe(cle);
    renvoi.flush({ id: 'l1', numero: 'LIV-1', venteId: 'v1', quantitesLivrees: { lv1: '2.000' } }, { status: 201, statusText: 'Created' });
    fixture.detectChanges();
    expect((fixture.nativeElement as HTMLElement).textContent).toContain('LIV-1');

    livraisons.imprimer();
    http.expectOne('/api/v1/deliveries/LIV-1/print').flush({
      id: 'l1', numero: 'LIV-1', type: 'LIVRAISON', duplicata: false,
      mention: 'Document de gestion, non fiscal.',
    });
    fixture.detectChanges();
    expect((fixture.nativeElement as HTMLElement).textContent).toContain('Document de gestion, non fiscal.');
  });

  it('Annulations exigent un motif et une autorisation, puis affichent l’avoir', () => {
    const fixture = TestBed.createComponent(Annulations);
    fixture.detectChanges();
    http.expectOne('/api/v1/sales').flush([
      { id: 'v1', clientId: 'c1', numero: 'VTE-1', statut: 'VALIDEE', modeReglement: 'COMPTANT', total: 15000, creeLe: '2026-11-28T00:00:00Z' },
    ]);

    const annulations = fixture.componentInstance;
    annulations.choisirVente('v1');
    annulations.annuler();
    expect(annulations.erreur()).toBeTruthy();
    http.expectNone('/api/v1/sales/v1/cancel');

    annulations.motif.set('Erreur de saisie');
    annulations.approbateurId.set('u2');
    annulations.motifAutorisation.set('Responsable de rayon');
    annulations.annuler();
    const annulation = http.expectOne('/api/v1/sales/v1/cancel');
    expect(annulation.request.body.motif).toBe('Erreur de saisie');
    expect(annulation.request.headers.get('Idempotency-Key')).toBeTruthy();
    annulation.flush({ venteId: 'v1', annulationId: 'an1', statut: 'ANNULEE', montantRembourse: '15000.00', avoirNumero: 'AVR-1' });
    fixture.detectChanges();
    expect((fixture.nativeElement as HTMLElement).textContent).toContain('AVR-1');

    annulations.motifCloture.set('Reste non livré');
    annulations.cloturer();
    const cloture = http.expectOne('/api/v1/sales/v1/close-remainder');
    expect(cloture.request.body.motif).toBe('Reste non livré');
    expect(cloture.request.headers.get('Idempotency-Key')).toBeTruthy();
    cloture.flush({ id: 'cl1', venteId: 'v1', quantiteCloturee: '1.000', reductionCreance: '10000.00', avoirNumero: 'AVR-2' }, { status: 201, statusText: 'Created' });
    fixture.detectChanges();
    expect((fixture.nativeElement as HTMLElement).textContent).toContain('AVR-2');
  });

  it('Remboursements consomme un crédit client identifié et non une caisse devinée', () => {
    const fixture = TestBed.createComponent(Remboursements);
    fixture.detectChanges();
    http.expectOne('/api/v1/clients').flush([{ id: 'c1', code: 'C1', nom: 'Client', plafondCredit: 500000 }]);
    http.expectOne('/api/v1/payment-methods').flush([
      { code: 'ESPECES', libelle: 'Espèces', especes: true, referenceObligatoire: false, actif: true },
    ]);
    http.expectOne('/api/v1/cash-sessions/active').flush([
      { id: 's1', caisseId: 'ca1', fondInitial: '50000.00', ouverteLe: '2026-11-28T00:00:00Z' },
    ]);

    const remboursements = fixture.componentInstance;
    remboursements.clientId.set('c1');
    remboursements.modePaiementCode.set('ESPECES');
    remboursements.montant.set('5000');
    remboursements.motif.set('Crédit client');
    remboursements.sessionCaisseId.set('s1');
    remboursements.rembourser();
    const requete = http.expectOne('/api/v1/refunds');
    expect(requete.request.body.clientId).toBe('c1');
    expect(requete.request.body.sessionCaisseId).toBe('s1');
    expect(requete.request.body.id).toMatch(/-7[0-9a-f]{3}-[89ab]/);
    expect(requete.request.headers.get('Idempotency-Key')).toBeTruthy();
    requete.flush({ id: 'rem1', clientId: 'c1', creditId: 'cr1', montant: '5000.00', statut: 'REALISE' }, { status: 201, statusText: 'Created' });
    fixture.detectChanges();
    expect((fixture.nativeElement as HTMLElement).textContent).toContain('Réalisé');
  });

  it('Documents imprime une facture et signale le duplicata', () => {
    const fixture = TestBed.createComponent(Documents);
    fixture.detectChanges();
    const documents = fixture.componentInstance;
    documents.type.set('FACTURE');
    documents.numero.set('FAC-1');
    documents.imprimer();
    http.expectOne('/api/v1/invoices/FAC-1/print').flush({
      numero: 'FAC-1', type: 'FACTURE', nomClient: 'Client', total: '15000.00',
      duplicata: true, mention: 'Document de gestion, non fiscal.',
    });
    fixture.detectChanges();
    const texte = (fixture.nativeElement as HTMLElement).textContent ?? '';
    expect(texte).toContain('Duplicata');
    expect(texte).toContain('Document de gestion, non fiscal.');
  });
});
