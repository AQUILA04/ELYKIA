import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { of } from 'rxjs';
import { describe, it, expect, vi, beforeEach } from 'vitest';
import { NgxPermissionsService } from 'ngx-permissions';
import { AlertService } from '@shared/service/alert.service';
import { TontinePackV2Service } from '../../services/tontine-pack-v2.service';
import { TontinePacksCatalogComponent } from './tontine-packs-catalog.component';
import { TontineSessionService } from '../../services/tontine-session.service';
import { TontinePacksTrackingComponent } from './tontine-packs-tracking.component';
import { TontinePacksNeedsComponent } from './tontine-packs-needs.component';
import { TontinePacksDashboardComponent } from './tontine-packs-dashboard.component';

describe('Tontine Packs v2 pages', () => {
  let packService: Record<string, ReturnType<typeof vi.fn>>;
  let alerts: Record<string, ReturnType<typeof vi.fn>>;

  beforeEach(() => {
    packService = {
      listPacks: vi.fn().mockReturnValue(of({
        content: [{
          id: 1, tontineSessionId: 10, code: 'PACK-OR', name: 'Pack Or',
          scopeAllAgencies: true, agencyIds: [], retailValue: 30000, packPrice: 27000,
          discountAmount: 3000, discountPercent: 10, associatedDailyStake: 200,
          enrolledCount: 4, quota: 50, status: 'PUBLISHED', items: [],
        }],
        page: { size: 50, number: 0, totalElements: 1, totalPages: 1 },
      })),
      listTracking: vi.fn().mockReturnValue(of([{
        memberId: 1, clientId: 2, clientName: 'Ada', packId: 1, packCode: 'PACK-OR',
        packName: 'Pack Or', packPrice: 27000, availableContribution: 10000,
        projectedBalance: 22000, shortfall: 5000, progressPercent: 37, status: 'BEHIND',
      }])),
      listNeeds: vi.fn().mockReturnValue(of([{
        snapshotDate: '2027-03-01', sessionId: 10, articleId: 11, articleName: 'Riz 25kg',
        maxQty: 20, probableQty: 15, warehouseAvailable: 10, commercialTontineStock: 0,
        pendingPoQty: 0, toBuyQty: 5,
      }])),
      getDashboard: vi.fn().mockReturnValue(of({
        sessionId: 10, totalPacks: 1, publishedPacks: 1, packEnrolledMembers: 4,
        freeFormulaMembers: 12, reachedCount: 1, onTrackCount: 2, behindCount: 1,
        totalPackCommittedRevenue: 108000, totalDiscountGranted: 12000,
        estimatedTotalMargin: 20000, packs: [],
      })),
      publishPack: vi.fn().mockReturnValue(of({})),
      carryOverOffers: vi.fn().mockReturnValue(of({
        created: [{ id: 2 }],
        skipped: [{ code: 'PACK-X', name: 'Pack X', reason: 'archivé' }],
      })),
    };
    alerts = {
      showConfirmation: vi.fn().mockResolvedValue(true),
      showDeleteConfirmation: vi.fn().mockResolvedValue(true),
      showPrompt: vi.fn().mockResolvedValue('Fin'),
      showSuccess: vi.fn(),
      showWarning: vi.fn(),
      showError: vi.fn(),
    };
  });

  function setup(component: unknown) {
    TestBed.configureTestingModule({
      imports: [component as never],
      providers: [
        provideRouter([]),
        { provide: TontineSessionService, useValue: { getAllSessions: () => of({ data: [] }) } },
        { provide: TontinePackV2Service, useValue: packService },
        { provide: AlertService, useValue: alerts },
        { provide: NgxPermissionsService, useValue: { permissions$: of({}), hasPermission: () => Promise.resolve(true) } },
      ],
    });
  }

  it('TontinePacksCatalogComponent charge les packs et compte les publiés', () => {
    setup(TontinePacksCatalogComponent);
    const f = TestBed.createComponent(TontinePacksCatalogComponent);
    f.detectChanges();
    expect(f.componentInstance.packs().length).toBe(1);
    expect(f.componentInstance.publishedCount()).toBe(1);
    expect(f.componentInstance.totalEnrolled()).toBe(4);
  });

  it("La reprise d'édition signale les offres non reprises", () => {
    setup(TontinePacksCatalogComponent);
    const f = TestBed.createComponent(TontinePacksCatalogComponent);
    f.detectChanges();
    f.componentInstance.carrySource.set(10);
    f.componentInstance.carryTarget.set(11);
    f.componentInstance.carryOver();
    expect(packService['carryOverOffers']).toHaveBeenCalledWith(10, 11);
    expect(alerts['showSuccess']).toHaveBeenCalledWith('1 offre(s) reprise(s) en brouillon.');
    expect(alerts['showWarning']).toHaveBeenCalledWith('Non reprises : PACK-X (archivé)');
  });

  it('TontinePacksTrackingComponent charge les membres et compte les retards', () => {
    setup(TontinePacksTrackingComponent);
    const f = TestBed.createComponent(TontinePacksTrackingComponent);
    f.detectChanges();
    expect(f.componentInstance.countBy('BEHIND')).toBe(1);
  });

  it('TontinePacksNeedsComponent somme les quantités à acheter', () => {
    setup(TontinePacksNeedsComponent);
    const f = TestBed.createComponent(TontinePacksNeedsComponent);
    f.detectChanges();
    expect(f.componentInstance.sum('toBuyQty')).toBe(5);
  });

  it('TontinePacksDashboardComponent charge le bilan analytique', () => {
    setup(TontinePacksDashboardComponent);
    const f = TestBed.createComponent(TontinePacksDashboardComponent);
    f.detectChanges();
    expect(f.componentInstance.dashboard()?.packEnrolledMembers).toBe(4);
  });
});
