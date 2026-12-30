import { TontineMember } from 'src/app/models/tontine.model';

/**
 * Identifiant à envoyer aux API : `serverId` (synchro v2), ou `id` pour une ligne initialisée avant elle.
 * `null` tant que le membre n'est pas synchronisé.
 */
export function serverMemberIdOf(member: Pick<TontineMember, 'id' | 'serverId'>): string | null {
  if (member.serverId != null && String(member.serverId) !== '') {
    return String(member.serverId);
  }
  return /^\d+$/.test(String(member.id)) ? String(member.id) : null;
}
