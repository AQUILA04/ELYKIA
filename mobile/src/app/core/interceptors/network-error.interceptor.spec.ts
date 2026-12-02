import { TestBed } from '@angular/core/testing';
import { HttpClientTestingModule, HttpTestingController } from '@angular/common/http/testing';
import { HTTP_INTERCEPTORS, HttpClient } from '@angular/common/http';
import { NetworkErrorHandlerInterceptor } from './network-error.interceptor';
import { HealthCheckService } from '../services/health-check.service';
import { LoggerService } from '../services/logger.service';
import { FeedbackService } from '../services/feedback.service';
import { NavController } from '@ionic/angular';
import { Router } from '@angular/router';
import { of } from 'rxjs';

describe('NetworkErrorHandlerInterceptor', () => {
  let client: HttpClient;
  let httpMock: HttpTestingController;
  let mockHealthCheckService: jasmine.SpyObj<HealthCheckService>;
  let mockRouter: { navigate: jasmine.Spy; url: string };
  let logger: { log: jasmine.Spy };
  let feedback: { warning: jasmine.Spy };
  let navCtrl: { back: jasmine.Spy };

  beforeEach(() => {
    mockHealthCheckService = jasmine.createSpyObj('HealthCheckService', ['pingBackend']);
    mockRouter = { navigate: jasmine.createSpy('navigate'), url: '/tontine/delivery-creation' };
    logger = { log: jasmine.createSpy('log') };
    feedback = { warning: jasmine.createSpy('warning').and.resolveTo('stay') };
    navCtrl = { back: jasmine.createSpy('back') };

    TestBed.configureTestingModule({
      imports: [HttpClientTestingModule],
      providers: [
        NetworkErrorHandlerInterceptor,
        { provide: HealthCheckService, useValue: mockHealthCheckService },
        { provide: Router, useValue: mockRouter },
        { provide: LoggerService, useValue: logger },
        { provide: FeedbackService, useValue: feedback },
        { provide: NavController, useValue: navCtrl },
        { provide: HTTP_INTERCEPTORS, useClass: NetworkErrorHandlerInterceptor, multi: true }
      ]
    });

    client = TestBed.inject(HttpClient);
    httpMock = TestBed.inject(HttpTestingController);
  });

  afterEach(() => {
    httpMock.verify();
  });

  const logged = () => logger.log.calls.allArgs().map((args: any[]) => args[0]).join(' | ');

  [0, 503].forEach(status => {
    it(`keeps the current page and shows one popup when a GET fails with status ${status} and the backend is down`, (done) => {
      mockHealthCheckService.pingBackend.and.returnValue(of(false));

      client.get('/api/test?secret=1').subscribe({
        next: () => fail('should not succeed'),
        error: (err) => {
          // L'erreur remonte : la page courante décide, rien ne la quitte automatiquement.
          expect(err.status).toBe(status);
          expect(mockRouter.navigate).not.toHaveBeenCalled();
          expect(feedback.warning).toHaveBeenCalledTimes(1);
          expect(feedback.warning.calls.mostRecent().args[1].title).toBe('Serveur injoignable');
          expect(logged()).toContain('GET /api/test');
          expect(logged()).not.toContain('secret=1');
          done();
        }
      });

      httpMock.expectOne('/api/test?secret=1').error(new ProgressEvent('error'), { status });
    });
  });

  it('goes back one page when the user chooses "Retour" in the popup', (done) => {
    mockHealthCheckService.pingBackend.and.returnValue(of(false));
    feedback.warning.and.resolveTo('back');

    client.get('/api/test').subscribe({
      error: () => {
        setTimeout(() => {
          expect(navCtrl.back).toHaveBeenCalledTimes(1);
          expect(mockRouter.navigate).not.toHaveBeenCalled();
          done();
        });
      }
    });

    httpMock.expectOne('/api/test').error(new ProgressEvent('error'), { status: 0 });
  });

  it('stays on the page when the user chooses "Rester ici"', (done) => {
    mockHealthCheckService.pingBackend.and.returnValue(of(false));

    client.get('/api/test').subscribe({
      error: () => {
        setTimeout(() => {
          expect(navCtrl.back).not.toHaveBeenCalled();
          done();
        });
      }
    });

    httpMock.expectOne('/api/test').error(new ProgressEvent('error'), { status: 0 });
  });

  it('opens a single popup for a burst of failing requests', (done) => {
    mockHealthCheckService.pingBackend.and.returnValue(of(false));
    let failed = 0;
    const onError = () => {
      failed++;
      if (failed === 3) {
        expect(feedback.warning).toHaveBeenCalledTimes(1);
        done();
      }
    };

    client.get('/api/a').subscribe({ error: onError });
    client.get('/api/b').subscribe({ error: onError });
    client.get('/api/c').subscribe({ error: onError });
    httpMock.expectOne('/api/a').error(new ProgressEvent('error'), { status: 0 });
    httpMock.expectOne('/api/b').error(new ProgressEvent('error'), { status: 0 });
    httpMock.expectOne('/api/c').error(new ProgressEvent('error'), { status: 0 });
  });

  it('shows no popup on the login screen', (done) => {
    mockHealthCheckService.pingBackend.and.returnValue(of(false));
    mockRouter.url = '/login';

    client.get('/api/test').subscribe({
      error: () => {
        expect(feedback.warning).not.toHaveBeenCalled();
        done();
      }
    });

    httpMock.expectOne('/api/test').error(new ProgressEvent('error'), { status: 0 });
  });

  it('shows no popup when the device already knows it is offline', (done) => {
    mockHealthCheckService.pingBackend.and.returnValue(of(false));
    spyOnProperty(window.navigator, 'onLine', 'get').and.returnValue(false);

    client.get('/api/test').subscribe({
      error: () => {
        expect(feedback.warning).not.toHaveBeenCalled();
        done();
      }
    });

    httpMock.expectOne('/api/test').error(new ProgressEvent('error'), { status: 0 });
  });

  it('propagates the error of a write (POST) without popup or navigation, so it can be saved offline', (done) => {
    client.post('/api/test', {}).subscribe({
      next: () => fail('should not succeed'),
      error: (err) => {
        expect(err.status).toBe(0);
        expect(mockHealthCheckService.pingBackend).not.toHaveBeenCalled();
        expect(feedback.warning).not.toHaveBeenCalled();
        expect(mockRouter.navigate).not.toHaveBeenCalled();
        expect(logged()).toContain('POST /api/test');
        done();
      }
    });

    httpMock.expectOne('/api/test').error(new ProgressEvent('error'), { status: 0 });
  });

  it('should NOT show a popup when status is 0 but backend is actually online (transient error)', (done) => {
    mockHealthCheckService.pingBackend.and.returnValue(of(true));

    client.get('/api/test').subscribe({
      next: () => fail('should not succeed'),
      error: (err) => {
        expect(err.status).toBe(0);
        expect(mockHealthCheckService.pingBackend).toHaveBeenCalled();
        expect(feedback.warning).not.toHaveBeenCalled();
        expect(mockRouter.navigate).not.toHaveBeenCalled();
        done();
      }
    });

    httpMock.expectOne('/api/test').error(new ProgressEvent('error'), { status: 0 });
  });

  it('should NOT call pingBackend for non-network errors (e.g. 404)', (done) => {
    client.get('/api/test').subscribe({
      next: () => fail('should not succeed'),
      error: (err) => {
        expect(err.status).toBe(404);
        expect(mockHealthCheckService.pingBackend).not.toHaveBeenCalled();
        expect(feedback.warning).not.toHaveBeenCalled();
        expect(mockRouter.navigate).not.toHaveBeenCalled();
        done();
      }
    });

    httpMock.expectOne('/api/test').flush('Not Found', { status: 404, statusText: 'Not Found' });
  });

  it('should NOT recurse when the health-check endpoint itself returns status 0', (done) => {
    // This verifies the infinite-loop guard: the interceptor must skip /actuator/health
    client.get('/actuator/health').subscribe({
      next: () => fail('should not succeed'),
      error: (err) => {
        expect(err.status).toBe(0);
        // pingBackend must NOT be called; otherwise we'd recurse infinitely.
        expect(mockHealthCheckService.pingBackend).not.toHaveBeenCalled();
        expect(feedback.warning).not.toHaveBeenCalled();
        done();
      }
    });

    httpMock.expectOne('/actuator/health').error(new ProgressEvent('error'), { status: 0 });
  });
});
