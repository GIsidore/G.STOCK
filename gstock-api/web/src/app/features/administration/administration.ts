import { ChangeDetectionStrategy, Component, computed, inject, signal, WritableSignal } from '@angular/core';
import { messageMetier } from '../../core/errors/api-error';
import {
  AuditAdmin,
  ParametreAdmin,
  PermissionAdmin,
  ReferentielAdmin,
  RoleAdmin,
  SauvegardeAdmin,
  UtilisateurAdmin,
} from '../../core/models/administration.model';
import { ApiService, uuidv7 } from '../../core/services/api.service';
import { EtatVide } from '../../shared/ui/etat-vide/etat-vide';
import { Icon } from '../../shared/ui/icon/icon';

type Section = 'comptes' | 'parametres' | 'journal' | 'sauvegardes';

interface ActionAdmin {
  id: Section;
  titre: string;
  description: string;
  icone: string;
}

/**
 * Administration guidée : une seule tâche ouverte à la fois. Les données ne sont demandées qu'à
 * l'ouverture de la tâche, et chaque erreur du serveur est affichée telle quelle.
 */
@Component({
  selector: 'app-administration',
  imports: [Icon, EtatVide],
  templateUrl: './administration.html',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class Administration {
  private readonly api = inject(ApiService);
  private readonly sectionsChargees = new Set<Section>();

  readonly actions: readonly ActionAdmin[] = [
    { id: 'comptes', titre: 'Créer ou consulter un compte', description: 'Comptes, rôles, dépôts et caisses.', icone: 'utilisateur' },
    { id: 'parametres', titre: 'Modifier un paramètre', description: 'Recherchez un réglage, puis changez une seule valeur.', icone: 'administration' },
    { id: 'journal', titre: 'Consulter le journal', description: 'Dernières opérations avec acteur et date.', icone: 'rapports' },
    { id: 'sauvegardes', titre: 'Vérifier les sauvegardes', description: 'Fichiers détectés par le serveur.', icone: 'stock' },
  ];

  readonly sectionActive = signal<Section | null>(null);
  readonly titreSection = computed(() => this.actions.find((a) => a.id === this.sectionActive())?.titre ?? '');

  readonly utilisateurs = signal<UtilisateurAdmin[]>([]);
  readonly roles = signal<RoleAdmin[]>([]);
  readonly permissions = signal<PermissionAdmin[]>([]);
  readonly depots = signal<ReferentielAdmin[]>([]);
  readonly caisses = signal<ReferentielAdmin[]>([]);
  readonly parametres = signal<ParametreAdmin[]>([]);
  readonly journal = signal<AuditAdmin[]>([]);
  readonly sauvegardes = signal<SauvegardeAdmin[]>([]);

  readonly erreurUtilisateurs = signal<string | null>(null);
  readonly erreurRoles = signal<string | null>(null);
  readonly erreurPerimetres = signal<string | null>(null);
  readonly erreurParametres = signal<string | null>(null);
  readonly erreurJournal = signal<string | null>(null);
  readonly erreurSauvegardes = signal<string | null>(null);
  readonly erreurFormulaire = signal<string | null>(null);

  readonly nouvelIdentifiant = signal('');
  readonly nouveauNom = signal('');
  readonly nouveauMotDePasse = signal('');
  readonly nouveauxRoles = signal<string[]>([]);
  readonly nouveauxDepots = signal<string[]>([]);
  readonly nouvellesCaisses = signal<string[]>([]);

  readonly rechercheParametre = signal('');
  readonly parametreSelectionneId = signal<string | null>(null);
  readonly parametresFiltres = computed(() => {
    const recherche = this.normaliser(this.rechercheParametre().trim());
    const parametres = this.parametres();
    return recherche
      ? parametres.filter((parametre) => this.normaliser(parametre.cle).includes(recherche))
      : parametres;
  });

  readonly valeurParametre = signal('');
  readonly motifParametre = signal('');

  ouvrir(section: Section): void {
    this.sectionActive.set(section);
    this.erreurFormulaire.set(null);
    if (this.sectionsChargees.has(section)) return;
    this.sectionsChargees.add(section);
    if (section === 'comptes') {
      this.chargerUtilisateurs();
      this.chargerRoles();
      this.chargerPerimetres();
    } else if (section === 'parametres') {
      this.chargerParametres();
    } else if (section === 'journal') {
      this.chargerJournal();
    } else {
      this.chargerSauvegardes();
    }
  }

  retour(): void {
    this.sectionActive.set(null);
    this.erreurFormulaire.set(null);
  }

  chargerUtilisateurs(): void {
    this.api.lire<UtilisateurAdmin[]>('/v1/admin/users').subscribe({
      next: (donnees) => {
        this.utilisateurs.set(donnees);
        this.erreurUtilisateurs.set(null);
      },
      error: (e) => this.erreurUtilisateurs.set(messageMetier(e)),
    });
  }

  chargerRoles(): void {
    this.api.lire<RoleAdmin[]>('/v1/admin/roles').subscribe({
      next: (donnees) => {
        this.roles.set(donnees);
        this.erreurRoles.set(null);
      },
      error: (e) => this.erreurRoles.set(messageMetier(e)),
    });
    this.api.lire<PermissionAdmin[]>('/v1/admin/permissions').subscribe({
      next: (donnees) => {
        this.permissions.set(donnees);
        this.erreurRoles.set(null);
      },
      error: (e) => this.erreurRoles.set(messageMetier(e)),
    });
  }

  chargerPerimetres(): void {
    this.api.lire<ReferentielAdmin[]>('/v1/admin/depots').subscribe({
      next: (donnees) => {
        this.depots.set(donnees);
        this.erreurPerimetres.set(null);
      },
      error: (e) => this.erreurPerimetres.set(messageMetier(e)),
    });
    this.api.lire<ReferentielAdmin[]>('/v1/admin/caisses').subscribe({
      next: (donnees) => {
        this.caisses.set(donnees);
        this.erreurPerimetres.set(null);
      },
      error: (e) => this.erreurPerimetres.set(messageMetier(e)),
    });
  }

  chargerParametres(): void {
    this.api.lire<ParametreAdmin[]>('/v1/admin/parameters').subscribe({
      next: (donnees) => {
        this.parametres.set(donnees);
        this.erreurParametres.set(null);
      },
      error: (e) => this.erreurParametres.set(messageMetier(e)),
    });
  }

  chargerJournal(): void {
    this.api.lire<AuditAdmin[]>('/v1/admin/audit-log').subscribe({
      next: (donnees) => {
        this.journal.set(donnees);
        this.erreurJournal.set(null);
      },
      error: (e) => this.erreurJournal.set(messageMetier(e)),
    });
  }

  chargerSauvegardes(): void {
    this.api.lire<SauvegardeAdmin[]>('/v1/admin/backups').subscribe({
      next: (donnees) => {
        this.sauvegardes.set(donnees);
        this.erreurSauvegardes.set(null);
      },
      error: (e) => this.erreurSauvegardes.set(messageMetier(e)),
    });
  }

  basculerRole(id: string, selectionne: boolean): void {
    this.basculer(this.nouveauxRoles, id, selectionne);
  }

  basculerDepot(id: string, selectionne: boolean): void {
    this.basculer(this.nouveauxDepots, id, selectionne);
  }

  basculerCaisse(id: string, selectionne: boolean): void {
    this.basculer(this.nouvellesCaisses, id, selectionne);
  }

  private basculer(cible: WritableSignal<string[]>, id: string, selectionne: boolean): void {
    const selection = cible();
    cible.set(
      selectionne
        ? [...selection.filter((element) => element !== id), id]
        : selection.filter((element) => element !== id),
    );
  }

  creerUtilisateur(): void {
    this.erreurFormulaire.set(null);
    const corps = {
      id: uuidv7(),
      identifiant: this.nouvelIdentifiant().trim(),
      nomComplet: this.nouveauNom().trim(),
      motDePasse: this.nouveauMotDePasse(),
      roles: this.nouveauxRoles(),
      depots: this.nouveauxDepots(),
      caisses: this.nouvellesCaisses(),
    };
    this.api.envoyer<UtilisateurAdmin>('/v1/admin/users', corps, uuidv7()).subscribe({
      next: () => {
        this.nouvelIdentifiant.set('');
        this.nouveauNom.set('');
        this.nouveauMotDePasse.set('');
        this.nouveauxRoles.set([]);
        this.nouveauxDepots.set([]);
        this.nouvellesCaisses.set([]);
        this.chargerUtilisateurs();
      },
      error: (e) => this.erreurFormulaire.set(messageMetier(e)),
    });
  }

  choisirParametre(id: string): void {
    this.parametreSelectionneId.set(id);
    const parametre = this.parametres().find((element) => element.id === id);
    if (parametre) this.preparerParametre(parametre);
  }

  preparerParametre(parametre: ParametreAdmin): void {
    this.valeurParametre.set(parametre.valeur ?? '');
    this.motifParametre.set('');
  }

  modifierParametre(id: string): void {
    this.erreurFormulaire.set(null);
    this.api
      .modifier<ParametreAdmin>(`/v1/admin/parameters/${id}`, {
        valeur: this.valeurParametre(),
        motif: this.motifParametre(),
      })
      .subscribe({
        next: () => {
          this.valeurParametre.set('');
          this.motifParametre.set('');
          this.parametreSelectionneId.set(null);
          this.chargerParametres();
        },
        error: (e) => this.erreurFormulaire.set(messageMetier(e)),
      });
  }

  roleNom(id: string): string {
    return this.roles().find((role) => role.id === id)?.nom ?? id;
  }

  formaterDate(date: string): string {
    const valeur = new Date(date);
    return Number.isNaN(valeur.getTime())
      ? date
      : new Intl.DateTimeFormat('fr-FR', { dateStyle: 'short', timeStyle: 'short' }).format(valeur);
  }

  formaterTaille(octets: number): string {
    if (octets < 1024) return `${octets} octet${octets > 1 ? 's' : ''}`;
    return `${new Intl.NumberFormat('fr-FR').format(Math.round(octets / 1024))} Ko`;
  }

  private normaliser(valeur: string): string {
    return valeur.toLocaleLowerCase('fr').normalize('NFD').replace(/\p{Diacritic}/gu, '');
  }
}
