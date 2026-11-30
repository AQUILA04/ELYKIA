import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { NgxPermissionsModule, NgxPermissionsService } from 'ngx-permissions';
import { describe, expect, it } from 'vitest';
import { APP_ROUTES } from '../../app.routes';
import {
  APP_MODULES,
  findFeatureByUrl,
  findModuleByUrl,
  NON_MODULE_ROUTE_PREFIXES,
} from './app-modules.registry';
import { NavigationService } from './navigation.service';

describe('NavigationService & AppModulesRegistry', () => {
  const PROFILE_PERMISSIONS: Record<string, string[]> = {
    ADMIN: [
      'ROLE_ADMIN',
      'ROLE_CONSULT_CREDIT',
      'ROLE_TONTINE',
      'ROLE_CONSULT_CLIENT',
      'ROLE_EDIT_ARTICLE',
      'ROLE_STOCK_MANAGEMENT',
      'ROLE_OPEN_CASH_DESK',
      'ROLE_MANAGE_COMMERCIAL_STAFF',
      'ROLE_REPORT',
      'ROLE_EDIT_USER',
      'ROLE_AUDIT',
    ],
    GESTIONNAIRE: [
      'ROLE_GESTIONNAIRE',
      'ROLE_CONSULT_CREDIT',
      'ROLE_TONTINE',
      'ROLE_CONSULT_CLIENT',
      'ROLE_STOCK_MANAGEMENT',
      'ROLE_OPEN_CASH_DESK',
      'ROLE_MANAGE_COMMERCIAL_STAFF',
      'ROLE_REPORT',
    ],
    RECOVERY_MANAGER: ['ROLE_RECOVERY_MANAGER', 'ROLE_CONSULT_CREDIT', 'ROLE_REPORT'],
    STOREKEEPER: ['ROLE_STOREKEEPER', 'ROLE_STOCK_MANAGEMENT', 'ROLE_DEBT_MANAGEMENT'],
    STOREKEEPER_MANAGER: ['ROLE_STOREKEEPER_MANAGER', 'ROLE_STOREKEEPER', 'ROLE_STOCK_MANAGEMENT'],
    CASHIER: ['ROLE_CASH_REGISTER_SALE', 'ROLE_CASH_REGISTER_MANAGE'],
    PROMOTER: ['ROLE_PROMOTER', 'ROLE_CONSULT_CREDIT', 'ROLE_CONSULT_CLIENT', 'ROLE_DEBT_MANAGEMENT'],
  };

  function setup(): NavigationService {
    TestBed.configureTestingModule({
      imports: [NgxPermissionsModule.forRoot()],
      providers: [provideRouter([])],
    });
    return TestBed.inject(NavigationService);
  }

  it('filters visible modules accurately for each business profile', () => {
    const service = setup();

    // ADMIN sees all 8 modules
    const adminMods = service.filterModulesByPermissions(APP_MODULES, new Set(PROFILE_PERMISSIONS['ADMIN']));
    expect(adminMods.map((m) => m.id)).toEqual([
      'sale',
      'tontine',
      'clients',
      'stock',
      'finance',
      'equipe',
      'pilotage',
      'admin',
    ]);

    // STOREKEEPER sees stock & ventes (debts), NOT admin or tontine
    const skMods = service.filterModulesByPermissions(APP_MODULES, new Set(PROFILE_PERMISSIONS['STOREKEEPER']));
    expect(skMods.map((m) => m.id)).toContain('stock');
    expect(skMods.map((m) => m.id)).not.toContain('admin');
    expect(skMods.map((m) => m.id)).not.toContain('tontine');

    // STOREKEEPER_MANAGER sees inter-agency transfers inside stock
    const skmMods = service.filterModulesByPermissions(APP_MODULES, new Set(PROFILE_PERMISSIONS['STOREKEEPER_MANAGER']));
    const stockItems = skmMods.find((m) => m.id === 'stock')?.sections.flatMap((s) => s.items) ?? [];
    expect(stockItems.some((i) => i.route === '/stock/transfers')).toBe(true);

    // CASHIER sees only finance
    const cashierMods = service.filterModulesByPermissions(APP_MODULES, new Set(PROFILE_PERMISSIONS['CASHIER']));
    expect(cashierMods.map((m) => m.id)).toEqual(['sale', 'finance']);

    // RECOVERY_MANAGER sees ventes & pilotage (and stock/finance via ROLE_REPORT), NOT admin or tontine
    const rmMods = service.filterModulesByPermissions(APP_MODULES, new Set(PROFILE_PERMISSIONS['RECOVERY_MANAGER']));
    expect(rmMods.map((m) => m.id)).toContain('sale');
    expect(rmMods.map((m) => m.id)).toContain('pilotage');
    expect(rmMods.map((m) => m.id)).not.toContain('admin');
    expect(rmMods.map((m) => m.id)).not.toContain('tontine');

    // PROMOTER sees ventes & clients, NOT admin
    const promoterMods = service.filterModulesByPermissions(APP_MODULES, new Set(PROFILE_PERMISSIONS['PROMOTER']));
    expect(promoterMods.map((m) => m.id)).toEqual(['sale', 'clients']);

    // Empty permissions => 0 modules visible
    expect(service.filterModulesByPermissions(APP_MODULES, new Set())).toEqual([]);
  });

  it('resolves module and feature using longest-prefix matching for overlapping URLs', () => {
    expect(findModuleByUrl('/credit/late')?.id).toBe('sale');
    expect(findModuleByUrl('/stock/credit/rattrapage')?.id).toBe('sale');
    expect(findModuleByUrl('/sales/list')?.id).toBe('sale');
    expect(findModuleByUrl('/sales/pos/sessions')?.id).toBe('sale');
    expect(findModuleByUrl('/stock/request')?.id).toBe('stock');
    expect(findModuleByUrl('/configuration/mobile-money')?.id).toBe('clients');
    expect(findModuleByUrl('/configuration/mobile-money/frais-retrait')?.id).toBe('finance');
    expect(findModuleByUrl('/modules/stock')?.id).toBe('stock');
    expect(findFeatureByUrl('/sales/portfolio')?.feature.id).toBe('sale.late');
    expect(findFeatureByUrl('/sales/pos')?.feature.id).toBe('sale.pos');
    expect(findFeatureByUrl('/sales/pos/sessions')?.feature.id).toBe('sale.sessions');
    expect(findFeatureByUrl('/sales/inbox')?.feature.id).toBe('sale.inbox');
    expect(findFeatureByUrl('/sales/orders')?.feature.id).toBe('clients.commandes');
    expect(findFeatureByUrl('/sales/closing')?.feature.id).toBe('sale.due-dates');
    expect(findFeatureByUrl('/sales/day-close')?.feature.id).toBe('sale.day-close');
  });

  it('covers 100% of routes declared in app.routes.ts with zero orphan routes', () => {
    const allPaths: string[] = [];

    for (const route of APP_ROUTES) {
      if (route.path) {
        allPaths.push(`/${route.path}`);
      }
      for (const child of route.children ?? []) {
        if (child.path) {
          allPaths.push(`/${child.path}`);
        }
      }
    }

    const uncovered: string[] = [];
    for (const path of allPaths) {
      const isNonModule = NON_MODULE_ROUTE_PREFIXES.some(
        (prefix) => path === prefix || path.startsWith(`${prefix}/`),
      );
      const belongsToModule = findModuleByUrl(path) !== null;
      if (!isNonModule && !belongsToModule) {
        uncovered.push(path);
      }
    }

    expect(uncovered).toEqual([]);
  });

  it('reactively updates visibleModules when NgxPermissionsService loads permissions', () => {
    const service = setup();
    const perms = TestBed.inject(NgxPermissionsService);
    perms.loadPermissions(['ROLE_ADMIN']);
    expect(service.visibleModules().some((m) => m.id === 'admin')).toBe(true);
  });
});
