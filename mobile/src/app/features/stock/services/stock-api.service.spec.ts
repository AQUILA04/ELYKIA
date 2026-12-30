import { provideHttpClient, withInterceptorsFromDi } from '@angular/common/http';
import { TestBed } from '@angular/core/testing';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { StockApiService } from './stock-api.service';
import { AuthService } from '../../../core/services/auth.service';
import { DatabaseService } from '../../../core/services/database.service';
import { environment } from '../../../../environments/environment';

describe('StockApiService', () => {
  let service: StockApiService;
  let httpMock: HttpTestingController;

  const mockAuth = { currentUser: { username: 'commercial1' } };
  const serverIds: Record<string, number> = { '0192f3a1-7c2e-7abc-8def-000000000001': 77 };
  const mockDatabase = {
    query: async (_sql: string, values: string[]) => ({
      values: serverIds[values[0]] ? [{ serverId: serverIds[values[0]] }] : []
    })
  };

  beforeEach(() => {
    TestBed.configureTestingModule({
      imports: [],
      providers: [
        provideHttpClient(withInterceptorsFromDi()),
        provideHttpClientTesting(),
        StockApiService,
        { provide: AuthService, useValue: mockAuth },
        { provide: DatabaseService, useValue: mockDatabase }
      ]
    });
    service = TestBed.inject(StockApiService);
    httpMock = TestBed.inject(HttpTestingController);
  });

  afterEach(() => {
    httpMock.verify();
  });

  it('should be created', () => {
    expect(service).toBeTruthy();
  });

  it('sends the server article id, never a number read from the local uid', async () => {
    service.createStandardRequest([{ article: { id: '0192f3a1-7c2e-7abc-8def-000000000001' }, quantity: 1 } as any]).subscribe();
    await new Promise(resolve => setTimeout(resolve));

    const req = httpMock.expectOne(`${environment.apiUrl}/api/v2/commercial-stock-requests`);
    expect(req.request.body.items).toEqual([{ articleId: 77, quantity: 1 }]);
    req.flush({});
  });

  it('sends nothing when an article is unknown to the server', async () => {
    let failure = '';
    service.createStandardRequest([{ article: { id: '0192f3a1-unknown' }, quantity: 1 } as any])
      .subscribe({ error: (error: Error) => (failure = error.message) });
    await new Promise(resolve => setTimeout(resolve));

    expect(failure).toContain('non synchronisé');
    httpMock.expectNone(`${environment.apiUrl}/api/v2/commercial-stock-requests`);
  });

  describe('getStandardRequests', () => {
    it('should call GET /api/stock-requests with Spring page params', () => {
      const mockPage = {
        content: [{ id: 1, reference: 'REQ-2026-01-00000001', status: 'CREATED', requestDate: '2026-01-01' }],
        totalElements: 1,
        totalPages: 1,
        size: 100,
        number: 0,
        first: true,
        last: true,
        empty: false,
        numberOfElements: 1
      };

      service.getStandardRequests().subscribe((res) => {
        expect(res.content.length).toBe(1);
        expect(res.content[0].reference).toBe('REQ-2026-01-00000001');
      });

      const req = httpMock.expectOne(
        (r) => r.url === `${environment.apiUrl}/api/v2/commercial-stock-requests` && r.params.get('page') === '0' && r.params.get('size') === '100'
      );
      expect(req.request.method).toBe('GET');
      req.flush(mockPage);
    });
  });

  describe('createStandardRequest', () => {
    it('should POST StockRequestCreateDto to /create', () => {
      const items = [{ article: { id: 42 }, quantity: 2 }];

      service.createStandardRequest(items).subscribe();

      const req = httpMock.expectOne(`${environment.apiUrl}/api/v2/commercial-stock-requests`);
      expect(req.request.method).toBe('POST');
      expect(req.request.body.activityType).toBe('CREDIT');
      expect(req.request.body.items[0].quantity).toBe(2);
      req.flush({ id: 1, status: 'CREATED' });
    });
  });

  describe('createStandardReturn', () => {
    it('should POST StockReturn entity with note (not comment)', () => {
      const items = [{ article: { id: 10 }, quantity: 1 }];

      service.createStandardReturn(items, 'observation').subscribe();

      const req = httpMock.expectOne(`${environment.apiUrl}/api/v2/commercial-stock-requests/returns`);
      expect(req.request.body.note).toBe('observation');
      expect(req.request.body.activityType).toBe('CREDIT');
      req.flush({ id: 2, status: 'CREATED' });
    });
  });

  it('transmet la clé d’idempotence d’une demande de stock tontine', () => {
    service.createTontineRequest({ items: [{ article: { id: 7 }, quantity: 2 }], clientRequestId: 'cle-1' }).subscribe();

    const req = httpMock.expectOne(`${environment.apiUrl}/api/v2/commercial-stock-requests`);
    expect(req.request.body.clientRequestId).toBe('cle-1');
    req.flush({ data: { id: 1 } });
  });
});
