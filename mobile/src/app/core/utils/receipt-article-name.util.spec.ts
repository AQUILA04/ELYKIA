import { receiptArticleName } from './receipt-article-name.util';

describe('receiptArticleName', () => {
  it('écrit le nom commercial puis le nom quand ils diffèrent', () => {
    expect(receiptArticleName({ commercialName: 'Riz parfumé', name: 'Riz 25 kg' }))
      .toBe('Riz parfumé - Riz 25 kg');
  });

  it('n’écrit le texte qu’une fois quand les deux champs sont identiques', () => {
    expect(receiptArticleName({ commercialName: 'Huile', name: 'Huile' })).toBe('Huile');
  });

  it('reprend le nom seul si le nom commercial manque', () => {
    expect(receiptArticleName({ name: '  Sucre   1 kg ' })).toBe('Sucre 1 kg');
  });
});
