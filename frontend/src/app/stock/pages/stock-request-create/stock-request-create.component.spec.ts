import { ComponentFixture, TestBed } from '@angular/core/testing';
import { FormBuilder, ReactiveFormsModule } from '@angular/forms';
import { ActivatedRoute, convertToParamMap, Router } from '@angular/router';
import { of, throwError } from 'rxjs';
import { StockRequestCreateComponent } from './stock-request-create.component';
import { StockRequestService } from '../../services/stock-request.service';
import { AuthService } from 'src/app/auth/service/auth.service';
import { ToastrService } from 'ngx-toastr';
import { NgxSpinnerService } from 'ngx-spinner';
import { ClientService } from 'src/app/client/service/client.service';
import { UserService } from 'src/app/user/service/user.service';
import { FeatureFlagService } from 'src/app/shared/service/feature-flag.service';
import { StockChannelService } from '../../services/stock-channel.service';
import { StockTontineRequestService } from '../../../stock-tontine/services/stock-tontine-request.service';
import { NO_ERRORS_SCHEMA } from '@angular/core';

describe('StockRequestCreateComponent', () => {
  let component: StockRequestCreateComponent;
  let fixture: ComponentFixture<StockRequestCreateComponent>;
  let tontineCreate: jasmine.Spy;
  let creditCreate: jasmine.Spy;

  beforeEach(async () => {
    tontineCreate = jasmine.createSpy('tontineCreate').and.returnValue(of({ id: 1 }));
    creditCreate = jasmine.createSpy('creditCreate').and.returnValue(of({ statusCode: 200 }));

    await TestBed.configureTestingModule({
      declarations: [StockRequestCreateComponent],
      imports: [ReactiveFormsModule],
      providers: [
        FormBuilder,
        { provide: StockRequestService, useValue: { create: creditCreate, update: () => of({}), getById: () => of({}) } },
        { provide: AuthService, useValue: { getCurrentUser: () => ({ username: 'COM011' }) } },
        { provide: ClientService, useValue: { getAgents: () => of([]) } },
        { provide: Router, useValue: { navigate: jasmine.createSpy('navigate') } },
        { provide: ToastrService, useValue: { success: () => undefined, error: () => undefined } },
        { provide: NgxSpinnerService, useValue: { show: () => undefined, hide: () => undefined } },
        { provide: UserService, useValue: { hasProfile: () => false } },
        { provide: FeatureFlagService, useValue: { isFeatureEnabled: () => false } },
        {
          provide: ActivatedRoute,
          useValue: {
            queryParamMap: of(convertToParamMap({ channel: 'tontine' })),
            paramMap: of(convertToParamMap({})),
            snapshot: { paramMap: convertToParamMap({}) }
          }
        },
        { provide: StockChannelService, useValue: { resolve: (value: string | null) => value === 'tontine' ? 'tontine' : 'credit', remember: () => undefined } },
        { provide: StockTontineRequestService, useValue: { create: tontineCreate } }
      ],
      schemas: [NO_ERRORS_SCHEMA]
    }).compileComponents();

    fixture = TestBed.createComponent(StockRequestCreateComponent);
    component = fixture.componentInstance;
    fixture.detectChanges();
    component.channel = 'tontine';
    component.isEditMode = false;
    component.form.patchValue({
      collector: 'COM011',
      items: [{ articleId: 7, quantity: 3 }]
    });
  });

  it('attaches a clientRequestId only for tontine creation', () => {
    component.onSubmit();
    expect(tontineCreate).toHaveBeenCalled();
    const payload = tontineCreate.calls.mostRecent().args[0];
    expect(payload.clientRequestId).toMatch(/^[0-9a-f-]{36}$/i);
    expect(creditCreate).not.toHaveBeenCalled();
  });

  it('reuses the same clientRequestId after a failed submit', () => {
    tontineCreate.and.returnValue(throwError(() => ({ error: { message: 'réseau' } })));
    component.onSubmit();
    const first = component.tontineClientRequestId;
    component.onSubmit();
    expect(component.tontineClientRequestId).toBe(first);
    expect(tontineCreate.calls.mostRecent().args[0].clientRequestId).toBe(first);
  });

  it('does not send clientRequestId on the credit channel', () => {
    component.channel = 'credit';
    component.tontineClientRequestId = undefined;
    component.onSubmit();
    expect(creditCreate).toHaveBeenCalled();
    const dto = creditCreate.calls.mostRecent().args[0];
    expect(dto.request.clientRequestId).toBeUndefined();
    expect(tontineCreate).not.toHaveBeenCalled();
  });
});
