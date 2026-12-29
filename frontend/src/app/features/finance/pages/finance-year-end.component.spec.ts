import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { NgxPermissionsModule, NgxPermissionsService } from 'ngx-permissions';
import { of } from 'rxjs';
import { AlertService } from '@shared/service/alert.service';
import { FiscalOverview, FiscalYearService, YearEndReadiness } from '../fiscal-year.service';
import { FinanceYearEndComponent } from './finance-year-end.component';

const sheet: FiscalOverview = {
  year: 2027,
  status: 'CLOSING',
  lastWorkingDay: '2027-12-31',
  daysToLastWorkingDay: 0,
  complementaryStart: '2028-01-01',
  complementaryEnd: '2028-01-15',
  closedBy: null,
  closedAt: null,
  agencyCount: 1,
  closedAgencyCount: 0,
  agencies: [
    {
      agencyId: 4,
      name: 'Lomé',
      closed: false,
      closedBy: null,
      closedAt: null,
      reopenReason: null,
      checks: [
        { code: 'MONTHS', label: '11 mois clos sur 12.', blocking: true, passed: false, manual: false, route: null, confirmedBy: null, confirmedAt: null },
        { code: 'ORDERS', label: 'Commandes relues.', blocking: false, passed: false, manual: true, route: null, confirmedBy: null, confirmedAt: null },
      ],
    },
  ],
};

const figures: YearEndReadiness = {
  agencyId: 4,
  openStaffDebts: 45000,
  payrollAdvancesOutstanding: null,
  payrollLoansOutstanding: null,
  payrollTotalOutstanding: null,
  commercialCreditBalances: 0,
  clientAccountsBalance: 0,
  activeClientsCount: 3,
  dormantClientsCount: 0,
  archivedClientsCount: 0,
};

describe('FinanceYearEndComponent', () => {
  let fixture: ComponentFixture<FinanceYearEndComponent>;

  async function render(permissions: string[]): Promise<HTMLElement> {
    await TestBed.configureTestingModule({
      imports: [FinanceYearEndComponent, NgxPermissionsModule.forRoot()],
      providers: [
        provideRouter([]),
        { provide: AlertService, useValue: {} },
        {
          provide: FiscalYearService,
          useValue: {
            years: () => of({ years: [2027], current: 2027 }),
            overview: () => of(sheet),
            readiness: () => of(figures),
          },
        },
      ],
    }).compileComponents();
    TestBed.inject(NgxPermissionsService).loadPermissions(permissions);
    fixture = TestBed.createComponent(FinanceYearEndComponent);
    fixture.detectChanges();
    await fixture.whenStable();
    fixture.detectChanges();
    return fixture.nativeElement as HTMLElement;
  }

  const button = (root: HTMLElement, text: string) =>
    Array.from(root.querySelectorAll('button')).find((item) => item.textContent?.includes(text));

  it('empêche de clôturer une agence tant qu’un point bloquant reste', async () => {
    const root = await render(['ROLE_YEAR_CLOSE_AGENCY']);

    expect(button(root, 'Clôturer l\'agence')?.disabled).toBe(true);
    expect(root.textContent).toContain('1 point(s) bloquant(s)');
    expect(button(root, 'Confirmer')).toBeTruthy();
  });

  it('affiche les soldes à traiter sans les montants de paie non communiqués', async () => {
    const root = await render(['ROLE_FINANCE_VIEW']);

    expect(root.textContent).toContain('Soldes à traiter avant la clôture');
    expect(root.textContent).not.toContain('Avances');
  });

  it('ne propose aucune action sans droit de clôture', async () => {
    const root = await render(['ROLE_FINANCE_VIEW']);

    expect(root.textContent).toContain('Lomé');
    expect(button(root, 'Clôturer l\'agence')).toBeUndefined();
    expect(button(root, 'Confirmer')).toBeUndefined();
  });
});
