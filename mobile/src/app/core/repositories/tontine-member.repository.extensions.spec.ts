import { TONTINE_QUARTER_OTHER, TontineMemberRepositoryExtensions } from './tontine-member.repository.extensions';

describe('TontineMemberRepositoryExtensions — filtres livrés', () => {
  let query: jasmine.Spy;
  let ext: TontineMemberRepositoryExtensions;

  beforeEach(() => {
    query = jasmine.createSpy('query').and.resolveTo({ values: [{ total: 0 }] });
    const repo: any = { getDatabaseService: () => ({ query }) };
    ext = new TontineMemberRepositoryExtensions(repo);
  });

  function dataSql(): string {
    const call = query.calls.allArgs().find(a => String(a[0]).includes('c.fullName as clientName'));
    return String(call![0]);
  }

  it('« Tous » exclut les membres livrés et trie par nom', async () => {
    await ext.findBySessionAndCommercialPaginated('s1', 'COM1', 0, 20, { excludeDelivered: true });

    const sql = dataSql();
    expect(sql).toContain("NOT (");
    expect(sql).toContain("'DELIVERED'");
    expect(sql).toContain('ORDER BY c.fullName ASC');
  });

  it('« Livrés » ne garde que les livrés, dernier livré en premier', async () => {
    await ext.findBySessionAndCommercialPaginated('s1', 'COM1', 0, 20, { deliveryStatus: 'DELIVERED' });

    const sql = dataSql();
    expect(sql).not.toContain('NOT (');
    expect(sql).toMatch(/ORDER BY \(\s*SELECT MAX\(/);
    expect(sql).toContain('DESC, c.fullName ASC');
  });

  it('expose les chemins photo du client pour l\'avatar', async () => {
    await ext.findBySessionAndCommercialPaginated('s1', 'COM1', 0, 20, {});

    const sql = dataSql();
    expect(sql).toContain('c.profilPhoto as clientProfilPhoto');
    expect(sql).toContain('c.profilPhotoThumbUrl as clientProfilPhotoThumbUrl');
    expect(sql).toContain('c.profilPhotoUrl as clientProfilPhotoUrl');
  });

  it('les autres statuts de livraison restent filtrés par égalité', async () => {
    await ext.findBySessionAndCommercialPaginated('s1', 'COM1', 0, 20, { deliveryStatus: 'PENDING' });

    expect(dataSql()).toContain('tm.deliveryStatus = ?');
  });

  it('« Commandés » garde une commande non annulée et écarte les livrés', async () => {
    await ext.findBySessionAndCommercialPaginated('s1', 'COM1', 0, 20, {
      excludeDelivered: true,
      orderPresence: 'OPEN'
    });

    const sql = dataSql();
    expect(sql).toContain('NOT (');
    expect(sql).toContain("NOT IN ('CANCELLED', 'CANCELED')");
    expect(sql).not.toContain("NOT EXISTS (\n                    SELECT 1 FROM tontine_deliveries td");
  });

  it('« À faire » écarte toute commande non annulée', async () => {
    await ext.findBySessionAndCommercialPaginated('s1', 'COM1', 0, 20, {
      excludeDelivered: true,
      orderPresence: 'NONE'
    });

    const sql = dataSql();
    expect(sql).toContain('NOT EXISTS (');
    expect(sql).toContain("NOT IN ('CANCELLED', 'CANCELED')");
  });

  it('filtre un quartier nommé et le cas sans localité', async () => {
    await ext.findBySessionAndCommercialPaginated('s1', 'COM1', 0, 20, { quarter: 'Agoè' });
    const named = query.calls.mostRecent().args;
    expect(String(named[0])).toContain('c.quarter = ?');
    expect(named[1]).toContain('Agoè');

    await ext.findBySessionAndCommercialPaginated('s1', 'COM1', 0, 20, { quarter: TONTINE_QUARTER_OTHER });
    const unset = String(query.calls.mostRecent().args[0]);
    expect(unset).toContain("c.quarter IS NULL OR TRIM(c.quarter) = ''");
  });

  it('liste les localités distinctes et signale les membres sans quartier', async () => {
    query.and.resolveTo({ values: [{ quarter: 'Bè' }, { quarter: '' }, { quarter: 'Agoè' }] });

    const result = await ext.findDistinctQuarters('s1', 'COM1');

    expect(result.quarters).toEqual(['Bè', 'Agoè']);
    expect(result.hasUnset).toBeTrue();
    const sql = String(query.calls.mostRecent().args[0]);
    expect(sql).toContain('SELECT DISTINCT');
    expect(sql).toContain('tm.commercialUsername = ?');
    expect(query.calls.mostRecent().args[1]).toEqual(['s1', 'COM1']);
  });
});
