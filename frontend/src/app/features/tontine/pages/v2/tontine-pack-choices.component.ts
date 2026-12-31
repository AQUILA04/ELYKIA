import { ChangeDetectionStrategy, Component, computed, input, output, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { TontinePackVariantView } from '../../services/tontine-pack-v2.service';

/** Poste d'un pack tel que la fenêtre de personnalisation le lit (offre publiée ou pack suivi). */
export interface TontineChoiceSlot {
  packItemId: number;
  slotLabel: string;
  /** Article retenu ; le défaut tant que rien n'est choisi. */
  articleId: number;
  defaultArticleId: number;
  variants: TontinePackVariantView[];
}

export interface TontineChoice {
  packItemId: number;
  articleId: number;
}

/**
 * Résumé des articles retenus d'un pack et bouton « Personnaliser ». Rien ne s'affiche quand aucun poste
 * n'a plusieurs articles.
 */
@Component({
  selector: 'app-tontine-pack-choices',
  standalone: true,
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [FormsModule],
  template: `
    @if (customizable()) {
      <div class="pc" data-testid="e2e-pack-choices">
        <ul class="pc__summary">
          @for (slot of slots(); track slot.packItemId) {
            <li>{{ slot.slotLabel }} : <strong>{{ articleName(slot, slot.articleId) }}</strong></li>
          }
        </ul>
        @if (editable()) {
          <button type="button" class="pc__btn" (click)="open()" data-testid="e2e-pack-customize">Personnaliser</button>
        }
      </div>
      @if (dialogOpen()) {
        <div class="pc__backdrop">
          <div class="pc__dialog" role="dialog" aria-modal="true" aria-label="Personnaliser le pack" data-testid="e2e-pack-customize-dialog">
            <h3 class="pc__title">Personnaliser · {{ packName() }}</h3>
            @for (slot of choiceSlots(); track slot.packItemId) {
              <label class="pc__field">
                <span>{{ slot.slotLabel }}</span>
                <select class="pc__input" [(ngModel)]="draft[slot.packItemId]" [attr.data-testid]="'e2e-pack-slot-' + slot.packItemId">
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
      .pc { display: flex; flex-wrap: wrap; gap: 8px; align-items: center; font-family: var(--ely-font-sans); }
      .pc__summary { margin: 0; padding: 0; list-style: none; display: flex; flex-wrap: wrap; gap: 4px 14px; font-size: 13px; color: var(--ely-text); }
      .pc__btn {
        padding: 6px 12px; border-radius: var(--ely-radius-sm); border: 1px solid var(--ely-border-strong);
        background: var(--ely-surface-card); color: var(--ely-text); font: inherit; font-size: 12px; font-weight: 600; cursor: pointer;
      }
      .pc__btn--primary { background: var(--ely-color-primary); border-color: var(--ely-color-primary); color: var(--ely-color-on-primary); }
      .pc__backdrop { position: fixed; inset: 0; z-index: 1000; display: grid; place-items: center; padding: 16px; background: rgba(0, 0, 0, 0.45); }
      .pc__dialog {
        width: min(440px, 100%); max-height: 100%; overflow-y: auto; box-sizing: border-box; padding: 20px;
        display: flex; flex-direction: column; gap: 12px; background: var(--ely-surface-card);
        border: 1px solid var(--ely-border); border-radius: var(--ely-radius-lg); box-shadow: var(--ely-shadow-md);
      }
      .pc__title { margin: 0; font-size: 16px; }
      .pc__field { display: flex; flex-direction: column; gap: 4px; font-size: 12px; font-weight: 600; color: var(--ely-text-muted); }
      .pc__input {
        padding: 8px 10px; font: inherit; font-size: 13px; color: var(--ely-text); background: var(--ely-surface-card);
        border: 1px solid var(--ely-border-strong); border-radius: var(--ely-radius-sm);
      }
      .pc__foot { display: flex; justify-content: flex-end; gap: 8px; }
    `,
  ],
})
export class TontinePackChoicesComponent {
  readonly packName = input<string | null>(null);
  readonly slots = input.required<TontineChoiceSlot[]>();
  readonly editable = input(true);
  /** Choix confirmés, un par poste à variantes. */
  readonly chosen = output<TontineChoice[]>();

  readonly choiceSlots = computed(() => this.slots().filter((s) => s.variants.length > 1));
  readonly customizable = computed(() => this.choiceSlots().length > 0);
  readonly dialogOpen = signal(false);
  draft: Record<number, number> = {};

  open(): void {
    this.draft = Object.fromEntries(this.choiceSlots().map((s) => [s.packItemId, s.articleId]));
    this.dialogOpen.set(true);
  }

  confirm(): void {
    this.dialogOpen.set(false);
    this.chosen.emit(
      this.choiceSlots().map((s) => ({ packItemId: s.packItemId, articleId: this.draft[s.packItemId] })),
    );
  }

  articleName(slot: TontineChoiceSlot, articleId: number): string {
    return slot.variants.find((v) => v.articleId === articleId)?.articleName ?? '';
  }
}
