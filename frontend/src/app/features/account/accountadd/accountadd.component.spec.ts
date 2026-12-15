import { ComponentFixture, TestBed } from '@angular/core/testing';
import { ActivatedRoute, Router } from '@angular/router';
import { of } from 'rxjs';
import { AuthService } from '@features/auth/service/auth.service';
import { AlertService } from '@shared/service/alert.service';
import { FeatureFlagService } from '@shared/service/feature-flag.service';
import { TokenStorageService } from '@shared/service/token-storage.service';
import { ClientService } from '@features/client/service/client.service';
import { AccountService } from '../service/account.service';
import { AccountAddComponent } from './accountadd.component';

describe('AccountaddComponent', () => {
  let component: AccountAddComponent;
  let fixture: ComponentFixture<AccountAddComponent>;

  beforeEach(async () => {
    await TestBed.configureTestingModule({
      imports: [AccountAddComponent],
      providers: [
        { provide: AccountService, useValue: {} },
        { provide: Router, useValue: { navigate: () => Promise.resolve(true) } },
        { provide: ActivatedRoute, useValue: { params: of({}), queryParams: of({}) } },
        { provide: AlertService, useValue: {} },
        { provide: TokenStorageService, useValue: { checkConnectedUser: () => undefined, getToken: () => null } },
        {
          provide: ClientService,
          useValue: {
            getClientById: () => of({ data: null }),
            getClients: () => of({ data: { content: [], page: { totalElements: 0, totalPages: 0 } } }),
            getClientByCommercial: () => of({ data: { content: [], page: { totalElements: 0, totalPages: 0 } } }),
          },
        },
        { provide: AuthService, useValue: { getCurrentUser: () => ({}) } },
        { provide: FeatureFlagService, useValue: { isFeatureEnabled: () => false } },
      ],
    }).compileComponents();

    fixture = TestBed.createComponent(AccountAddComponent);
    component = fixture.componentInstance;
    fixture.detectChanges();
  });

  it('should create', () => {
    expect(component).toBeTruthy();
  });
});
