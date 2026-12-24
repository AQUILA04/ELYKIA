import { TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { environment } from 'src/environments/environment';
import { MobileTontineOverdueCreditGuardService } from './tontine-overdue-credit-guard.service';

describe('MobileTontineOverdueCreditGuardService', () => {
  let service: MobileTontineOverdueCreditGuardService;
  let httpMock: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [
        provideHttpClient(),
        provideHttpClientTesting(),
        MobileTontineOverdueCreditGuardService,
      ],
    });
    service = TestBed.inject(MobileTontineOverdueCreditGuardService);
    httpMock = TestBed.inject(HttpTestingController);
  });

  afterEach(() => httpMock.verify());

  it('reads the overdue preview on /api/v1 so the delivery recap can open', async () => {
    const pending = service.fetchPreviewOrThrowOffline(91002);
    const req = httpMock.expectOne(
      `${environment.apiUrl}/api/v1/tontines/members/91002/overdue-credit-preview`,
    );
    expect(req.request.method).toBe('GET');
    req.flush({
      data: {
        memberId: 91002,
        availableContribution: 90000,
        totalOverdueRemaining: 0,
        amountToSettle: 0,
        remainingForDelivery: 90000,
        canDeliverGoods: true,
      },
    });
    await expect(pending).resolves.toEqual(expect.objectContaining({
      remainingForDelivery: 90000,
      canDeliverGoods: true,
    }));
  });

  it('refuses delivery when the preview payload is not a credit remainder', async () => {
    const pending = service.fetchPreviewOrThrowOffline(91002);
    httpMock.expectOne(
      `${environment.apiUrl}/api/v1/tontines/members/91002/overdue-credit-preview`,
    ).flush({
      data: { content: [], page: { size: 10, number: 0, totalElements: 0, totalPages: 0 } },
    });
    await expect(pending).rejects.toThrow(/Connexion requise/);
  });
});
