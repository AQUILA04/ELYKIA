import { combineDayVolumes, estimateCommissionLikeServer, halfUp2 } from './payroll-offline-estimator';

describe('payroll offline estimator', () => {
  it('rounds HALF_UP like the server, not Math.round on binary floats alone', () => {
    expect(halfUp2(1.225)).toBe(1.23);
    expect(halfUp2(1.224)).toBe(1.22);
  });

  it('applies threshold, cap, flat-per-op and contract override like CommissionScaleService', () => {
    const estimated = estimateCommissionLikeServer(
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
          overrideFlat: 80,
        },
      ],
      { CREDIT_RECOVERY: 200000, TONTINE_COLLECTION: 10000 },
      { TONTINE_COLLECTION: 15 },
    );
    // 200000 * 2.5% = 5000 + 15 * 80 = 1200 => 6200
    expect(estimated).toBe(6200);
  });

  it('rounds a percentage commission down to the franc, like the server', () => {
    expect(estimateCommissionLikeServer(
      [{ scaleCode: 'COM-V1', activityType: 'CREDIT_RECOVERY', calcMode: 'PERCENTAGE', ratePercent: 1, flatAmount: 0, minThreshold: 0, maxCap: null }],
      { CREDIT_RECOVERY: 1999 },
    )).toBe(19);
  });

  it('returns zero when the volume stays under the threshold', () => {
    expect(estimateCommissionLikeServer(
      [{
        scaleCode: 'COM-V1',
        activityType: 'CREDIT_SALE',
        calcMode: 'PERCENTAGE',
        ratePercent: 1,
        flatAmount: 0,
        minThreshold: 10000,
        maxCap: null,
      }],
      { CREDIT_SALE: 9999 },
    )).toBe(0);
  });

  it('ajoute les opérations non envoyées au volume déjà connu du serveur', () => {
    const day = combineDayVolumes(
      { volumes: { CREDIT_RECOVERY: 40000 }, counts: { CREDIT_RECOVERY: 4 } },
      { volumes: { CREDIT_RECOVERY: 20000 }, counts: { CREDIT_RECOVERY: 1 } },
      { volumes: { CREDIT_RECOVERY: 30000 }, counts: { CREDIT_RECOVERY: 2 } },
    );

    expect(day.volumes['CREDIT_RECOVERY']).toBe(60000);
    expect(day.counts['CREDIT_RECOVERY']).toBe(5);
  });
});
