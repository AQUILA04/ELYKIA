import type { Mock, MockedObject } from "vitest";
import { TestBed } from '@angular/core/testing';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { HTTP_INTERCEPTORS, HttpClient, provideHttpClient, withInterceptorsFromDi } from '@angular/common/http';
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
    let mockHealthCheckService: MockedObject<HealthCheckService>;
    let mockRouter: { navigate: Mock; url: string };
    let logger: { log: Mock };
    let feedback: { warning: Mock };
    let navCtrl: { back: Mock };

    beforeEach(() => {
        mockHealthCheckService = {
            pingBackend: vi.fn().mockName("HealthCheckService.pingBackend")
        } as unknown as MockedObject<HealthCheckService>;
        mockRouter = { navigate: vi.fn().mockName("Router.navigate"), url: '/tontine/delivery-creation' };
        logger = { log: vi.fn().mockName("LoggerService.log") };
        feedback = { warning: vi.fn().mockName("FeedbackService.warning").mockResolvedValue('stay') };
        navCtrl = { back: vi.fn().mockName("NavController.back") };

        TestBed.configureTestingModule({
            imports: [],
            providers: [
                provideHttpClient(withInterceptorsFromDi()),
                provideHttpClientTesting(),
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

    const logged = () => logger.log.mock.calls.map((args: any[]) => args[0]).join(' | ');

    const failureOf = (request: () => ReturnType<HttpClient['get']>): Promise<any> =>
        new Promise((resolve) => {
            request().subscribe({
                next: () => expect.fail('should not succeed'),
                error: (err) => resolve(err)
            });
        });

    [0, 503].forEach(status => {
        it(`keeps the current page and shows one popup when a GET fails with status ${status} and the backend is down`, async () => {
            mockHealthCheckService.pingBackend.mockReturnValue(of(false));

            const failure = failureOf(() => client.get('/api/test?secret=1'));
            httpMock.expectOne('/api/test?secret=1').error(new ProgressEvent('error'), { status });
            const err = await failure;

            // L'erreur remonte : la page courante décide, rien ne la quitte automatiquement.
            expect(err.status).toBe(status);
            expect(mockRouter.navigate).not.toHaveBeenCalled();
            expect(feedback.warning).toHaveBeenCalledTimes(1);
            expect(feedback.warning.mock.lastCall![1].title).toBe('Serveur injoignable');
            expect(logged()).toContain('GET /api/test');
            expect(logged()).not.toContain('secret=1');
        });
    });

    it('goes back one page when the user chooses "Retour" in the popup', async () => {
        mockHealthCheckService.pingBackend.mockReturnValue(of(false));
        feedback.warning.mockResolvedValue('back');

        const failure = failureOf(() => client.get('/api/test'));
        httpMock.expectOne('/api/test').error(new ProgressEvent('error'), { status: 0 });
        await failure;
        await new Promise((r) => setTimeout(r, 0));

        expect(navCtrl.back).toHaveBeenCalledTimes(1);
        expect(mockRouter.navigate).not.toHaveBeenCalled();
    });

    it('stays on the page when the user chooses "Rester ici"', async () => {
        mockHealthCheckService.pingBackend.mockReturnValue(of(false));

        const failure = failureOf(() => client.get('/api/test'));
        httpMock.expectOne('/api/test').error(new ProgressEvent('error'), { status: 0 });
        await failure;
        await new Promise((r) => setTimeout(r, 0));

        expect(navCtrl.back).not.toHaveBeenCalled();
    });

    it('opens a single popup for a burst of failing requests', async () => {
        mockHealthCheckService.pingBackend.mockReturnValue(of(false));

        const failures = Promise.all([
            failureOf(() => client.get('/api/a')),
            failureOf(() => client.get('/api/b')),
            failureOf(() => client.get('/api/c'))
        ]);
        httpMock.expectOne('/api/a').error(new ProgressEvent('error'), { status: 0 });
        httpMock.expectOne('/api/b').error(new ProgressEvent('error'), { status: 0 });
        httpMock.expectOne('/api/c').error(new ProgressEvent('error'), { status: 0 });
        await failures;

        expect(feedback.warning).toHaveBeenCalledTimes(1);
    });

    it('shows no popup on the login screen', async () => {
        mockHealthCheckService.pingBackend.mockReturnValue(of(false));
        mockRouter.url = '/login';

        const failure = failureOf(() => client.get('/api/test'));
        httpMock.expectOne('/api/test').error(new ProgressEvent('error'), { status: 0 });
        await failure;

        expect(feedback.warning).not.toHaveBeenCalled();
    });

    it('shows no popup when the device already knows it is offline', async () => {
        mockHealthCheckService.pingBackend.mockReturnValue(of(false));
        vi.spyOn(window.navigator, 'onLine', 'get').mockReturnValue(false);

        const failure = failureOf(() => client.get('/api/test'));
        httpMock.expectOne('/api/test').error(new ProgressEvent('error'), { status: 0 });
        await failure;

        expect(feedback.warning).not.toHaveBeenCalled();
    });

    it('propagates the error of a write (POST) without popup or navigation, so it can be saved offline', async () => {
        const failure = failureOf(() => client.post('/api/test', {}));
        httpMock.expectOne('/api/test').error(new ProgressEvent('error'), { status: 0 });
        const err = await failure;

        expect(err.status).toBe(0);
        expect(mockHealthCheckService.pingBackend).not.toHaveBeenCalled();
        expect(feedback.warning).not.toHaveBeenCalled();
        expect(mockRouter.navigate).not.toHaveBeenCalled();
        expect(logged()).toContain('POST /api/test');
    });

    it('should NOT show a popup when status is 0 but backend is actually online (transient error)', async () => {
        mockHealthCheckService.pingBackend.mockReturnValue(of(true));

        const failure = failureOf(() => client.get('/api/test'));
        httpMock.expectOne('/api/test').error(new ProgressEvent('error'), { status: 0 });
        const err = await failure;

        expect(err.status).toBe(0);
        expect(mockHealthCheckService.pingBackend).toHaveBeenCalled();
        expect(feedback.warning).not.toHaveBeenCalled();
        expect(mockRouter.navigate).not.toHaveBeenCalled();
    });

    it('should NOT call pingBackend for non-network errors (e.g. 404)', async () => {
        const failure = failureOf(() => client.get('/api/test'));
        httpMock.expectOne('/api/test').flush('Not Found', { status: 404, statusText: 'Not Found' });
        const err = await failure;

        expect(err.status).toBe(404);
        expect(mockHealthCheckService.pingBackend).not.toHaveBeenCalled();
        expect(feedback.warning).not.toHaveBeenCalled();
        expect(mockRouter.navigate).not.toHaveBeenCalled();
    });

    it('should NOT recurse when the health-check endpoint itself returns status 0', async () => {
        // This verifies the infinite-loop guard: the interceptor must skip /actuator/health
        const failure = failureOf(() => client.get('/actuator/health'));
        httpMock.expectOne('/actuator/health').error(new ProgressEvent('error'), { status: 0 });
        const err = await failure;

        expect(err.status).toBe(0);
        // pingBackend must NOT be called; otherwise we'd recurse infinitely.
        expect(mockHealthCheckService.pingBackend).not.toHaveBeenCalled();
        expect(feedback.warning).not.toHaveBeenCalled();
    });
});
