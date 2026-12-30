import { TontineArticlePickerModalComponent } from './tontine-article-picker-modal.component';

describe('TontineArticlePickerModalComponent — substituts', () => {
  const substitute = {
    articleId: 'riz-b', name: 'Riz B', commercialName: 'Riz B', type: 'CEREALE', sellingPrice: 11000,
    creditSalePrice: 13000, availableQuantity: 2, sortOrder: 0, originalServerId: 1,
  };

  async function create(mode: 'order' | 'deliver', substitutes: unknown[], inOrder: Record<string, number> = {}) {
    const modalCtrl = { dismiss: vi.fn() };
    const stockRepo = {
      getByCommercialAndSession: async () => [
        { articleId: 'riz', articleName: 'Riz', unitPrice: 10000, availableQuantity: 0 },
      ],
    };
    const finder = { findTontineAvailableSubstitutes: vi.fn().mockResolvedValue(substitutes) };
    const component = new TontineArticlePickerModalComponent(
      modalCtrl as any, stockRepo as any, {} as any, {} as any, finder as any);
    component.mode = mode;
    component.sessionId = 's1';
    component.commercialUsername = 'ama';
    component.quantitiesInOrder = inOrder;
    await component.ngOnInit();
    return { component, modalCtrl };
  }

  it('offers the substitute of a sold-out article and records which article it replaces', async () => {
    const { component, modalCtrl } = await create('deliver', [substitute]);

    expect(component.rows.map(row => row.articleId)).toEqual(['riz']);
    component.pickSubstitute(component.rows[0], substitute);

    expect(modalCtrl.dismiss).toHaveBeenCalledWith(
      { articleId: 'riz-b', articleName: 'Riz B', unitPrice: 11000, stockAvailable: 2, substitutedFromArticleId: 1 },
      'pick');
  });

  it('hides a sold-out article with no substitute at delivery time', async () => {
    const { component } = await create('deliver', []);

    expect(component.rows).toEqual([]);
  });

  it('does not offer a substitute whose whole stock is already in the order', async () => {
    const { component } = await create('order', [substitute], { 'riz-b': 2 });

    expect(component.rows[0].substitutes).toEqual([]);
  });
});
