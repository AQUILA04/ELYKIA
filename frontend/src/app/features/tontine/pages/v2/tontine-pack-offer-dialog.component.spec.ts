import { TestBed } from '@angular/core/testing';
import { DIALOG_DATA, DialogRef } from '@angular/cdk/dialog';
import { of } from 'rxjs';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { CatalogPackService } from '@features/stock/services/catalog-pack.service';
import { GestionService } from '@features/gestion/service/gestion.service';
import { TontinePackV2Service } from '../../services/tontine-pack-v2.service';
import { TontineSessionService } from '../../services/tontine-session.service';
import { TontinePackOfferDialogComponent } from './tontine-pack-offer-dialog.component';

describe('TontinePackOfferDialogComponent', () => {
  const createOffer = vi.fn().mockReturnValue(of({ id: 1, name: 'Pack' }));
  const close = vi.fn();

  beforeEach(() => {
    createOffer.mockClear();
    close.mockClear();
    TestBed.configureTestingModule({
      imports: [TontinePackOfferDialogComponent],
      providers: [
        { provide: DialogRef, useValue: { close } },
        { provide: DIALOG_DATA, useValue: null },
        { provide: TontinePackV2Service, useValue: { createOffer, previewOffer: vi.fn().mockReturnValue(of(null)) } },
        { provide: CatalogPackService, useValue: { list: () => of({ content: [] }) } },
        { provide: GestionService, useValue: { getAllAgencies: () => of([]) } },
        { provide: TontineSessionService, useValue: { getAllSessions: () => of({ data: [] }) } },
      ],
    });
  });

  function component() {
    const fixture = TestBed.createComponent(TontinePackOfferDialogComponent);
    fixture.detectChanges();
    return fixture.componentInstance;
  }

  const preview = (proposedDailyStake: number) => ({
    catalogPackId: 5, code: 'P', name: 'P', versionNumber: 1, retailValue: 40000, proposedDailyStake, lines: [],
  });

  it('suit la mise proposée tant qu’elle n’est pas saisie à la main', () => {
    const c = component();
    c.applyPreview(preview(100));
    c.applyPreview(preview(200));
    expect(c.stake).toBe(200);
    c.stake = 500;
    c.applyPreview(preview(300));
    expect(c.stake).toBe(500);
  });

  it('n’envoie que les conditions de l’offre, jamais une composition', () => {
    const c = component();
    c.sessionId.set(10);
    c.catalogPackId.set(5);
    c.packPrice = 30100;
    c.stake = 200;
    c.submit();
    expect(createOffer).toHaveBeenCalledWith({
      tontineSessionId: 10, catalogPackId: 5, packPrice: 30100, associatedDailyStake: 200,
      scopeAllAgencies: true, agencyIds: [], quota: null, enrollmentStartDate: null, enrollmentEndDate: null,
    });
    expect(close).toHaveBeenCalled();
  });

  it('refuse un prix nul sans appeler le serveur', () => {
    const c = component();
    c.sessionId.set(10);
    c.catalogPackId.set(5);
    c.packPrice = 0;
    c.submit();
    expect(createOffer).not.toHaveBeenCalled();
    expect(c.error()).toContain('prix');
  });
});
