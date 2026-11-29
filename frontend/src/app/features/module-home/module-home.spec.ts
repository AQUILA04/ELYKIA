import { TestBed } from '@angular/core/testing';
import { ActivatedRoute, convertToParamMap, provideRouter } from '@angular/router';
import { NgxPermissionsModule, NgxPermissionsService } from 'ngx-permissions';
import { of, Subject } from 'rxjs';
import { describe, expect, it, vi } from 'vitest';
import { ModuleDashboardData, ModuleDashboardService } from './data-access/module-dashboard.service';
import { ModuleDashboardComponent } from './pages/module-dashboard/module-dashboard.component';
import { PortalHomeComponent } from './pages/portal-home/portal-home.component';

describe('module-home feature', () => {
  it('renders PortalHomeComponent with authorized module cards and never shows the word domaine', () => {
    TestBed.configureTestingModule({
      imports: [PortalHomeComponent, NgxPermissionsModule.forRoot()],
      providers: [provideRouter([])],
    });

    const perms = TestBed.inject(NgxPermissionsService);
    perms.loadPermissions(['ROLE_CONSULT_CREDIT', 'ROLE_STOREKEEPER']);

    const fixture = TestBed.createComponent(PortalHomeComponent);
    fixture.detectChanges();
    const el = fixture.nativeElement as HTMLElement;

    expect(el.querySelector('[data-testid="e2e-portal-card-ventes"]')).not.toBeNull();
    expect(el.querySelector('[data-testid="e2e-portal-card-stock"]')).not.toBeNull();
    expect(el.querySelector('[data-testid="e2e-portal-card-admin"]')).toBeNull();
    expect(el.textContent?.toLowerCase()).not.toContain('domaine');
  });

  it('renders ModuleDashboardComponent with permission-filtered KPIs and reloads on period switch', () => {
    const sampleData: ModuleDashboardData = {
      moduleId: 'ventes',
      period: 'MONTH',
      generatedAt: '2026-11-28T12:00:00Z',
      kpis: [
        {
          id: 'k1',
          label: 'Crédits en cours',
          value: '42',
          tone: 'primary',
          requiredPermission: 'ROLE_CONSULT_CREDIT',
        },
        {
          id: 'k2',
          label: 'Admin secret',
          value: '99',
          tone: 'late',
          requiredPermission: 'ROLE_ADMIN',
        },
      ],
      attentionPoints: [],
      panelTitle: 'Répartition',
      panelRows: [{ label: 'Actifs', value: '42', ratio: 80, tone: 'primary' }],
      tableTitle: 'Accès rapides',
      tableColumns: ['Fonctionnalité', 'Type', 'Statut'],
      tableRows: [
        {
          id: 'r1',
          primary: 'Retards',
          secondary: 'Dossiers en retard',
          metric: 'Suivi',
          status: 'Prioritaire',
          statusTone: 'late',
          route: '/credit/late',
        },
      ],
    };

    const getDashboardSpy = vi.fn().mockReturnValue(of(sampleData));

    TestBed.configureTestingModule({
      imports: [ModuleDashboardComponent, NgxPermissionsModule.forRoot()],
      providers: [
        provideRouter([]),
        {
          provide: ActivatedRoute,
          useValue: { paramMap: of(convertToParamMap({ moduleId: 'ventes' })) },
        },
        {
          provide: ModuleDashboardService,
          useValue: { getDashboard: getDashboardSpy },
        },
      ],
    });

    const perms = TestBed.inject(NgxPermissionsService);
    perms.loadPermissions(['ROLE_CONSULT_CREDIT']);

    const fixture = TestBed.createComponent(ModuleDashboardComponent);
    fixture.detectChanges();
    const el = fixture.nativeElement as HTMLElement;

    expect(getDashboardSpy).toHaveBeenCalledWith('ventes', 'MONTH');
    const kpiLabels = Array.from(el.querySelectorAll('.ely-kpi-card__label')).map((n) =>
      n.textContent?.trim(),
    );
    expect(kpiLabels).toEqual(['Crédits en cours']);
    expect(el.textContent?.toLowerCase()).not.toContain('domaine');

    // Switch period to DAY
    const firstPeriodBtn = el.querySelectorAll<HTMLButtonElement>('.ely-segmented__btn')[0];
    firstPeriodBtn.click();
    fixture.detectChanges();
    expect(getDashboardSpy).toHaveBeenCalledWith('ventes', 'DAY');
  });

  it('ignores a slower previous dashboard response when the period changes', () => {
    const monthResponse = new Subject<ModuleDashboardData | null>();
    const dayResponse = new Subject<ModuleDashboardData | null>();
    const getDashboardSpy = vi
      .fn()
      .mockImplementation((_id: string, period: string) => (period === 'DAY' ? dayResponse : monthResponse));

    TestBed.configureTestingModule({
      imports: [ModuleDashboardComponent, NgxPermissionsModule.forRoot()],
      providers: [
        provideRouter([]),
        { provide: ActivatedRoute, useValue: { paramMap: of(convertToParamMap({ moduleId: 'ventes' })) } },
        { provide: ModuleDashboardService, useValue: { getDashboard: getDashboardSpy } },
      ],
    });

    const fixture = TestBed.createComponent(ModuleDashboardComponent);
    fixture.detectChanges();
    fixture.componentInstance.onPeriodChange('DAY');

    const base = { moduleId: 'ventes', generatedAt: '2026-11-28T12:00:00Z', kpis: [], attentionPoints: [],
      panelTitle: '', panelRows: [], tableTitle: '', tableColumns: [], tableRows: [] };
    dayResponse.next({ ...base, period: 'DAY' });
    monthResponse.next({ ...base, period: 'MONTH' });

    expect(fixture.componentInstance.dashboard()?.period).toBe('DAY');
  });

  it('does not call the backend for an unknown module', () => {
    const getDashboardSpy = vi.fn();
    TestBed.configureTestingModule({
      imports: [ModuleDashboardComponent, NgxPermissionsModule.forRoot()],
      providers: [
        provideRouter([]),
        { provide: ActivatedRoute, useValue: { paramMap: of(convertToParamMap({ moduleId: 'inconnu' })) } },
        { provide: ModuleDashboardService, useValue: { getDashboard: getDashboardSpy } },
      ],
    });

    TestBed.createComponent(ModuleDashboardComponent).detectChanges();
    expect(getDashboardSpy).not.toHaveBeenCalled();
  });
});
