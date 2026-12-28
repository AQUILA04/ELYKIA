import { FieldOperationGuardService } from './field-operation-guard.service';

describe('FieldOperationGuardService (L3 field guards)', () => {
  it('closes direct distribution when SALE_DISTRIBUTION_ORDER_ONLY is true', async () => {
    const parameters = { isEnabled: vi.fn().mockResolvedValue(true) };
    const database = { ensureReady: vi.fn(), query: vi.fn() };
    const guard = new FieldOperationGuardService(parameters as any, database as any);

    await expect(guard.assertDirectDistributionAllowed()).rejects.toThrow(/distribution directe est désactivée/);
  });

  it('keeps an INACTIVE credit dossier consultable and refuses a new offline operation', async () => {
    const parameters = { isEnabled: vi.fn().mockResolvedValue(false) };
    const database = {
      ensureReady: vi.fn().mockResolvedValue(undefined),
      query: vi.fn().mockResolvedValue({
        values: [{ creditAssignmentStatus: 'INACTIVE', tontineAssignmentStatus: 'ACTIVE' }]
      })
    };
    const guard = new FieldOperationGuardService(parameters as any, database as any);

    await expect(guard.assertClientWritable('cli-1', 'CREDIT')).rejects.toThrow(/consultation seule/);
    await expect(guard.assertClientWritable('cli-1', 'TONTINE')).resolves.toBeUndefined();
  });

  it('refuses a write when the client row is missing locally', async () => {
    const parameters = { isEnabled: vi.fn().mockResolvedValue(false) };
    const database = {
      ensureReady: vi.fn().mockResolvedValue(undefined),
      query: vi.fn().mockResolvedValue({ values: [] })
    };
    const guard = new FieldOperationGuardService(parameters as any, database as any);

    await expect(guard.assertClientWritable('missing', 'CREDIT')).rejects.toThrow(/introuvable/);
  });
});
