import { TestBed } from '@angular/core/testing';
import { of } from 'rxjs';
import { describe, it, expect, vi, beforeEach } from 'vitest';
import { provideRouter } from '@angular/router';
import { AlertService } from '@shared/service/alert.service';
import { GestionService } from '@features/gestion/service/gestion.service';
import { ClientService } from '../service/client.service';
import { ClientArchiveComponent } from './client-archive.component';

describe('ClientArchiveComponent', () => {
  const preview = {
    agencyId: 3,
    dormantCount: 2,
    archivableCount: 1,
    protectedByOngoingOpsCount: 1,
    items: [
      { clientId: 1, fullName: 'A B', archivable: true, blockers: [] },
      { clientId: 2, fullName: 'C D', archivable: false, blockers: ['Crédit en cours'] },
    ],
  };
  let clientService: { getArchivePreview: ReturnType<typeof vi.fn>; archiveAgencyDormants: ReturnType<typeof vi.fn>; exportArchivePreview: ReturnType<typeof vi.fn> };
  let alerts: { showConfirmation: ReturnType<typeof vi.fn>; showSuccess: ReturnType<typeof vi.fn>; showError: ReturnType<typeof vi.fn>; showWarning: ReturnType<typeof vi.fn> };

  beforeEach(() => {
    clientService = {
      getArchivePreview: vi.fn().mockReturnValue(of(preview)),
      archiveAgencyDormants: vi.fn().mockReturnValue(of({ archivedCount: 1, skippedWithOngoingOperationsCount: 1 })),
      exportArchivePreview: vi.fn(),
    };
    alerts = {
      showConfirmation: vi.fn().mockResolvedValue(true),
      showSuccess: vi.fn(),
      showError: vi.fn(),
      showWarning: vi.fn(),
    };
    TestBed.configureTestingModule({
      imports: [ClientArchiveComponent],
      providers: [
        provideRouter([]),
        { provide: ClientService, useValue: clientService },
        { provide: AlertService, useValue: alerts },
        { provide: GestionService, useValue: { getAllAgencies: () => of([{ id: 3, name: 'Lomé' }]) } },
      ],
    });
  });

  it('charge les agences et la prévisualisation', () => {
    const fixture = TestBed.createComponent(ClientArchiveComponent);
    fixture.detectChanges();
    expect(fixture.componentInstance.agencies().length).toBe(1);
    fixture.componentInstance.agencyId.set(3);
    fixture.componentInstance.loadPreview();
    expect(clientService.getArchivePreview).toHaveBeenCalledWith(3);
    expect(fixture.componentInstance.preview()?.archivableCount).toBe(1);
  });

  it("oublie la prévisualisation quand l'agence change", () => {
    const fixture = TestBed.createComponent(ClientArchiveComponent);
    fixture.detectChanges();
    fixture.componentInstance.agencyId.set(3);
    fixture.componentInstance.loadPreview();
    fixture.componentInstance.onAgencyChange(4);
    expect(fixture.componentInstance.preview()).toBeNull();
    expect(fixture.componentInstance.agencyId()).toBe(4);
  });

  it("archive uniquement après confirmation", async () => {
    const fixture = TestBed.createComponent(ClientArchiveComponent);
    fixture.detectChanges();
    fixture.componentInstance.agencyId.set(3);
    fixture.componentInstance.loadPreview();
    await fixture.componentInstance.confirmArchive();
    expect(clientService.archiveAgencyDormants).toHaveBeenCalledWith(3);
    alerts.showConfirmation.mockResolvedValue(false);
    clientService.archiveAgencyDormants.mockClear();
    await fixture.componentInstance.confirmArchive();
    expect(clientService.archiveAgencyDormants).not.toHaveBeenCalled();
  });
});
