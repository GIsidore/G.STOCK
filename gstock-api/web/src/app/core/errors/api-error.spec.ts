import {
  ApiError,
  conseilAutorisation,
  estApiError,
  estVerrouillage,
  messageMetier,
  normaliserErreur,
} from './api-error';

describe('Erreurs API', () => {
  it('normalise le contrat unique du backend sans exposer de detail technique', () => {
    const erreur = normaliserErreur(422, {
      code: 'VALIDATION_ECHEC',
      message: 'Certaines informations sont invalides.',
      correlationId: 'correlation-123',
      details: {
        champs: [{ champ: 'motDePasse', message: 'Ce champ est obligatoire.' }],
      },
    });

    expect(erreur).toBeInstanceOf(ApiError);
    expect(erreur.statut).toBe(422);
    expect(erreur.code).toBe('VALIDATION_ECHEC');
    expect(erreur.correlationId).toBe('correlation-123');
    expect(erreur.champs).toEqual([{ champ: 'motDePasse', message: 'Ce champ est obligatoire.' }]);
    expect(estApiError(erreur)).toBe(true);
    expect(messageMetier(erreur)).toBe('Certaines informations sont invalides.');
    expect(messageMetier(erreur)).not.toContain('Exception');
  });

  it('fournit un message francais quand le corps est illisible', () => {
    const erreur = normaliserErreur(0, null);
    expect(messageMetier(erreur)).toContain('serveur est indisponible');
    expect(erreur.code).toBe('HTTP_0');
  });

  it('signale le verrouillage et l autorisation sur place quand le serveur les autorise', () => {
    const verrouillage = normaliserErreur(423, { code: 'COMPTE_VERROUILLE' });
    expect(estVerrouillage(verrouillage)).toBe(true);
    expect(conseilAutorisation(verrouillage)).toBeNull();

    const depassement = normaliserErreur(409, {
      code: 'REMISE_AU_DELA_DU_PLAFOND',
      details: { autorisationPossible: true },
    });
    expect(conseilAutorisation(depassement)).toContain('autorisation sur place');
  });
});
