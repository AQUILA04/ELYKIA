import { receiptArticleName } from './receipt-article-name.util';

describe('receiptArticleName', () => {
  it('écrit le nom commercial puis le nom de l\'article', () => {
    expect(receiptArticleName({ commercialName: 'RIZ: IBOMOLOU 25KG', name: 'MY CHEF' }))
      .toBe('RIZ: IBOMOLOU 25KG - MY CHEF');
  });

  it('retire les espaces en trop', () => {
    expect(receiptArticleName({ commercialName: 'RIZ: PAPA AFRICA 25KG      ', name: '  PARFUME   LONG GRAIN ' }))
      .toBe('RIZ: PAPA AFRICA 25KG - PARFUME LONG GRAIN');
  });

  it('n\'écrit qu\'une fois deux champs identiques', () => {
    expect(receiptArticleName({ commercialName: 'Riz', name: 'Riz' })).toBe('Riz');
  });

  it('garde le champ présent, sinon le libellé de secours', () => {
    expect(receiptArticleName({ name: 'MERVIA' })).toBe('MERVIA');
    expect(receiptArticleName(undefined, 'Article 12')).toBe('Article 12');
  });
});
