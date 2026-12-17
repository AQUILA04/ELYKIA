import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { of, throwError } from 'rxjs';
import { ArticleReservationLine, ItemService } from '../../../service/item.service';
import { ArticleReservationsComponent } from './article-reservations.component';

describe('ArticleReservationsComponent', () => {
  const line: ArticleReservationLine = {
    id: 1,
    quantity: 2,
    sourceType: 'CASH_SALE',
    sourceLabel: 'Vente comptant',
    sourceId: 56,
    reference: 'CSH-0009',
    attributable: true
  };
  const getReservations = vi.fn();

  beforeEach(() => {
    getReservations.mockReset();
    TestBed.configureTestingModule({
      imports: [ArticleReservationsComponent],
      providers: [provideRouter([]), { provide: ItemService, useValue: { getReservations } }]
    });
  });

  function render() {
    const fixture = TestBed.createComponent(ArticleReservationsComponent);
    fixture.componentRef.setInput('articleId', 7);
    fixture.detectChanges();
    return fixture;
  }

  it('lists each reservation and links a cash sale to its sheet', () => {
    getReservations.mockReturnValue(of({ data: { articleId: 7, reservedTotal: 2, lines: [line] } }));

    const element: HTMLElement = render().nativeElement;

    expect(getReservations).toHaveBeenCalledWith(7);
    expect(element.textContent).toContain('Vente comptant');
    expect(element.querySelector('a')?.getAttribute('href')).toBe('/sales/56');
  });

  it('reports a loading failure instead of an empty list', () => {
    getReservations.mockReturnValue(throwError(() => new Error('403')));

    const element: HTMLElement = render().nativeElement;

    expect(element.textContent).toContain('Impossible de charger les réservations.');
    expect(element.textContent).not.toContain('Aucune réservation en cours');
  });

  it('does not link a reservation that is not a sale', () => {
    getReservations.mockReturnValue(of({ data: { articleId: 7, reservedTotal: 0, lines: [] } }));

    const component = render().componentInstance;

    expect(component.saleLink({ ...line, sourceType: 'TRANSFER' })).toBeNull();
  });
});
