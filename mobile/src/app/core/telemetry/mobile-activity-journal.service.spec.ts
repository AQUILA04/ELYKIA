import { TestBed } from '@angular/core/testing';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { HTTP_INTERCEPTORS, HttpClient, provideHttpClient, withInterceptorsFromDi } from '@angular/common/http';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { MOBILE_ACTIVITY_LOG_PATH, MobileActivityJournalService } from './mobile-activity-journal.service';
import { MobileActivityQueueRepository } from './mobile-activity-queue.repository';
import { MobileTelemetryContextService } from './mobile-telemetry-context.service';
import { MobileTelemetryInterceptor } from './mobile-telemetry.interceptor';
import { DatabaseService } from '../services/database.service';
import { AuthService } from '../services/auth.service';
import { DeviceIdentityService } from '../services/device-identity.service';

describe('MobileActivityJournalService & MobileTelemetryInterceptor', () => {
  let journal: MobileActivityJournalService;
  let queueRepo: MobileActivityQueueRepository;
  let httpMock: HttpTestingController;
  let http: HttpClient;
  let authStub: {
    currentUser: { username: string; accessToken: string } | null;
    refreshAccessToken: ReturnType<typeof vi.fn>;
  };

  beforeEach(() => {
    authStub = {
      currentUser: { username: 'com001', accessToken: 'jwt-test' },
      refreshAccessToken: vi.fn().mockResolvedValue(false),
    };

    TestBed.configureTestingModule({
      providers: [
        provideHttpClient(withInterceptorsFromDi()),
        provideHttpClientTesting(),
        MobileActivityJournalService,
        MobileActivityQueueRepository,
        MobileTelemetryContextService,
        { provide: DatabaseService, useValue: { getDb: () => null } },
        { provide: AuthService, useValue: authStub },
        {
          provide: DeviceIdentityService,
          useValue: {
            getCachedDeviceId: () => 'dev-test-1',
            getDeviceIdentity: () =>
              Promise.resolve({
                deviceId: 'dev-test-1',
                deviceLabel: 'Test',
                platform: 'web',
                model: 'web',
                appVersion: '3.20.0',
              }),
          },
        },
        { provide: HTTP_INTERCEPTORS, useClass: MobileTelemetryInterceptor, multi: true },
      ],
    });

    journal = TestBed.inject(MobileActivityJournalService);
    queueRepo = TestBed.inject(MobileActivityQueueRepository);
    httpMock = TestBed.inject(HttpTestingController);
    http = TestBed.inject(HttpClient);
  });

  afterEach(() => {
    journal.ngOnDestroy();
    httpMock.verify();
  });

  it('queues offline events and flushes them in batch with Authorization and correlation headers', async () => {
    journal.bindUser('com001', 'PROMOTER');
    await new Promise((r) => setTimeout(r, 0));

    journal.track('RECOVERY_RECORDED', 'BUSINESS', {
      entityType: 'RECOVERY',
      entityUid: 'rec-1',
      offline: true,
      amount: 5000,
    });
    await new Promise((r) => setTimeout(r, 0));

    const flushPromise = journal.flush(true);
    await new Promise((r) => setTimeout(r, 0));

    const req = httpMock.expectOne((r) => r.url.includes(MOBILE_ACTIVITY_LOG_PATH));
    expect(req.request.method).toBe('POST');
    expect(req.request.headers.get('Authorization')).toBe('Bearer jwt-test');
    expect(req.request.headers.get('X-Elykia-Device-Id')).toBe('dev-test-1');
    expect(req.request.body.events).toHaveLength(1);
    expect(req.request.body.events[0].eventType).toBe('RECOVERY_RECORDED');
    expect(req.request.body.events[0].offline).toBe(true);
    req.flush({ data: { accepted: 1, received: 1 } });

    await flushPromise;
    expect(await queueRepo.countPending('com001')).toBe(0);
  });

  it('refreshes token silently once on 401 and preserves queued offline events if refresh fails', async () => {
    journal.bindUser('com001', 'PROMOTER');
    await new Promise((r) => setTimeout(r, 0));

    journal.track('DISTRIBUTION_CREATED', 'BUSINESS', {
      entityType: 'DISTRIBUTION',
      entityUid: 'dist-1',
      offline: true,
    });
    await new Promise((r) => setTimeout(r, 0));

    // Cas 1 : 401 + refresh échoue -> l'événement DOIT rester en file locale
    authStub.refreshAccessToken.mockResolvedValueOnce(false);
    const failedFlush = journal.flush(true);
    await new Promise((r) => setTimeout(r, 0));

    const req401 = httpMock.expectOne((r) => r.url.includes(MOBILE_ACTIVITY_LOG_PATH));
    req401.flush({ code: 'UNAUTHORIZED' }, { status: 401, statusText: 'Unauthorized' });
    await failedFlush;

    expect(authStub.refreshAccessToken).toHaveBeenCalledTimes(1);
    expect(await queueRepo.countPending('com001')).toBe(1);

    // Cas 2 : 401 + refresh réussit -> rejeu immédiat avec le nouveau jeton et purge
    authStub.refreshAccessToken.mockImplementationOnce(async () => {
      authStub.currentUser = { username: 'com001', accessToken: 'jwt-renewed' };
      return true;
    });

    const retryFlush = journal.flush(true);
    await new Promise((r) => setTimeout(r, 0));
    const reqFirst = httpMock.expectOne((r) => r.url.includes(MOBILE_ACTIVITY_LOG_PATH));
    expect(reqFirst.request.headers.get('Authorization')).toBe('Bearer jwt-test');
    reqFirst.flush({ code: 'UNAUTHORIZED' }, { status: 401, statusText: 'Unauthorized' });

    await new Promise((r) => setTimeout(r, 0));
    const reqRetry = httpMock.expectOne((r) => r.url.includes(MOBILE_ACTIVITY_LOG_PATH));
    expect(reqRetry.request.headers.get('Authorization')).toBe('Bearer jwt-renewed');
    reqRetry.flush({ data: { accepted: 1, received: 1 } });

    await retryFlush;
    expect(await queueRepo.countPending('com001')).toBe(0);
  });

  it('does not trigger recursive HTTP_ERROR logging on activity-logs endpoint', () => {
    const trackSpy = vi.spyOn(journal, 'track');
    http.post(MOBILE_ACTIVITY_LOG_PATH, { events: [] }).subscribe({ error: () => undefined });
    const req = httpMock.expectOne(MOBILE_ACTIVITY_LOG_PATH);
    req.flush('err', { status: 500, statusText: 'Server Error' });

    expect(trackSpy).not.toHaveBeenCalled();
  });

  it('adds correlation headers and tracks HTTP_ERROR on business endpoints', () => {
    const trackSpy = vi.spyOn(journal, 'track');
    http.get('/api/v1/clients/42').subscribe({ error: () => undefined });
    const req = httpMock.expectOne('/api/v1/clients/42');
    expect(req.request.headers.get('X-Elykia-Device-Id')).toBe('dev-test-1');
    expect(req.request.headers.get('X-Request-Id')).toBeTruthy();
    req.flush('fail', { status: 503, statusText: 'Service Unavailable' });

    expect(trackSpy).toHaveBeenCalledWith(
      'HTTP_ERROR',
      'ERROR',
      expect.objectContaining({ httpStatus: 503, path: '/api/v1/clients/:id' }),
    );
  });

  const tick = () => new Promise((r) => setTimeout(r, 0));
  const nextSend = () => httpMock.expectOne((r) => r.url.includes(MOBILE_ACTIVITY_LOG_PATH));

  async function queueTwo(): Promise<void> {
    journal.bindUser('com001', 'PROMOTER');
    await tick();
    journal.track('RECOVERY_RECORDED', 'BUSINESS', { entityUid: 'poison' });
    journal.track('RECOVERY_RECORDED', 'BUSINESS', { entityUid: 'sain' });
    await tick();
  }

  it.each([400, 500])('isole l’événement refusé (%i) au lieu de bloquer la file', async (status) => {
    await queueTwo();
    const flush = journal.flush(true);
    await tick();
    nextSend().flush('ko', { status, statusText: 'ko' });
    await tick();
    nextSend().flush('ko', { status, statusText: 'ko' });
    await tick();
    nextSend().flush({ data: {} });
    await flush;

    expect(await queueRepo.countPending('com001')).toBe(0);
  });

  it('garde tout quand le serveur échoue sur chaque événement', async () => {
    await queueTwo();
    const flush = journal.flush(true);
    for (let i = 0; i < 3; i++) {
      await tick();
      nextSend().flush('ko', { status: 500, statusText: 'ko' });
    }
    await flush;

    expect(await queueRepo.countPending('com001')).toBe(2);
  });

  it('rend la main à la déconnexion même si le serveur ne répond pas', async () => {
    await queueTwo();
    await journal.flushWithin(10);

    nextSend().flush({ data: {} });
    await tick();
  });

  it('ne journalise ni le ping de santé ni deux fois le même échec', () => {
    const trackSpy = vi.spyOn(journal, 'track');
    for (const url of ['/actuator/health', '/api/v1/clients/1', '/api/v1/clients/2']) {
      http.get(url).subscribe({ error: () => undefined });
      httpMock.expectOne(url).flush('ko', { status: 503, statusText: 'ko' });
    }

    expect(trackSpy).toHaveBeenCalledTimes(1);
  });
});
