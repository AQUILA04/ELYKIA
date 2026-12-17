import { ConversationSummary } from '../models/ai-chat.models';

export interface ConversationGroup {
  label: string;
  items: ConversationSummary[];
}

const normalize = (text: string): string =>
  text.normalize('NFD').replace(/[̀-ͯ]/g, '').toLowerCase();

/** Filtre par titre puis classe par ancienneté, sans changer l'ordre reçu. */
export function groupConversations(
  conversations: ConversationSummary[],
  search: string,
  now: Date = new Date()
): ConversationGroup[] {
  const today = new Date(now.getFullYear(), now.getMonth(), now.getDate()).getTime();
  const weekAgo = today - 6 * 24 * 60 * 60 * 1000;
  const groups: ConversationGroup[] = [
    { label: "Aujourd'hui", items: [] },
    { label: '7 derniers jours', items: [] },
    { label: 'Plus anciennes', items: [] },
  ];
  const query = normalize(search.trim());
  for (const conversation of conversations) {
    if (query && !normalize(conversation.title || 'Discussion').includes(query)) {
      continue;
    }
    const time = new Date(conversation.updatedAt).getTime();
    groups[time >= today ? 0 : time >= weekAgo ? 1 : 2].items.push(conversation);
  }
  return groups.filter((group) => group.items.length > 0);
}
