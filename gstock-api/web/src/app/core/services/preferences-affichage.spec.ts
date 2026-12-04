import { TestBed } from '@angular/core/testing';
import { PreferencesAffichage } from './preferences-affichage';

describe('Préférences d’affichage', () => {
  beforeEach(() => {
    sessionStorage.clear();
    document.documentElement.classList.remove('contraste-renforce', 'texte-agrandi');
    TestBed.configureTestingModule({});
  });

  afterEach(() => {
    document.documentElement.classList.remove('contraste-renforce', 'texte-agrandi');
    sessionStorage.clear();
  });

  it('active un contraste renforcé persistant pour la session', () => {
    const preferences = TestBed.inject(PreferencesAffichage);
    expect(preferences.contrasteRenforce()).toBe(false);
    preferences.basculerContraste();
    expect(preferences.contrasteRenforce()).toBe(true);
    expect(document.documentElement.classList.contains('contraste-renforce')).toBe(true);
    expect(sessionStorage.getItem('gstock.contraste')).toBe('oui');
    preferences.basculerContraste();
    expect(document.documentElement.classList.contains('contraste-renforce')).toBe(false);
  });

  it('active un texte agrandi sans jamais changer les données métier', () => {
    const preferences = TestBed.inject(PreferencesAffichage);
    preferences.basculerTexte();
    expect(preferences.texteAgrandi()).toBe(true);
    expect(document.documentElement.classList.contains('texte-agrandi')).toBe(true);
    expect(sessionStorage.getItem('gstock.texte')).toBe('oui');
  });
});
