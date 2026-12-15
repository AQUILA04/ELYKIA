import { ComponentFixture, TestBed } from '@angular/core/testing';
import { ActivatedRoute, Router } from '@angular/router';
import { NgxPermissionsModule } from 'ngx-permissions';
import { of } from 'rxjs';
import { AlertService } from '@shared/service/alert.service';
import { TokenStorageService } from '@shared/service/token-storage.service';
import { AccountService } from '../service/account.service';
import { AccountListComponent } from './accountlist.component';

describe('AccountlistComponent', () => {
  let component: AccountListComponent;
  let fixture: ComponentFixture<AccountListComponent>;

  beforeEach(async () => {
    await TestBed.configureTestingModule({
      imports: [AccountListComponent, NgxPermissionsModule.forRoot()],
      providers: [
        {
          provide: AccountService,
          useValue: {
            getAccount: () => of({ statusCode: 200, data: { content: [], page: { totalElements: 0, totalPages: 0 } } }),
            getAccountKpis: () => of({ activeCount: 0, inactiveCount: 0, activeTotalBalance: 0 }),
          },
        },
        { provide: Router, useValue: { navigate: () => Promise.resolve(true) } },
        { provide: ActivatedRoute, useValue: { snapshot: { queryParamMap: { get: () => null } } } },
        { provide: TokenStorageService, useValue: { checkConnectedUser: () => undefined } },
        { provide: AlertService, useValue: {} },
      ],
    }).compileComponents();

    fixture = TestBed.createComponent(AccountListComponent);
    component = fixture.componentInstance;
    fixture.detectChanges();
  });

  it('should create', () => {
    expect(component).toBeTruthy();
  });
});
