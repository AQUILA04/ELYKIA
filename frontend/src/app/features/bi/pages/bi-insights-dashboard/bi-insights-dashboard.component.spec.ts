import { TestBed } from '@angular/core/testing';
import { of, throwError } from 'rxjs';
import { PilotageInsightsApiService } from '../../services/pilotage-insights.service';
import { BiInsightsDashboardComponent } from './bi-insights-dashboard.component';

describe('BiInsightsDashboardComponent', () => {
  const api = {
    getClientStatusInsights: vi.fn(),
    getPackSummary: vi.fn(),
    getContractSchedule: vi.fn(),
    getPayrollLedger: vi.fn(),
    getPayrollOutstanding: vi.fn(),
    getAgentProfitability: vi.fn(),
  };

  function create(): BiInsightsDashboardComponent {
    TestBed.configureTestingModule({
      providers: [{ provide: PilotageInsightsApiService, useValue: api }],
    });
    return TestBed.runInInjectionContext(() => new BiInsightsDashboardComponent());
  }

  beforeEach(() => {
    api.getClientStatusInsights.mockReturnValue(throwError(() => ({ status: 403 })));
    api.getPackSummary.mockReturnValue(of(null));
    api.getContractSchedule.mockReturnValue(throwError(() => ({ status: 500 })));
    api.getPayrollLedger.mockReturnValue(of(null));
    api.getPayrollOutstanding.mockReturnValue(of(null));
    api.getAgentProfitability.mockReturnValue(of([]));
  });

  it('distingue un refus d’accès d’une panne', () => {
    const component = create();

    component.loadAll();

    expect(component.failures().clients).toBe('forbidden');
    expect(component.failures().contracts).toBe('error');
    expect(component.failures().profitability).toBeUndefined();
    expect(component.loading()).toBe(false);
  });

  it('efface l’échec quand le rechargement réussit', () => {
    const component = create();
    component.loadStaffAndPayroll();
    api.getContractSchedule.mockReturnValue(of([]));

    component.loadStaffAndPayroll();

    expect(component.failures().contracts).toBeUndefined();
  });
});
