import { Component } from '@angular/core';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { NgxPermissionsModule } from 'ngx-permissions';
import { of } from 'rxjs';
import { MainLayoutComponent } from './main-layout.component';
import { LayoutService } from '@shared/service/layout.service';
import { NavigationService } from '@core/navigation/navigation.service';
import { HeaderComponent } from '@layout/header/header.component';
import { SidebarComponent } from '@layout/sidebar/sidebar.component';
import { BreadcrumbComponent } from '@layout/breadcrumb/breadcrumb.component';
import { ModuleRailComponent } from '@layout/module-rail/module-rail.component';
import { ModuleMenuComponent } from '@layout/module-menu/module-menu.component';

@Component({ selector: 'app-header', template: '' })
class StubHeaderComponent {}

@Component({ selector: 'app-sidebar', template: '' })
class StubSidebarComponent {}

@Component({ selector: 'app-breadcrumb', template: '' })
class StubBreadcrumbComponent {}

@Component({ selector: 'app-module-rail', template: '' })
class StubModuleRailComponent {}

@Component({ selector: 'app-module-menu', template: '' })
class StubModuleMenuComponent {}

describe('MainLayoutComponent', () => {
  let fixture: ComponentFixture<MainLayoutComponent>;
  let navService: NavigationService;

  beforeEach(async () => {
    localStorage.clear();
    await TestBed.configureTestingModule({
      imports: [MainLayoutComponent, NgxPermissionsModule.forRoot()],
      providers: [
        provideRouter([]),
        {
          provide: LayoutService,
          useValue: {
            isSidebarOpen$: of(false),
            closeSidebar: vi.fn(),
          },
        },
      ],
    })
      .overrideComponent(MainLayoutComponent, {
        remove: {
          imports: [
            HeaderComponent,
            SidebarComponent,
            BreadcrumbComponent,
            ModuleRailComponent,
            ModuleMenuComponent,
          ],
        },
        add: {
          imports: [
            StubHeaderComponent,
            StubSidebarComponent,
            StubBreadcrumbComponent,
            StubModuleRailComponent,
            StubModuleMenuComponent,
          ],
        },
      })
      .compileComponents();

    navService = TestBed.inject(NavigationService);
    vi.spyOn(navService, 'syncNavigationV2Parameter').mockImplementation(() => undefined);
    vi.spyOn(navService, 'refreshNavigationData').mockImplementation(() => undefined);

    fixture = TestBed.createComponent(MainLayoutComponent);
    fixture.detectChanges();
  });

  it('keeps the legacy sidebar shell by default while UI_NAVIGATION_V2 is off', () => {
    const el = fixture.nativeElement as HTMLElement;
    expect(el.querySelector('[data-testid="e2e-app-shell"]')).not.toBeNull();
    expect(el.querySelector('app-sidebar')).not.toBeNull();
    expect(el.querySelector('app-breadcrumb')).not.toBeNull();
    expect(el.querySelector('app-module-rail')).toBeNull();
  });

  it('renders the 3-column module navigation shell when navigation v2 is enabled', () => {
    navService.setLocalNavigationV2Override(true);
    fixture.detectChanges();

    const el = fixture.nativeElement as HTMLElement;
    expect(el.querySelector('[data-testid="e2e-app-shell"]')).not.toBeNull();
    expect(el.querySelector('app-module-rail')).not.toBeNull();
    expect(el.querySelector('app-header')).not.toBeNull();
    expect(el.querySelector('app-sidebar')).toBeNull();

    navService.setLocalNavigationV2Override(null);
  });
});
