import { ChangeDetectionStrategy, Component, computed, input, output, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { CustomerPackChoice, CustomerPackChoiceSlot } from '../../models/customer.model';

/**
 * Articles retenus d'un pack et bouton « Personnaliser ». Rien ne s'affiche quand aucun poste n'a
 * plusieurs articles. Aucun prix ni coût : les variantes d'un poste sont au même prix.
 */
@Component({
  selector: 'app-pack-choices',
  standalone: true,
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [FormsModule],
  template: `
    @if (customizable()) {
      <div class="pc" data-testid="e2e-pack-choices">
        @if (packName()) {
          <p class="pc__name">{{ packName() }}</p>
        }
        <ul class="pc__summary">
          @for (slot of slots(); track slot.packItemId) {
            <li><span>{{ slot.slotLabel }}</span> : <strong>{{ articleName(slot) }}</strong></li>
          }
        </ul>
        @if (editable()) {
          <button type="button" class="pc__btn" (click)="open()" data-testid="e2e-pack-customize">Personnaliser</button>
        }
      </div>
      @if (dialogOpen()) {
        <div class="pc__backdrop">
          <div class="pc__dialog" role="dialog" aria-modal="true" aria-label="Personnaliser le pack" data-testid="e2e-pack-customize-dialog">
            <h3>Personnaliser</h3>
            @for (slot of choiceSlots(); track slot.packItemId) {
              <label class="pc__field">
                <span>{{ slot.slotLabel }}</span>
                <select [(ngModel)]="draft[slot.packItemId]" [attr.data-testid]="'e2e-pack-slot-' + slot.packItemId">
                  @for (v of slot.variants; track v.articleId) {
                    <option [ngValue]="v.articleId">{{ v.articleName }}{{ v.articleId === slot.defaultArticleId ? ' (par défaut)' : '' }}</option>
                  }
                </select>
              </label>
            }
            <div class="pc__foot">
              <button type="button" class="pc__btn" (click)="dialogOpen.set(false)">Annuler</button>
              <button type="button" class="pc__btn pc__btn--primary" (click)="confirm()" data-testid="e2e-pack-customize-save">Enregistrer</button>
            </div>
          </div>
        </div>
      }
    }
  `,
  styles: [
    `
      .pc { display: flex; flex-direction: column; align-items: flex-start; gap: 8px; margin-top: 12px; }
      .pc__name { margin: 0; font-weight: 700; }
      .pc__summary { margin: 0; padding: 0; list-style: none; font-size: 14px; }
      .pc__btn {
        padding: 8px 16px; border-radius: 999px; border: 1px solid var(--ion-color-primary);
        background: transparent; color: var(--ion-color-primary); font: inherit; font-weight: 600; cursor: pointer;
      }
      .pc__btn--primary { background: var(--ion-color-primary); color: var(--ion-color-primary-contrast); }
      .pc__backdrop {
        position: fixed; inset: 0; z-index: 1000; display: grid; place-items: center; padding: 16px;
        background: rgba(0, 0, 0, 0.45);
      }
      .pc__dialog {
        width: min(420px, 100%); max-height: 100%; overflow-y: auto; box-sizing: border-box; padding: 20px;
        display: flex; flex-direction: column; gap: 12px; border-radius: 16px;
        background: var(--ion-background-color, #fff); color: var(--ion-text-color, #111);
      }
      .pc__dialog h3 { margin: 0; }
      .pc__field { display: flex; flex-direction: column; gap: 4px; font-size: 13px; font-weight: 600; }
      .pc__field select {
        padding: 10px; font: inherit; border-radius: 10px; border: 1px solid var(--ion-color-medium);
        background: var(--ion-background-color, #fff); color: var(--ion-text-color, #111);
      }
      .pc__foot { display: flex; justify-content: flex-end; gap: 8px; }
    `,
  ],
})
export class PackChoicesComponent {
  readonly packName = input<string | null>(null);
  readonly slots = input.required<CustomerPackChoiceSlot[]>();
  readonly editable = input(true);
  readonly chosen = output<CustomerPackChoice[]>();

  readonly choiceSlots = computed(() => this.slots().filter((s) => s.variants.length > 1));
  readonly customizable = computed(() => this.choiceSlots().length > 0);
  readonly dialogOpen = signal(false);
  draft: Record<number, number> = {};

  open(): void {
    this.draft = {};
    this.choiceSlots().forEach((s) => (this.draft[s.packItemId] = s.articleId));
    this.dialogOpen.set(true);
  }

  confirm(): void {
    this.dialogOpen.set(false);
    this.chosen.emit(
      this.choiceSlots().map((s) => ({ packItemId: s.packItemId, articleId: this.draft[s.packItemId] })),
    );
  }

  articleName(slot: CustomerPackChoiceSlot): string {
    return slot.variants.find((v) => v.articleId === slot.articleId)?.articleName ?? slot.articleName ?? '';
  }
}
