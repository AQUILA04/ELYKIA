import { TestBed } from '@angular/core/testing';
import {
  TontineCalculationService,
  hasStaleCollectionHistory,
  reconcileWithServerBalance
} from './tontine-calculation.service';
import { ParameterService } from './parameter.service';
import { TontineMemberAmountHistoryRepository } from '../repositories/tontine-member-amount-history.repository';
import { TontineCollection, TontineMember, TontineSession } from 'src/app/models/tontine.model';

describe('TontineCalculationService', () => {
  let service: TontineCalculationService;
  let parameterService: jasmine.SpyObj<ParameterService>;
  let historyRepo: jasmine.SpyObj<TontineMemberAmountHistoryRepository>;
  const year = new Date().getFullYear();

  beforeEach(() => {
    parameterService = jasmine.createSpyObj('ParameterService', ['getSocietyShareVersion', 'isEnabled']);
    historyRepo = jasmine.createSpyObj('TontineMemberAmountHistoryRepository', ['getByMemberId']);
    parameterService.isEnabled.and.resolveTo(false);
    historyRepo.getByMemberId.and.resolveTo([]);

    TestBed.configureTestingModule({
      providers: [
        TontineCalculationService,
        { provide: ParameterService, useValue: parameterService },
        { provide: TontineMemberAmountHistoryRepository, useValue: historyRepo }
      ]
    });

    service = TestBed.inject(TontineCalculationService);
  });

  function member(): TontineMember {
    return {
      id: '1',
      tontineSessionId: 's1',
      clientId: 'c1',
      commercialUsername: 'com',
      totalContribution: 0,
      deliveryStatus: 'PENDING',
      registrationDate: `${year}-02-01T00:00:00`,
      isLocal: false,
      isSync: true,
      amount: 1000
    };
  }

  function session(): TontineSession {
    return {
      id: 's1',
      year,
      startDate: `${year}-02-01`,
      endDate: `${year}-11-30`,
      status: 'ACTIVE',
      memberCount: 1,
      totalCollected: 0,
      isSync: true
    };
  }

  function collection(id: string, date: string, amount: number, extras: Partial<TontineCollection> = {}): TontineCollection {
    return {
      id,
      tontineMemberId: '1',
      amount,
      collectionDate: date,
      isLocal: false,
      isSync: true,
      advanceToNextMonth: false,
      contributionMonth: `${date.substring(0, 7)}-01`,
      ...extras
    };
  }

  it('V1 does not charge skipped calendar months only through later collections the same way as V2', async () => {
    parameterService.getSocietyShareVersion.and.resolveTo('V1');
    const collections = [
      collection('1', `${year}-03-15`, 5000),
      collection('2', `${year}-05-10`, 5000)
    ];

    const status = await service.calculateMemberStatus(member(), session(), collections);

    expect(status.version).toBe('V1');
    expect(status.societyShare).toBe(4000);
    expect(status.totalCollected).toBe(10000);
  });

  it('V2 only charges society share for months with collections', async () => {
    parameterService.getSocietyShareVersion.and.resolveTo('V2');
    const collections = [
      collection('1', `${year}-03-15`, 5000),
      collection('2', `${year}-05-10`, 5000)
    ];

    const status = await service.calculateMemberStatus(member(), session(), collections);

    expect(status.societyShare).toBe(2000);
    expect(status.totalCollected).toBe(10000);
    expect(status.validatedMonths).toBe(0);
    expect(status.currentMonthDays).toBe(4);
  });

  it('V2 catch-up opens a past empty month', async () => {
    parameterService.getSocietyShareVersion.and.resolveTo('V2');
    const collections = [
      collection('1', `${year}-03-15`, 5000),
      collection('2', `${year}-02-20`, 3000)
    ];

    const status = await service.calculateMemberStatus(member(), session(), collections);

    expect(status.societyShare).toBe(2000);
  });

  it('V2 keeps more than 31 days in the same month without the advance flag', async () => {
    parameterService.getSocietyShareVersion.and.resolveTo('V2');
    const collections = [collection('1', `${year}-03-01`, 40000)];

    const status = await service.calculateMemberStatus(member(), session(), collections);

    expect(status.validatedMonths).toBe(1);
    expect(status.currentMonthDays).toBe(39);
  });

  it('V2 advanceToNextMonth moves surplus after 31 days', async () => {
    parameterService.getSocietyShareVersion.and.resolveTo('V2');
    const collections = [
      collection('1', `${year}-03-01`, 32000),
      collection('2', `${year}-03-20`, 5000, { advanceToNextMonth: true })
    ];

    const status = await service.calculateMemberStatus(member(), session(), collections);

    expect(status.societyShare).toBe(2000);
    expect(status.collections[1].contributionMonth).toBe(`${year}-04-01`);
  });

  it('V2 first collection of a month takes min(amount, daily stake) then later collections fill the deficit', async () => {
    parameterService.getSocietyShareVersion.and.resolveTo('V2');
    const collections = [
      collection('1', `${year}-03-01`, 400),
      collection('2', `${year}-03-10`, 2000)
    ];

    const status = await service.calculateMemberStatus(member(), session(), collections);

    expect(status.collections[0].societyShareAmount).toBe(400);
    expect(status.collections[1].societyShareAmount).toBe(600);
    expect(status.societyShare).toBe(1000);
  });

  it('marks the budget as an offline estimate when an unsynced collection is present', async () => {
    parameterService.getSocietyShareVersion.and.resolveTo('V2');
    const collections = [
      collection('1', `${year}-03-15`, 5000, { isLocal: true, isSync: false })
    ];

    const status = await service.calculateMemberStatus(member(), session(), collections);

    expect(status.isOfflineEstimate).toBeTrue();
  });

  it('V2 does not treat the budget as exact when contributionMonth is missing', async () => {
    parameterService.getSocietyShareVersion.and.resolveTo('V2');
    const collections = [
      collection('1', `${year}-03-15`, 5000, { contributionMonth: undefined })
    ];

    const status = await service.calculateMemberStatus(member(), session(), collections);

    expect(status.isExact).toBeFalse();
  });
  it('V3 charges one share as soon as a month is started', async () => {
    parameterService.getSocietyShareVersion.and.resolveTo('V3');
    const status = await service.calculateMemberStatus(member(), session(), [collection('1', `${year}-03-05`, 10000)]);
    expect(status.societyShare).toBe(1000);
  });

  it('V3 charges one more share at each block of 31 days in the same month', async () => {
    parameterService.getSocietyShareVersion.and.resolveTo('V3');
    const at = async (amount: number) =>
      (await service.calculateMemberStatus(member(), session(), [collection('1', `${year}-09-01`, amount)])).societyShare;
    expect(await at(31000)).toBe(1000);
    expect(await at(32000)).toBe(2000);
    expect(await at(62000)).toBe(2000);
    expect(await at(63000)).toBe(3000);
    expect(await at(90000)).toBe(3000);
  });

  it('V3 has no cap on the number of shares', async () => {
    parameterService.getSocietyShareVersion.and.resolveTo('V3');
    const collections = Array.from({ length: 12 }, (_, i) =>
      collection(String(i + 1), `${year}-${String(i + 1).padStart(2, '0')}-10`, 1000));
    const status = await service.calculateMemberStatus(member(), session(), collections);
    expect(status.societyShare).toBe(12000);
  });

  it('V3 exempts delivery collections from the society share even in an active session', async () => {
    parameterService.getSocietyShareVersion.and.resolveTo('V3');
    const collections = [
      collection('1', `${year}-03-05`, 1000),
      collection('2', `${year}-03-06`, 5000, { isDeliveryCollection: true })
    ];
    const status = await service.calculateMemberStatus(member(), session(), collections);
    expect(status.societyShare).toBe(1000);
    expect(status.totalCollected).toBe(6000);
    expect(status.availableBudget).toBe(5000);
  });

  describe('historique local partiel (instantané serveur du membre)', () => {
    // Serveur : cotisé 70 000 dont 13 100 de part société, soit 56 900 net disponible.
    const snapshot = (): TontineMember => ({ ...member(), availableContribution: 56900, societyShare: 13100 });
    const partial = (): TontineCollection[] => [collection('1', `${year}-03-05`, 20000)];

    it('garde le net disponible du serveur quand les collectes locales sont incomplètes', async () => {
      parameterService.getSocietyShareVersion.and.resolveTo('V3');
      const status = await service.calculateMemberStatus(snapshot(), session(), partial());
      expect(status.availableBudget).toBe(56900);
      expect(status.societyShare).toBe(13100);
      expect(status.totalCollected).toBe(70000);
      expect(status.regularContribution).toBe(70000);
    });

    it('ne compte pas les collectes de livraison dans le total cotisé régulier', async () => {
      parameterService.getSocietyShareVersion.and.resolveTo('V3');
      // Net serveur 56 900 = 70 000 - 13 100 de part + 0, ici 5 000 de livraison incluses dans le net.
      const withTopUp = { ...snapshot(), availableContribution: 61900 };
      const status = await service.calculateMemberStatus(withTopUp, session(), [
        ...partial(),
        collection('9', `${year}-04-01`, 5000, { isDeliveryCollection: true })
      ]);
      expect(status.regularContribution).toBe(70000);
      expect(status.availableBudget).toBe(61900);
    });

    it('retranche la part saisie du total complet, pas du total local', async () => {
      parameterService.getSocietyShareVersion.and.resolveTo('V3');
      const status = await service.calculateMemberStatus(
        { ...snapshot(), societyShareOverride: 10000 }, session(), partial());
      expect(status.societyShare).toBe(10000);
      expect(status.availableBudget).toBe(60000);
      expect(status.computedSocietyShare).toBe(13100);
    });

    it('ne change rien quand le calcul local est complet', async () => {
      parameterService.getSocietyShareVersion.and.resolveTo('V3');
      const status = await service.calculateMemberStatus(
        { ...member(), availableContribution: 100, societyShare: 50 }, session(), partial());
      expect(status.availableBudget).toBe(19000);
      expect(status.societyShare).toBe(1000);
    });
  });

  describe('part société validée par le chef de recouvrement', () => {
    // 92 200 cotisés, part validée 37 200, net 55 000 : le calcul local donnerait une autre part.
    const history = (): TontineCollection[] => [
      ...Array.from({ length: 14 }, (_, i) =>
        collection(String(i + 1), `${year}-${String((i % 9) + 2).padStart(2, '0')}-15`, 6200)),
      collection('99', `${year}-11-15`, 5400)
    ];
    const validated = (): TontineMember => ({
      ...member(), availableContribution: 55000, societyShare: 37200, societyShareLocked: true, societyShareStatus: 'CONFIRMED'
    });

    it('reprend la part et le net du serveur quand tout est synchronisé', async () => {
      parameterService.getSocietyShareVersion.and.resolveTo('V2');
      const status = await service.calculateMemberStatus(validated(), session(), history());
      expect(status.regularContribution).toBe(92200);
      expect(status.societyShare).toBe(37200);
      expect(status.availableBudget).toBe(55000);
    });

    it('garde le calcul local si la part n\'est pas verrouillée', async () => {
      parameterService.getSocietyShareVersion.and.resolveTo('V2');
      const status = await service.calculateMemberStatus(
        { ...validated(), societyShareLocked: false }, session(), history());
      expect(status.societyShare).not.toBe(37200);
    });

    it('garde la part validée comme minimum quand une cotisation hors ligne est en attente', async () => {
      parameterService.getSocietyShareVersion.and.resolveTo('V2');
      const pending = [...history(), collection('L1', `${year}-11-20`, 1000, { isLocal: true, isSync: false })];
      const status = await service.calculateMemberStatus(validated(), session(), pending);
      expect(status.societyShare).toBeGreaterThanOrEqual(37200);
      expect(status.availableBudget).toBeLessThanOrEqual(56000);
      expect(status.isOfflineEstimate).toBeTrue();
    });

    it('lit le verrou tel que SQLite le rend (1), pas seulement true', async () => {
      parameterService.getSocietyShareVersion.and.resolveTo('V2');
      const fromSqlite = { ...validated(), societyShareLocked: 1 as unknown as boolean };
      const status = await service.calculateMemberStatus(fromSqlite, session(), history());
      expect(status.societyShare).toBe(37200);
      expect(status.availableBudget).toBe(55000);
    });

    it('une part saisie dans la commande remplace la part validée', async () => {
      parameterService.getSocietyShareVersion.and.resolveTo('V2');
      const status = await service.calculateMemberStatus(
        { ...validated(), societyShareOverride: 30000 }, session(), history());
      expect(status.societyShare).toBe(30000);
      expect(status.availableBudget).toBe(62200);
    });
  });

  describe('historique local périmé (collectes annulées par le serveur)', () => {
    // Le serveur a annulé 35 200 F de collectes (écart de carnet accepté) ; le téléphone les garde en cache.
    function syncedMember(extras: Partial<TontineMember> = {}): TontineMember {
      return {
        ...member(),
        totalContribution: 60000,
        societyShare: 5000,
        availableContribution: 55000,
        societyShareLocked: true,
        societyShareStatus: 'CONFIRMED',
        ...extras
      };
    }

    function staleCollections(): TontineCollection[] {
      return [
        collection('10', `${year}-03-10`, 60000),
        collection('11', `${year}-04-10`, 35200)
      ];
    }

    it('keeps the server balance when cancelled collections are still cached', async () => {
      parameterService.getSocietyShareVersion.and.resolveTo('V1');
      const m = syncedMember();
      const collections = staleCollections();
      const status = await service.calculateMemberStatus(m, session(), collections);
      expect(status.availableBudget).toBeGreaterThan(55000);

      expect(reconcileWithServerBalance(status, m, collections)).toBeTrue();

      expect(status.availableBudget).toBe(55000);
      expect(status.societyShare).toBe(5000);
      expect(status.totalCollected).toBe(60000);
    });

    it('applies a typed society share on the server total, not on the cached collections', async () => {
      parameterService.getSocietyShareVersion.and.resolveTo('V1');
      const m = syncedMember({ societyShareLocked: false, societyShareStatus: 'AUTO', societyShareOverride: 8000 });
      const collections = staleCollections();
      const status = await service.calculateMemberStatus(m, session(), collections);

      reconcileWithServerBalance(status, m, collections);

      expect(status.availableBudget).toBe(52000);
      expect(status.societyShare).toBe(8000);
    });

    it('keeps an unsynced delivery top-up on top of the server balance', async () => {
      parameterService.getSocietyShareVersion.and.resolveTo('V1');
      const m = syncedMember({ totalContribution: 5000, availableContribution: 5000, societyShare: 0 });
      const collections = [
        collection('20', `${year}-03-10`, 5000, { isSync: true, isLocal: false }),
        collection('21', `${year}-12-11`, 31000, { isDeliveryCollection: true, isLocal: true, isSync: false })
      ];
      const status = await service.calculateMemberStatus(m, session(), collections);

      expect(reconcileWithServerBalance(status, m, collections)).toBeTrue();
      expect(status.availableBudget).toBe(36000);
      expect(status.totalCollected).toBe(36000);
    });

    it('changes nothing when the cache matches the server total', async () => {
      parameterService.getSocietyShareVersion.and.resolveTo('V1');
      const m = syncedMember({ totalContribution: 95200 });
      const collections = staleCollections();
      const status = await service.calculateMemberStatus(m, session(), collections);
      const before = { ...status };

      expect(reconcileWithServerBalance(status, m, collections)).toBeFalse();
      expect(status.availableBudget).toBe(before.availableBudget);
      expect(status.societyShare).toBe(before.societyShare);
    });

    it('ignores partial history and members created on the phone', () => {
      expect(hasStaleCollectionHistory(syncedMember({ totalContribution: 200000 }), staleCollections())).toBeFalse();
      expect(hasStaleCollectionHistory(syncedMember({ isLocal: true }), staleCollections())).toBeFalse();
      expect(hasStaleCollectionHistory(syncedMember(), staleCollections())).toBeTrue();
    });
  });
});
