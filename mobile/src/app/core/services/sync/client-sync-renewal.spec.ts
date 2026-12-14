import { describe, it, expect, vi } from 'vitest';
import { of, throwError } from 'rxjs';
import { ClientSyncService } from './client-sync.service';
import { Client } from '../../../models/client.model';

function createService(httpMock: any, repoMock: any, syncErrorMock: any, storeMock: any) {
  return new ClientSyncService(
    httpMock,
    repoMock,
    { currentUser: { username: 'COM001', accessToken: 'jwt' } } as any,
    syncErrorMock,
    {} as any,
    {} as any,
    storeMock
  );
}

describe('ClientSyncService.syncPendingRenewals (RG-21 / RG-22 / CH-05 A)', () => {
  const sampleClient: Client = {
    id: '42',
    firstname: 'Afi',
    lastname: 'Mensah',
    phone: '90123456',
    address: 'Tokoin',
    dateOfBirth: '1992-05-10',
    occupation: 'Commerçante',
    clientType: 'CLIENT',
    cardType: 'CNI',
    cardID: 'TG-987654',
    quarter: 'Tokoin',
    commercial: 'COM001',
    activationStatus: 'ACTIVE',
    pendingRenewal: true,
    phoneVerifiedWithClient: true,
  };

  it('marks renewal synced on HTTP 200 and dispatches updateClientSuccess', async () => {
    const httpMock = {
      post: vi.fn().mockReturnValue(of({ statusCode: 200, data: { id: 42, activeCycleYear: 2027 } })),
    };
    const repoMock = {
      getPendingRenewalClients: vi.fn().mockResolvedValue([sampleClient]),
      getServerId: vi.fn().mockResolvedValue('42'),
      markRenewalSynced: vi.fn().mockResolvedValue(undefined),
      rollbackPendingRenewal: vi.fn().mockResolvedValue(undefined),
      findById: vi.fn().mockResolvedValue({ ...sampleClient, pendingRenewal: false }),
    };
    const syncErrorMock = { logSyncError: vi.fn().mockResolvedValue(undefined) };
    const storeMock = { dispatch: vi.fn() };

    const service = createService(httpMock, repoMock, syncErrorMock, storeMock);
    const res = await service.syncPendingRenewals();

    expect(res.success).toBe(1);
    expect(res.errors).toBe(0);
    expect(res.failedIds).toEqual([]);
    expect(repoMock.markRenewalSynced).toHaveBeenCalledWith('42', 2027);
    expect(repoMock.rollbackPendingRenewal).not.toHaveBeenCalled();
    expect(storeMock.dispatch).toHaveBeenCalled();
  });

  it('rolls back client to DORMANT on server 400 business rejection (RG-22) and returns clientId in failedIds', async () => {
    const httpMock = {
      post: vi.fn().mockReturnValue(throwError(() => ({ status: 400, error: { message: 'Téléphone déjà utilisé' } }))),
    };
    const repoMock = {
      getPendingRenewalClients: vi.fn().mockResolvedValue([sampleClient]),
      getServerId: vi.fn().mockResolvedValue('42'),
      markRenewalSynced: vi.fn().mockResolvedValue(undefined),
      rollbackPendingRenewal: vi.fn().mockResolvedValue(undefined),
      findById: vi.fn().mockResolvedValue({ ...sampleClient, activationStatus: 'DORMANT', pendingRenewal: false }),
    };
    const syncErrorMock = { logSyncError: vi.fn().mockResolvedValue(undefined) };
    const storeMock = { dispatch: vi.fn() };

    const service = createService(httpMock, repoMock, syncErrorMock, storeMock);
    const res = await service.syncPendingRenewals();

    expect(res.success).toBe(0);
    expect(res.errors).toBe(1);
    expect(res.failedIds).toEqual(['42']);
    expect(repoMock.rollbackPendingRenewal).toHaveBeenCalledWith('42');
    expect(syncErrorMock.logSyncError).toHaveBeenCalled();
  });
});
