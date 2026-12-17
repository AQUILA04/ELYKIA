import { NO_ERRORS_SCHEMA } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { NgxPermissionsModule, NgxPermissionsService } from 'ngx-permissions';
import { NEVER } from 'rxjs';
import { BiService } from '../../services/bi.service';
import { BiCollectionsService } from '../../services/bi-collections.service';
import { BiCollectionsDashboardComponent } from './bi-collections-dashboard.component';

describe('BiCollectionsDashboardComponent — indicateurs financiers', () => {
  // Tous les appels restent en attente : seul l'affichage par permission est testé.
  const pending = new Proxy({}, {
    get: (_target, key) => (key === 'then' ? undefined : () => NEVER),
  });

  async function render(permissions: string[]): Promise<HTMLElement> {
    await TestBed.configureTestingModule({
      imports: [BiCollectionsDashboardComponent, NgxPermissionsModule.forRoot()],
      providers: [
        provideRouter([]),
        { provide: BiService, useValue: pending },
        { provide: BiCollectionsService, useValue: pending },
      ],
      schemas: [NO_ERRORS_SCHEMA],
    }).compileComponents();
    TestBed.inject(NgxPermissionsService).loadPermissions(permissions);
    const fixture = TestBed.createComponent(BiCollectionsDashboardComponent);
    fixture.detectChanges();
    fixture.componentInstance.loading = false;
    fixture.componentInstance.error = null;
    fixture.changeDetectorRef.markForCheck();
    fixture.detectChanges();
    await fixture.whenStable();
    fixture.detectChanges();
    return fixture.nativeElement;
  }

  it('affiche les indicateurs avec la permission', async () => {
    const element = await render(['ROLE_KPI_FINANCIER_BI_RECOUVREMENT']);
    expect(element.querySelector('.collections-dashboard__kpis')).not.toBeNull();
  });

  it('les masque sans la permission', async () => {
    const element = await render([]);
    expect(element.querySelector('.collections-dashboard__kpis')).toBeNull();
  });
});
