import { CommonModule } from '@angular/common';
import { Component, EventEmitter, Input, OnChanges, Output, SimpleChanges, inject, signal } from '@angular/core';
import { ArticleSubstituteOption, ArticleSubstituteService } from '@shared/service/article-substitute.service';

@Component({
  selector: 'app-article-substitute-picker',
  standalone: true,
  imports: [CommonModule],
  template: `
    @if (substitutes().length > 0) {
      <div class="substitute-banner">
        <div class="substitute-header">
          <strong>Stock insuffisant — substituts disponibles (même type)</strong>
          <span class="substitute-hint">Chaque substitut conserve son propre prix.</span>
        </div>
        <div class="substitute-list">
          @for (sub of substitutes(); track sub.articleId) {
            <button type="button" class="substitute-item" [attr.data-testid]="'e2e-article-substitute-' + sub.articleId" (click)="selectSubstitute.emit(sub)">
              <span class="sub-name">{{ sub.commercialName || sub.name }}</span>
              <span class="sub-meta">
                Dispo : {{ sub.availableQuantity }} · Prix : {{ priceFor(sub) | number:'1.0-0' }} FCFA
              </span>
            </button>
          }
        </div>
      </div>
    }
  `,
  styles: [`
    .substitute-banner {
      margin-top: 8px;
      padding: 10px 12px;
      border-radius: var(--ely-radius-sm);
      border: 1px solid var(--ely-warning);
      background: var(--ely-warning-soft);
    }
    .substitute-header {
      display: flex;
      flex-wrap: wrap;
      justify-content: space-between;
      gap: 6px;
      font-size: 12px;
      margin-bottom: 8px;
      color: var(--ely-text);
    }
    .substitute-hint {
      color: var(--ely-text-muted);
    }
    .substitute-list {
      display: flex;
      flex-wrap: wrap;
      gap: 8px;
    }
    .substitute-item {
      display: flex;
      flex-direction: column;
      align-items: flex-start;
      padding: 6px 10px;
      border-radius: var(--ely-radius-sm);
      border: 1px solid var(--ely-border);
      background: var(--ely-surface);
      cursor: pointer;
      text-align: left;
    }
    .sub-name {
      font-weight: 700;
      font-size: 12px;
      color: var(--ely-primary);
    }
    .sub-meta {
      font-size: 11px;
      color: var(--ely-text-muted);
    }
  `],
})
export class ArticleSubstitutePickerComponent implements OnChanges {
  private readonly substituteService = inject(ArticleSubstituteService);

  @Input() articleId?: number | null;
  @Input() channel: 'WAREHOUSE' | 'CREDIT' | 'TONTINE' = 'WAREHOUSE';
  @Input() commercial?: string | null;
  @Input() requestedQuantity = 1;
  @Input() priceMode: 'CREDIT' | 'CASH' = 'CREDIT';

  @Output() selectSubstitute = new EventEmitter<ArticleSubstituteOption>();

  readonly substitutes = signal<ArticleSubstituteOption[]>([]);

  ngOnChanges(changes: SimpleChanges): void {
    if (this.articleId && (changes['articleId'] || changes['channel'] || changes['commercial'] || changes['requestedQuantity'])) {
      this.substituteService
        .findAvailable(this.articleId, this.channel, this.requestedQuantity, this.commercial ?? undefined)
        .subscribe({
          next: (items) => this.substitutes.set(items),
          error: () => this.substitutes.set([]),
        });
    } else if (!this.articleId) {
      this.substitutes.set([]);
    }
  }

  priceFor(sub: ArticleSubstituteOption): number {
    return this.priceMode === 'CASH' ? (sub.sellingPrice ?? 0) : (sub.creditSalePrice ?? sub.sellingPrice ?? 0);
  }
}
