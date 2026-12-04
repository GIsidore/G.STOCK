import { ChangeDetectionStrategy, Component, computed, input } from '@angular/core';

type Ton = 'neutre' | 'info' | 'succes' | 'avertissement' | 'erreur';

const STATUTS: Readonly<Record<string, { libelle: string; ton: Ton }>> = {
  BROUILLON: { libelle: 'Brouillon', ton: 'neutre' },
  VALIDEE: { libelle: 'Validée', ton: 'succes' },
  VALIDE: { libelle: 'Validé', ton: 'succes' },
  EXECUTE: { libelle: 'Exécuté', ton: 'succes' },
  REALISE: { libelle: 'Réalisé', ton: 'succes' },
  CLOTUREE: { libelle: 'Clôturée', ton: 'succes' },
  SOLDEE: { libelle: 'Soldée', ton: 'succes' },
  PAYEE: { libelle: 'Payée', ton: 'succes' },
  ACCEPTEE: { libelle: 'Acceptée', ton: 'succes' },
  TRAITEE: { libelle: 'Traitée', ton: 'succes' },
  ANNULEE: { libelle: 'Annulée', ton: 'erreur' },
  REJETEE: { libelle: 'Rejetée', ton: 'erreur' },
  ECHOUEE: { libelle: 'Échouée', ton: 'erreur' },
  ECHUE: { libelle: 'Échue', ton: 'erreur' },
  ERREUR: { libelle: 'Erreur', ton: 'erreur' },
  A_VERIFIER: { libelle: 'À vérifier', ton: 'avertissement' },
  EN_ATTENTE: { libelle: 'En attente', ton: 'avertissement' },
  A_TRAITER: { libelle: 'À traiter', ton: 'avertissement' },
  PARTIELLE: { libelle: 'Partielle', ton: 'avertissement' },
  DUE: { libelle: 'Due', ton: 'avertissement' },
  DUPLICATA: { libelle: 'Duplicata', ton: 'avertissement' },
  SIMULE: { libelle: 'Simulé', ton: 'info' },
  OUVERTE: { libelle: 'Ouverte', ton: 'info' },
  EN_COURS: { libelle: 'En cours', ton: 'info' },
};

/** Statut métier traduit et coloré : la couleur ne remplace jamais le libellé écrit. */
@Component({
  selector: 'app-badge',
  template: `<span [class]="classes()">{{ libelle() }}</span>`,
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class Badge {
  readonly statut = input.required<string>();

  readonly libelle = computed(() => STATUTS[this.statut()]?.libelle ?? this.statut());
  readonly classes = computed(() => `gst-badge gst-badge--${STATUTS[this.statut()]?.ton ?? 'neutre'}`);
}
