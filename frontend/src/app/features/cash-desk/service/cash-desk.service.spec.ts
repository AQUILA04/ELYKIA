import { TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { CashDeskService } from './cash-desk.service';
import { TokenStorageService } from '@shared/service/token-storage.service';

describe('CashDeskService', () => {
  let service: CashDeskService;
  let httpMock: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [
        provideHttpClient(),
        provideHttpClientTesting(),
        CashDeskService,
        { provide: TokenStorageService, useValue: { getToken: () => 'fake-jwt-token' } }
      ]
    });
    service = TestBed.inject(CashDeskService);
    httpMock = TestBed.inject(HttpTestingController);
  });

  afterEach(() => {
    httpMock.verify();
  });

  it('should be created', () => {
    expect(service).toBeTruthy();
  });
});
