import { UserProfile } from './user-profile.enum';

const GLOBAL_PROFILES: string[] = [
  UserProfile.GESTIONNAIRE,
  UserProfile.ADMIN,
  UserProfile.SUPER_ADMIN,
  UserProfile.STOREKEEPER_MANAGER
];

/**
 * Agence de travail posée à la connexion. Un profil global la choisit lui-même dans
 * l'en-tête : la chaîne vide efface tout choix précédent. Les autres gardent la leur.
 */
export function accountAgencyId(user: { profil?: string | null; agencyId?: number | string | null }): string {
  if (GLOBAL_PROFILES.includes(user.profil ?? '') || user.agencyId == null) {
    return '';
  }
  return String(user.agencyId);
}
