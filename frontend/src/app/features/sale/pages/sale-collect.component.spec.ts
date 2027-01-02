import { TestBed } from '@angular/core/testing';
import { NgxPermissionsService } from 'ngx-permissions';
import { of, throwError } from 'rxjs';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { AlertService } from '@shared/service/alert.service';
import { TokenStorageService } from '@shared/service/token-storage.service';
import { ClientService } from '../../client/service/client.service';
import { CollectionEntryService, CollectionUnit, CreditToCollect } from '../collection-entry.service';
import { SalesCollectComponent } from './sale-collect.component';

const credit = (creditId: number): CreditToCollect => ({
  creditId, reference: `C${creditId}`, clientId: creditId + 100, clientName: `Client ${creditId}`,
  quarter: 'Bè', dailyStake: 500, remaining: 2000, reliquat: 0,
});

describe('SalesCollectComponent', () => {
  const api = {
    toCollect: vi.fn(() => of({ content: [credit(1), credit(2)], page: { totalElements: 2, totalPages: 1, number: 0, size: 25 } })),
    send: vi.fn(),
  };

  beforeEach(() => {
    vi.clearAllMocks();
    TestBed.configureTestingModule({
      providers: [
        { provide: CollectionEntryService, useValue: api },
        { provide: ClientService, useValue: {} },
        { provide: TokenStorageService, useValue: { getUser: () => ({ username: 'COM001' }) } },
        { provide: NgxPermissionsService, useValue: { hasPermission: () => Promise.resolve(false) } },
        { provide: AlertService, useValue: { showError: vi.fn(), showDefaultSucces: vi.fn() } },
      ],
    });
  });

  async function screen() {
    const fixture = TestBed.createComponent(SalesCollectComponent);
    fixture.detectChanges();
    await fixture.whenStable();
    fixture.detectChanges();
    return { fixture, component: fixture.componentInstance };
  }

  it('charge les ventes du commercial connecté et envoie des montants libres', async () => {
    api.send.mockReturnValue(of({ successRecoveryIds: [], failedRecoveries: [] }));
    const { fixture, component } = await screen();

    expect(api.toCollect).toHaveBeenCalledWith('COM001', '', 0, 25);
    expect(fixture.nativeElement.textContent).toContain('Client 1');

    component.setAmount(credit(1), 750);
    component.setAmount(credit(2), 9000); // au-delà du reste à payer : n'est pas envoyé
    component.send();

    const [collector, units] = api.send.mock.calls[0] as [string, CollectionUnit[]];
    expect(collector).toBe('COM001');
    expect(units.map((u) => [u.creditId, u.amount])).toEqual([[1, 750]]);
  });

  it('signale chaque ligne refusée et laisse la corriger', async () => {
    api.send.mockImplementation((_: string, units: CollectionUnit[]) =>
      of({
        successRecoveryIds: [units[0].recoveryId],
        failedRecoveries: [{ recoveryId: units[1].recoveryId, errorMessage: 'Vente déjà soldée' }],
      }),
    );
    const { fixture, component } = await screen();
    component.setAmount(credit(1), 500);
    component.setAmount(credit(2), 600);
    component.send();
    fixture.detectChanges();

    expect(component.lines().get(1)?.state).toBe('done');
    expect(component.lines().get(2)?.state).toBe('failed');
    expect(component.isLocked(2)).toBe(false);
    expect(component.toSend().map((l) => l.credit.creditId)).toEqual([2]);
    expect(fixture.nativeElement.textContent).toContain('Vente déjà soldée');
  });

  it('renvoie la même référence après un envoi sans réponse', async () => {
    api.send.mockReturnValue(throwError(() => ({ status: 0 })));
    const { component } = await screen();
    component.setAmount(credit(1), 500);
    component.send();
    expect(component.isLocked(1)).toBe(true);
    component.send();

    const first = api.send.mock.calls[0][1] as CollectionUnit[];
    const second = api.send.mock.calls[1][1] as CollectionUnit[];
    expect(second[0].recoveryId).toBe(first[0].recoveryId);
  });
});
