import { TestBed } from '@angular/core/testing';
import { ElyPaginatorComponent } from './ely-paginator.component';

describe('ElyPaginatorComponent', () => {
  it('computes start/end range and emits page changes', () => {
    TestBed.configureTestingModule({
      imports: [ElyPaginatorComponent],
    });
    const fixture = TestBed.createComponent(ElyPaginatorComponent);
    fixture.componentRef.setInput('pageIndex', 0);
    fixture.componentRef.setInput('pageSize', 20);
    fixture.componentRef.setInput('totalElements', 145);
    fixture.componentRef.setInput('totalPages', 8);
    fixture.detectChanges();

    const comp = fixture.componentInstance;
    expect(comp.startItem()).toBe(1);
    expect(comp.endItem()).toBe(20);
    expect(comp.visiblePages()).toContain(-1); // ellipsis for 8 pages

    const emitted: Array<{ page: number; size: number }> = [];
    comp.pageChange.subscribe((e) => emitted.push(e));
    comp.goTo(1);
    expect(emitted).toEqual([{ page: 1, size: 20 }]);
  });
});
