import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { of } from 'rxjs';
import { describe, it, expect, vi, beforeEach } from 'vitest';
import { NgxPermissionsService } from 'ngx-permissions';
import { AlertService } from '@shared/service/alert.service';
import { ClientService } from '../service/client.service';
import { DEFAULT_CLIENT_VALIDATION_RULES } from '../service/client-validation.util';
import { ClientValidationSettingsComponent } from './client-validation-settings.component';

describe('ClientValidationSettingsComponent', () => {
  const clientServiceMock = {
    getValidationRules: vi.fn(),
    updateValidationRules: vi.fn(),
    getClientKpis: vi.fn(),
    listRolloverRuns: vi.fn(),
    executeRollover: vi.fn(),
    archiveDormants: vi.fn(),
  };
  const alertServiceMock = {
    toastSuccess: vi.fn(),
    showSuccess: vi.fn(),
    showWarning: vi.fn(),
    showError: vi.fn(),
    showConfirmation: vi.fn(),
  };

  beforeEach(async () => {
    vi.clearAllMocks();
    clientServiceMock.getValidationRules.mockReturnValue(of(DEFAULT_CLIENT_VALIDATION_RULES));
    clientServiceMock.getClientKpis.mockReturnValue(
      of({ totalRegistered: 100, withActiveCredit: 20, tontineMembers: 15, withoutCreditNorTontine: 65, activeClients: 80, dormantClients: 18, archivedClients: 2 })
    );
    clientServiceMock.listRolloverRuns.mockReturnValue(of([]));
    clientServiceMock.updateValidationRules.mockReturnValue(of(DEFAULT_CLIENT_VALIDATION_RULES));
    clientServiceMock.executeRollover.mockReturnValue(
      of({ runId: 1, targetYear: 2027, cutoffDate: '2027-01-01', excludePromoters: true, affectedCount: 18, remainingActiveCount: 80, pendingKeptCount: 2, executedAt: '2027-01-01T00:00:00', executedBy: 'admin' })
    );
    alertServiceMock.showConfirmation.mockResolvedValue(true);

    await TestBed.configureTestingModule({
      imports: [ClientValidationSettingsComponent],
      providers: [
        provideRouter([]),
        { provide: ClientService, useValue: clientServiceMock },
        { provide: AlertService, useValue: alertServiceMock },
        { provide: NgxPermissionsService, useValue: { hasPermission: vi.fn().mockResolvedValue(true), permissions$: of({}) } },
      ],
    }).compileComponents();
  });

  it('loads rules, KPIs, and runs on init and saves updated rules', () => {
    const fixture = TestBed.createComponent(ClientValidationSettingsComponent);
    const comp = fixture.componentInstance;
    fixture.detectChanges();

    expect(comp.minAge).toBe(18);
    expect(comp.activeCycleYear).toBe(2027);

    comp.minAge = 20;
    comp.saveRules();
    expect(clientServiceMock.updateValidationRules).toHaveBeenCalledWith(
      expect.objectContaining({ minAge: 20, activeCycleYear: 2027 })
    );
  });

  it('triggers idempotent rollover after user confirmation', async () => {
    const fixture = TestBed.createComponent(ClientValidationSettingsComponent);
    const comp = fixture.componentInstance;
    fixture.detectChanges();

    comp.triggerRollover();
    await Promise.resolve();
    expect(clientServiceMock.executeRollover).toHaveBeenCalled();
  });
});
