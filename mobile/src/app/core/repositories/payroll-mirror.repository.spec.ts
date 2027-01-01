import { TestBed } from '@angular/core/testing';
import { vi } from 'vitest';
import { DatabaseService } from '../services/database.service';
import { PayrollMirrorRepository } from './payroll-mirror.repository';

describe('PayrollMirrorRepository', () => {
  let repo: PayrollMirrorRepository;
  let dbMock: {
    execute: ReturnType<typeof vi.fn>;
    run: ReturnType<typeof vi.fn>;
    query: ReturnType<typeof vi.fn>;
    executeSet: ReturnType<typeof vi.fn>;
  };

  beforeEach(() => {
    dbMock = {
      execute: vi.fn().mockResolvedValue(undefined),
      run: vi.fn().mockResolvedValue(undefined),
      query: vi.fn().mockResolvedValue({ values: [] }),
      executeSet: vi.fn().mockResolvedValue(undefined),
    };
    TestBed.configureTestingModule({
      providers: [
        PayrollMirrorRepository,
        {
          provide: DatabaseService,
          useValue: { getDb: () => dbMock },
        },
      ],
    });
    repo = TestBed.inject(PayrollMirrorRepository);
  });

  it('wraps remuneration mirror replacement in a SQLite transaction', async () => {
    await repo.replaceRemunerationMirror(
      'com01',
      {
        commercialUsername: 'com01',
        payrollMonth: '2026-06',
        baseSalary: 100000,
        variableEarningsMtd: 25000,
      },
      [],
      [],
    );
    // Le lot est sa propre transaction : un BEGIN manuel en ouvrirait une seconde et ferait échouer la copie.
    expect(dbMock.executeSet).toHaveBeenCalledTimes(1);
    expect(dbMock.execute).not.toHaveBeenCalled();
  });

  it('filters summary and payslip queries by commercialUsername', async () => {
    await repo.getSummary('com01', '2026-06');
    expect(dbMock.query).toHaveBeenCalledWith(
      expect.stringContaining('WHERE commercialUsername = ?'),
      ['com01', '2026-06'],
    );
  });

  it('estimates offline commission with threshold, cap, and flat-per-op rules', () => {
    const estimated = repo.estimateOfflineCommission(
      [
        {
          scaleCode: 'COM-V1',
          activityType: 'CREDIT_RECOVERY',
          calcMode: 'PERCENTAGE',
          ratePercent: 2.5,
          flatAmount: 0,
          minThreshold: 50000,
          maxCap: 20000,
        },
        {
          scaleCode: 'COM-V1',
          activityType: 'TONTINE_COLLECTION',
          calcMode: 'FLAT_PER_OP',
          ratePercent: 0,
          flatAmount: 100,
          minThreshold: 0,
          maxCap: null,
        },
      ],
      { CREDIT_RECOVERY: 200000, TONTINE_COLLECTION: 10000 },
      { TONTINE_COLLECTION: 15 },
    );
    // 200,000 * 2.5% = 5,000 + 15 * 100 = 1,500 => 6,500
    expect(estimated).toBe(6500);
  });

  it('reads daily earnings only for the connected commercial', async () => {
    await repo.getDailyEarning('com01', '2026-12-29');
    expect(dbMock.query).toHaveBeenCalledWith(
      expect.stringContaining('WHERE commercialUsername = ? AND businessDate = ?'),
      ['com01', '2026-12-29'],
    );
  });
});
