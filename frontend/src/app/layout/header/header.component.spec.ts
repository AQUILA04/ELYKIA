import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { provideRouter } from '@angular/router';
import { HeaderComponent } from './header.component';
import { TokenStorageService } from '@shared/service/token-storage.service';
import { UserService } from '@features/user/service/user.service';
import { UserProfile } from '@shared/models/user-profile.enum';
import { AlertService } from '@shared/service/alert.service';
import { StockAgencyScopeService } from '@features/stock/services/stock-agency-scope.service';

describe('HeaderComponent', () => {
  let component: HeaderComponent;
  let fixture: ComponentFixture<HeaderComponent>;
  let httpMock: HttpTestingController;
  let tokenStorage: TokenStorageService;
  let stockAgencyScope: StockAgencyScopeService;

  beforeEach(async () => {
    await TestBed.configureTestingModule({
      imports: [HeaderComponent],
      providers: [
        provideHttpClient(),
        provideHttpClientTesting(),
        provideRouter([]),
        {
          provide: UserService,
          useValue: {
            hasProfile: (profile: UserProfile | string) => profile === UserProfile.GESTIONNAIRE,
          },
        },
        {
          provide: AlertService,
          useValue: { toastError: vi.fn(), showConfirmation: vi.fn() },
        },
      ],
    }).compileComponents();

    fixture = TestBed.createComponent(HeaderComponent);
    component = fixture.componentInstance;
    httpMock = TestBed.inject(HttpTestingController);
    tokenStorage = TestBed.inject(TokenStorageService);
    stockAgencyScope = TestBed.inject(StockAgencyScopeService);
    fixture.detectChanges();
  });

  afterEach(() => {
    httpMock.match(() => true).forEach((req) => req.flush({}));
    localStorage.removeItem('agencyId');
  });

  it('should create', () => {
    expect(component).toBeTruthy();
  });

  it('reloads the current view after the manager chooses another working agency', () => {
    const agenciesReq = httpMock.expectOne((req) => req.url.includes('/api/v1/agencies/all'));
    agenciesReq.flush({ data: [{ id: 1, name: 'Lomé' }, { id: 2, name: 'Kara' }] });
    const reload = vi.spyOn(component, 'reloadCurrentView').mockImplementation(() => undefined);
    const clearCache = vi.spyOn(stockAgencyScope, 'clearCache');

    component.selectedAgencyId = '1';
    component.onAgencyChange({ target: { value: '2' } } as unknown as Event);

    expect(tokenStorage.getAgencyId()).toBe('2');
    expect(clearCache).toHaveBeenCalled();
    expect(reload).toHaveBeenCalled();
  });
});
