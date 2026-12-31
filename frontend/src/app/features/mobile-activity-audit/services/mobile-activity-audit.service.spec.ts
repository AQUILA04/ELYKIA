import { TestBed } from '@angular/core/testing';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { provideHttpClient } from '@angular/common/http';
import { afterEach, beforeEach, describe, expect, it } from 'vitest';
import { MobileActivityAuditService } from './mobile-activity-audit.service';

describe('MobileActivityAuditService', () => {
  let service: MobileActivityAuditService;
  let httpMock: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [provideHttpClient(), provideHttpClientTesting(), MobileActivityAuditService],
    });
    service = TestBed.inject(MobileActivityAuditService);
    httpMock = TestBed.inject(HttpTestingController);
  });

  afterEach(() => {
    httpMock.verify();
  });

  it('sends search query parameters including username, actorProfil and offline flag', () => {
    let resultCount = -1;
    service
      .search({ username: 'com001', actorProfil: 'PROMOTER', offline: true, eventType: ['RECOVERY_RECORDED'] }, 1, 25)
      .subscribe((page) => {
        resultCount = page.totalElements;
      });

    const req = httpMock.expectOne((r) => r.url.endsWith('/api/v1/mobile-activity-logs'));
    expect(req.request.params.get('username')).toBe('com001');
    expect(req.request.params.get('actorProfil')).toBe('PROMOTER');
    expect(req.request.params.get('offline')).toBe('true');
    expect(req.request.params.getAll('eventType')).toEqual(['RECOVERY_RECORDED']);
    expect(req.request.params.get('page')).toBe('1');
    expect(req.request.params.get('size')).toBe('25');

    req.flush({ data: { content: [], totalElements: 7, totalPages: 1, size: 25, number: 1 } });
    expect(resultCount).toBe(7);
  });

  it('fetches summary and session timeline', () => {
    let total = 0;
    service.summary({ actorProfil: 'RECOVERY_MANAGER' }).subscribe((s) => {
      total = s.totalEvents;
    });
    const sumReq = httpMock.expectOne((r) => r.url.endsWith('/api/v1/mobile-activity-logs/summary'));
    expect(sumReq.request.params.get('actorProfil')).toBe('RECOVERY_MANAGER');
    sumReq.flush({ data: { totalEvents: 12, errorCount: 1, syncErrorCount: 0, authFailureCount: 0, offlineEventCount: 5, uniqueUsers: 2, uniqueDevices: 2, uniqueSessions: 3 } });
    expect(total).toBe(12);

    let timelineLen = 0;
    service.sessionTimeline('sess-abc').subscribe((events) => {
      timelineLen = events.length;
    });
    const tlReq = httpMock.expectOne((r) => r.url.includes('/api/v1/mobile-activity-logs/sessions/sess-abc'));
    expect(tlReq.request.params.get('limit')).toBe('500');
    tlReq.flush({ data: [{ id: 1, eventId: 'e-1', occurredAt: '2026-12-31T08:00:00Z' }] });
    expect(timelineLen).toBe(1);
  });
});
