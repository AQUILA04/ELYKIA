import { TestBed } from '@angular/core/testing';
import { By } from '@angular/platform-browser';
import { MatExpansionPanel } from '@angular/material/expansion';
import { of } from 'rxjs';
import { CreditService } from '@features/sale/api/credit-api.service';
import { UnitPriceVisibilityService } from '@shared/service/unit-price-visibility.service';
import { ClientCreditListComponent } from './client-credit-list.component';

describe('ClientCreditListComponent — prix unitaire', () => {
  async function renderHeaders(visible: boolean): Promise<string[]> {
    await TestBed.configureTestingModule({
      imports: [ClientCreditListComponent],
      providers: [
        {
          provide: CreditService,
          useValue: {
            getEcheancesByCredit: () => of({ statusCode: 200, data: { content: [] } }),
            getCreditArticles: () =>
              of({ statusCode: 200, data: [{ quantity: 2, articles: { name: 'Riz', creditSalePrice: 500 } }] }),
          },
        },
        { provide: UnitPriceVisibilityService, useValue: { showUnitPriceFor$: () => of(visible) } },
      ],
    }).compileComponents();
    const fixture = TestBed.createComponent(ClientCreditListComponent);
    fixture.componentRef.setInput('credits', [{ id: 1, reference: 'CR-1', type: 'CREDIT', status: 'INPROGRESS' }]);
    fixture.detectChanges();
    fixture.debugElement.query(By.directive(MatExpansionPanel)).injector.get(MatExpansionPanel).open();
    fixture.detectChanges();
    await fixture.whenStable();
    return Array.from<HTMLElement>(fixture.nativeElement.querySelectorAll('th')).map((th) => th.textContent!.trim());
  }

  it('affiche P.U. et Total quand le profil peut voir le prix unitaire', async () => {
    expect(await renderHeaders(true)).toEqual(expect.arrayContaining(['P.U.', 'Total']));
  });

  it('les masque sinon', async () => {
    const headers = await renderHeaders(false);
    expect(headers).toContain('Article');
    expect(headers).not.toContain('P.U.');
  });
});
