import { TestBed } from '@angular/core/testing';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { provideHttpClient } from '@angular/common/http';
import { afterEach, beforeEach, describe, expect, it } from 'vitest';
import { TONTINE_ROUTES } from './tontine.routes';
import { of, throwError } from 'rxjs';
import { TontineV2Service, fcfa, runTontineBusyRequest } from './tontine-v2.service';

describe('TontineV2Service & TONTINE_ROUTES', () => {
  let service: TontineV2Service;
  let http: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [provideHttpClient(), provideHttpClientTesting()],
    });
    service = TestBed.inject(TontineV2Service);
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => {
    http.verify();
  });

  it('exposes all 15 redesigned screens plus legacy redirects', () => {
    const paths = TONTINE_ROUTES.map((r) => r.path);
    expect(paths).toContain('');
    expect(paths).toContain('sessions');
    expect(paths).toContain('members');
    expect(paths).toContain('members/:id');
    expect(paths).toContain('enroll');
    expect(paths).toContain('collections');
    expect(paths).toContain('collections/new');
    expect(paths).toContain('carnets');
    expect(paths).toContain('society-share');
    expect(paths).toContain('orders');
    expect(paths).toContain('handovers');
    expect(paths).toContain('inbox');
    expect(paths).toContain('closure');
    expect(paths).toContain('settings');
    expect(paths).toContain('admin-tools');
    // Legacy redirects
    expect(TONTINE_ROUTES.find((r) => r.path === 'collectes')?.redirectTo).toBe('collections');
    expect(TONTINE_ROUTES.find((r) => r.path === 'livraisons')?.redirectTo).toBe('orders');
    expect(TONTINE_ROUTES.find((r) => r.path === 'doublons')?.redirectTo).toBe('inbox');
    expect(TONTINE_ROUTES.find((r) => r.path === 'reset-collectes')?.redirectTo).toBe('admin-tools');
  });

  it('calls /api/v2/tontine/dashboard with period and optional sessionId', () => {
    service.dashboard(12, 'WEEK').subscribe();
    const req = http.expectOne((r) => r.url.endsWith('/api/v2/tontine/dashboard'));
    expect(req.request.method).toBe('GET');
    expect(req.request.params.get('period')).toBe('WEEK');
    expect(req.request.params.get('sessionId')).toBe('12');
    req.flush({});
  });

  it('calls two-date collection creation and receipt verification endpoints', () => {
    service.recordCollection({
      memberId: 5,
      amount: 2000,
      cotisationDate: '2026-06-08',
      receivedOn: '2026-06-10',
      reference: 'WEB-1',
    }).subscribe();
    const post = http.expectOne((r) => r.url.endsWith('/api/v2/tontine/collections'));
    expect(post.request.method).toBe('POST');
    expect(post.request.body.cotisationDate).toBe('2026-06-08');
    expect(post.request.body.receivedOn).toBe('2026-06-10');
    post.flush({ id: 99 });

    service.verifyCollectionReceipt('ELY-1234-5678').subscribe();
    const verify = http.expectOne((r) => r.url.endsWith('/api/v2/tontine/collections/verify'));
    expect(verify.request.params.get('code')).toBe('ELY-1234-5678');
    verify.flush({ found: true, message: 'OK' });
  });

  it('calls settle-without-delivery, order batch validation, and session closure endpoints', () => {
    service.settleMemberWithoutDelivery(7, 'Déménagement').subscribe();
    const settle = http.expectOne((r) => r.url.endsWith('/api/v2/tontine/members/7/settle-without-delivery'));
    expect(settle.request.body).toEqual({ reason: 'Déménagement' });
    settle.flush({});

    service.validateOrdersBatch([10, 11]).subscribe();
    const batch = http.expectOne((r) => r.url.endsWith('/api/v2/tontine/orders/validate-batch'));
    expect(batch.request.body).toEqual({ deliveryIds: [10, 11] });
    batch.flush({ count: 2 });

    service.reopenSession(3, 'Correction ADM', true).subscribe();
    const reopen = http.expectOne((r) => r.url.endsWith('/api/v2/tontine/sessions/3/reopen'));
    expect(reopen.request.body).toEqual({ reason: 'Correction ADM', confirmAfterDeliveries: true });
    reopen.flush({});
  });

  it('formats FCFA cleanly', () => {
    expect(fcfa(12500)).toContain('12');
    expect(fcfa(12500)).toContain('500 F');
    expect(fcfa(null)).toBe('0 F');
  });

  it('runs a busy request through success and error alerts', () => {
    const busy = { value: false, set(v: boolean) { this.value = v; } };
    const alerts = {
      success: '',
      error: '',
      showSuccess(message: string) { this.success = message; },
      showError(message: string) { this.error = message; },
    };
    let reloaded = false;
    runTontineBusyRequest(busy, alerts, of({ count: 2 }), (res) => `${res.count} ok`, 'refus', () => {
      reloaded = true;
    });
    expect(busy.value).toBe(false);
    expect(alerts.success).toBe('2 ok');
    expect(reloaded).toBe(true);

    runTontineBusyRequest(busy, alerts, throwError(() => ({ error: { message: 'interdit' } })), 'ok', 'refus');
    expect(busy.value).toBe(false);
    expect(alerts.error).toBe('interdit');
  });
});
