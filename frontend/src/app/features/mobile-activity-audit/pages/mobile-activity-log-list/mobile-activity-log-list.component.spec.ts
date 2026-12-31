import { TestBed } from '@angular/core/testing';
import { of } from 'rxjs';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { AlertService } from '@shared/service/alert.service';
import { MobileActivityLogListComponent } from './mobile-activity-log-list.component';
import { MobileActivityAuditService } from '../../services/mobile-activity-audit.service';

describe('MobileActivityLogListComponent', () => {
  const searchMock = vi.fn();
  const summaryMock = vi.fn();
  const sessionTimelineMock = vi.fn();
  const alertMock = { showSuccess: vi.fn(), showError: vi.fn() };

  beforeEach(async () => {
    searchMock.mockReset().mockReturnValue(
      of({
        content: [
          {
            id: 1,
            eventId: 'ev-1',
            occurredAt: '2026-12-31T08:00:00Z',
            source: 'MOBILE_APP',
            category: 'BUSINESS',
            eventType: 'RECOVERY_RECORDED',
            username: 'com001',
            actorProfil: 'PROMOTER',
            offline: true,
            sessionId: 'sess-1',
          },
        ],
        totalElements: 1,
        totalPages: 1,
        size: 50,
        number: 0,
      }),
    );
    summaryMock.mockReset().mockReturnValue(
      of({
        totalEvents: 1,
        errorCount: 0,
        syncErrorCount: 0,
        authFailureCount: 0,
        offlineEventCount: 1,
        uniqueUsers: 1,
        uniqueDevices: 1,
        uniqueSessions: 1,
      }),
    );
    sessionTimelineMock.mockReset().mockReturnValue(of([]));

    await TestBed.configureTestingModule({
      imports: [MobileActivityLogListComponent],
      providers: [
        {
          provide: MobileActivityAuditService,
          useValue: {
            search: searchMock,
            summary: summaryMock,
            sessionTimeline: sessionTimelineMock,
          },
        },
        { provide: AlertService, useValue: alertMock },
      ],
    }).compileComponents();
  });

  it('loads events and KPIs on init and applies RM and offline presets', () => {
    const fixture = TestBed.createComponent(MobileActivityLogListComponent);
    const comp = fixture.componentInstance;
    fixture.detectChanges();

    expect(comp.rows).toHaveLength(1);
    expect(comp.summary?.offlineEventCount).toBe(1);

    comp.applyPreset('rm');
    expect(comp.filters.actorProfil).toBe('RECOVERY_MANAGER');

    comp.applyPreset('offline');
    expect(comp.offlineFilter).toBe('true');
    expect(searchMock).toHaveBeenLastCalledWith(
      expect.objectContaining({ offline: true }),
      0,
      50,
    );

    comp.ngOnDestroy();
  });

  it('opens session timeline drawer for a row with sessionId', () => {
    const fixture = TestBed.createComponent(MobileActivityLogListComponent);
    const comp = fixture.componentInstance;
    fixture.detectChanges();

    comp.openSession(comp.rows[0]);
    expect(comp.showSessionPanel).toBe(true);
    expect(sessionTimelineMock).toHaveBeenCalledWith('sess-1', expect.any(String), expect.any(String));

    comp.onSingleEventTypeChange('RM_FIELD_VISIT_RECORDED');
    expect(comp.selectedEventTypes).toEqual(['RM_FIELD_VISIT_RECORDED']);

    comp.filterBySession(comp.rows[0]);
    expect(comp.filters.sessionId).toBe('sess-1');
    expect(comp.selected).toBeNull();

    comp.ngOnDestroy();
  });

  it('fait avancer la fenêtre à l’actualisation sans perdre la plage choisie', () => {
    vi.useFakeTimers();
    vi.setSystemTime(new Date('2026-12-31T08:00:00Z'));
    const fixture = TestBed.createComponent(MobileActivityLogListComponent);
    const comp = fixture.componentInstance;
    fixture.detectChanges();
    comp.setRangePreset('24h');

    vi.setSystemTime(new Date('2026-12-31T09:00:00Z'));
    fixture.nativeElement.querySelector('.btn-refresh').click();

    expect(comp.filters.from).toBe('2026-12-30T09:00:00.000Z');
    expect(comp.filters.to).toBe('2026-12-31T09:00:00.000Z');
    comp.ngOnDestroy();
    vi.useRealTimers();
  });
});
