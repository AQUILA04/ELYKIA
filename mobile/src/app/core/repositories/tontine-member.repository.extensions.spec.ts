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
    expect(sql).not.toMatch(/NOT\s+EXISTS\s*\(\s*SELECT 1 FROM tontine_deliveries/);
  });

  it('« Commandés » trie par date prévue, commandes sans date à la fin', async () => {
    await ext.findBySessionAndCommercialPaginated('s1', 'COM1', 0, 20, { orderPresence: 'OPEN' });

    const sql = dataSql();
    expect(sql).toContain('as nextPlannedDeliveryDate');
    expect(sql).toContain('ORDER BY nextPlannedDeliveryDate IS NULL, nextPlannedDeliveryDate ASC, c.fullName ASC');
  });

  it('filtre les commandes à remettre entre deux dates prévues', async () => {
    await ext.findBySessionAndCommercialPaginated('s1', 'COM1', 0, 20, {
      orderPresence: 'OPEN',
      plannedDelivery: { from: '2026-12-13', to: '2026-12-19' }
    });

    const [countSql, params] = query.calls.first().args;
    expect(String(countSql)).toContain("IN ('PENDING', 'VALIDATED')");
    expect(String(countSql)).toContain('>= ?');
    expect(String(countSql)).toContain('<= ?');
    expect(params).toEqual(['s1', 'COM1', '2026-12-13', '2026-12-19']);
  });

  it('« Sans date » ne garde que les commandes sans date prévue', async () => {
    await ext.findBySessionAndCommercialPaginated('s1', 'COM1', 0, 20, {
      orderPresence: 'OPEN',
      plannedDelivery: { missing: true }
    });

    expect(String(query.calls.first().args[0])).toMatch(/pd\.plannedDeliveryDate.*IS NULL/);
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
    await ext.findBySessionAndCommercialPaginated('s1', 'COM1', 0, 20, { quarter: ' Agoè ' });
    const named = query.calls.mostRecent().args;
    expect(String(named[0])).toContain('TRIM(c.quarter) = ?');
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
