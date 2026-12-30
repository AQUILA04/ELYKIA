import { accountAgencyId } from './account-agency';

describe('accountAgencyId', () => {
  it('ne reprend pas l’agence du compte d’un profil global', () => {
    expect(accountAgencyId({ profil: 'ADMIN', agencyId: 3 })).toBe('');
    expect(accountAgencyId({ profil: 'STOREKEEPER_MANAGER', agencyId: 3 })).toBe('');
  });

  it('garde l’agence rattachée des autres profils', () => {
    expect(accountAgencyId({ profil: 'PROMOTER', agencyId: 5 })).toBe('5');
    expect(accountAgencyId({ profil: 'SECRETARY', agencyId: null })).toBe('');
  });
});
