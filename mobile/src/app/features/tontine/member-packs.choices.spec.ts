import { choicesForPush, MemberPack, packSlots, withSlotChoices } from './member-packs';
import { packChoiceSummary } from './my-packs';

const variants = [
  { articleUid: 'a-local', articleServerId: 10, articleName: 'riz local', sortOrder: 0 },
  { articleUid: 'a-thai', articleServerId: 11, articleName: 'riz thaï', sortOrder: 1 }
];
const riz = {
  id: 'item-riz', serverId: 1, articleName: 'riz local', slotLabel: 'Riz',
  defaultArticleId: 'a-local', variantsJson: JSON.stringify(variants)
};
const oil = { id: 'item-oil', serverId: 2, articleName: 'huile', variantsJson: JSON.stringify([variants[0]]) };
const pack: MemberPack = { packUid: 'pack-1', packServerId: 7, name: 'Pack Or', dailyStake: 300 };

describe('articles au choix des packs', () => {
  it('propose seulement les postes à plusieurs articles, sur le défaut', () => {
    const slots = packSlots([riz, oil], undefined);
    expect(slots.map(s => s.packItemUid)).toEqual(['item-riz']);
    expect(slots[0].articleUid).toBe('a-local');
  });

  it("n'envoie rien tant que rien n'est personnalisé, puis l'article choisi", () => {
    expect(choicesForPush([pack])).toEqual([]);
    const customised = withSlotChoices(pack, packSlots([riz], undefined), { 'item-riz': 'a-thai' });
    expect(choicesForPush([customised])).toEqual([{ tontinePackUid: 'pack-1', packItemId: 1, articleId: 11 }]);
    expect(packSlots([riz], customised.choices)[0].articleUid).toBe('a-thai');
  });

  it('résume les articles retenus pour « Mes packs »', () => {
    const member = { packsJson: JSON.stringify([pack]) };
    expect(packChoiceSummary(member, new Map([['pack-1', [riz, oil]]]))).toBe('Riz : riz local');
  });
});
