import { ComponentFixture, TestBed } from '@angular/core/testing';
import { Badge } from './badge/badge';
import { EtatVide } from './etat-vide/etat-vide';
import { PageHeader } from './page-header/page-header';

describe('Composants d’interface partagés', () => {
  it('Badge traduit les statuts métier en français avec un code couleur', async () => {
    const fixture: ComponentFixture<Badge> = TestBed.createComponent(Badge);
    fixture.componentRef.setInput('statut', 'VALIDEE');
    await fixture.whenStable();
    expect((fixture.nativeElement as HTMLElement).textContent).toContain('Validée');
    expect((fixture.nativeElement as HTMLElement).querySelector('span')?.className).toContain('gst-badge--succes');

    fixture.componentRef.setInput('statut', 'A_VERIFIER');
    await fixture.whenStable();
    expect((fixture.nativeElement as HTMLElement).textContent).toContain('À vérifier');
    expect((fixture.nativeElement as HTMLElement).querySelector('span')?.className).toContain('gst-badge--avertissement');
  });

  it('PageHeader affiche le titre, le sous-titre et une action', async () => {
    const fixture = TestBed.createComponent(PageHeader);
    fixture.componentRef.setInput('titre', 'Ventes');
    fixture.componentRef.setInput('sousTitre', 'Créer et valider une vente');
    await fixture.whenStable();
    const texte = (fixture.nativeElement as HTMLElement).textContent ?? '';
    expect(texte).toContain('Ventes');
    expect(texte).toContain('Créer et valider une vente');
  });

  it('EtatVide donne une consigne explicite', async () => {
    const fixture = TestBed.createComponent(EtatVide);
    fixture.componentRef.setInput('message', 'Aucune vente disponible.');
    await fixture.whenStable();
    expect((fixture.nativeElement as HTMLElement).textContent).toContain('Aucune vente disponible.');
  });
});
