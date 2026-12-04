import { Injectable, signal } from '@angular/core';

/**
 * Confort de lecture : contraste renforcé et texte agrandi. Ces préférences ne touchent jamais
 * aux données ni aux droits : elles changent uniquement la présentation, pour la session courante.
 */
@Injectable({ providedIn: 'root' })
export class PreferencesAffichage {
  readonly contrasteRenforce = signal(false);
  readonly texteAgrandi = signal(false);

  constructor() {
    if (typeof sessionStorage === 'undefined' || typeof document === 'undefined') return;
    this.contrasteRenforce.set(sessionStorage.getItem('gstock.contraste') === 'oui');
    this.texteAgrandi.set(sessionStorage.getItem('gstock.texte') === 'oui');
    this.appliquer();
  }

  basculerContraste(): void {
    this.contrasteRenforce.update((valeur) => !valeur);
    this.persister('gstock.contraste', this.contrasteRenforce());
    this.appliquer();
  }

  basculerTexte(): void {
    this.texteAgrandi.update((valeur) => !valeur);
    this.persister('gstock.texte', this.texteAgrandi());
    this.appliquer();
  }

  private persister(cle: string, valeur: boolean): void {
    if (typeof sessionStorage === 'undefined') return;
    sessionStorage.setItem(cle, valeur ? 'oui' : 'non');
  }

  private appliquer(): void {
    if (typeof document === 'undefined') return;
    const racine = document.documentElement;
    racine.classList.toggle('contraste-renforce', this.contrasteRenforce());
    racine.classList.toggle('texte-agrandi', this.texteAgrandi());
  }
}
