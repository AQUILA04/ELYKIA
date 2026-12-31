import { TestBed } from '@angular/core/testing';
import { PackChoicesComponent } from './pack-choices.component';
import { CustomerPackChoiceSlot } from '../../models/customer.model';

const riz: CustomerPackChoiceSlot = {
  packItemId: 1,
  slotLabel: 'Riz',
  articleId: 10,
  defaultArticleId: 10,
  variants: [
    { articleId: 10, articleName: 'riz local', sortOrder: 0 },
    { articleId: 11, articleName: 'riz thaïlandais', sortOrder: 1 },
  ],
};

describe('PackChoicesComponent', () => {
  function create(slots: CustomerPackChoiceSlot[], editable = true) {
    const fixture = TestBed.createComponent(PackChoicesComponent);
    fixture.componentRef.setInput('slots', slots);
    fixture.componentRef.setInput('editable', editable);
    fixture.detectChanges();
    return fixture;
  }

  const byId = (root: HTMLElement, id: string) => root.querySelector(`[data-testid="${id}"]`);

  it('shows nothing when no slot has several articles', () => {
    const fixture = create([{ ...riz, variants: [riz.variants[0]] }]);
    expect(byId(fixture.nativeElement, 'e2e-pack-choices')).toBeNull();
  });

  it('summarises the chosen article and emits the new choice', () => {
    const fixture = create([riz]);
    const emitted: unknown[] = [];
    fixture.componentInstance.chosen.subscribe((value) => emitted.push(value));

    expect(fixture.nativeElement.textContent).toContain('riz local');
    fixture.componentInstance.open();
    fixture.componentInstance.draft[1] = 11;
    fixture.componentInstance.confirm();

    expect(emitted).toEqual([[{ packItemId: 1, articleId: 11 }]]);
  });

  it('keeps the summary without the button once the order exists', () => {
    const fixture = create([riz], false);
    expect(byId(fixture.nativeElement, 'e2e-pack-choices')).not.toBeNull();
    expect(byId(fixture.nativeElement, 'e2e-pack-customize')).toBeNull();
  });
});
