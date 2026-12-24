import { CommonModule } from '@angular/common';
import { Component, Input, OnChanges, SimpleChanges, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { NgxPermissionsModule } from 'ngx-permissions';
import { ArticleSubstituteOption, ArticleSubstituteService } from '@shared/service/article-substitute.service';
import { AlertService } from '@shared/service/alert.service';

@Component({
  selector: 'app-article-substitutes',
  standalone: true,
  imports: [CommonModule, FormsModule, NgxPermissionsModule],
  template: `
    <div class="card section-panel" data-testid="e2e-article-substitutes">
      <div class="panel-title">Substituts de même type</div>
      <p class="hint">Si le stock est insuffisant, ces articles peuvent être proposés à la place. Chaque substitut garde son prix.</p>
      @if (configured().length === 0) {
        <p class="empty">Aucun substitut associé.</p>
      } @else {
        <ul class="sub-list">
          @for (item of configured(); track item.articleId) {
            <li>{{ item.commercialName || item.name }}</li>
          }
        </ul>
      }
      <div *ngxPermissionsOnly="['ROLE_EDIT_ARTICLE']" class="edit-block">
        <label>
          Ajouter un substitut
          <select [(ngModel)]="selectedCandidateId">
            <option [ngValue]="null">Choisir un article du même type</option>
            @for (candidate of candidates(); track candidate.articleId) {
              <option [ngValue]="candidate.articleId">{{ candidate.commercialName || candidate.name }}</option>
            }
          </select>
        </label>
        <button type="button" class="btn" (click)="addSelected()" [disabled]="!selectedCandidateId">Associer</button>
        @if (configured().length > 0) {
          <button type="button" class="btn btn-clear" (click)="clearAll()">Retirer tous les substituts</button>
        }
      </div>
    </div>
  `,
  styles: [`
    .section-panel { margin-top: 16px; padding: 16px; }
    .panel-title { font-weight: 700; margin-bottom: 8px; color: var(--ely-text); }
    .hint, .empty { color: var(--ely-text-muted); font-size: 13px; }
    .sub-list { margin: 8px 0 12px; padding-left: 18px; }
    .edit-block { display: flex; flex-wrap: wrap; gap: 8px; align-items: end; }
    label { display: flex; flex-direction: column; gap: 4px; font-size: 12px; }
    select { min-width: 220px; padding: 6px 8px; }
    .btn { padding: 6px 12px; border-radius: var(--ely-radius-sm); border: 1px solid var(--ely-border); background: var(--ely-primary); color: var(--ely-on-primary, #fff); cursor: pointer; }
    .btn-clear { background: var(--ely-surface); color: var(--ely-text); }
  `],
})
export class ArticleSubstitutesComponent implements OnChanges {
  private readonly substituteService = inject(ArticleSubstituteService);
  private readonly alert = inject(AlertService);

  @Input() articleId?: number | null;

  readonly configured = signal<ArticleSubstituteOption[]>([]);
  readonly candidates = signal<ArticleSubstituteOption[]>([]);
  selectedCandidateId: number | null = null;

  ngOnChanges(changes: SimpleChanges): void {
    if (changes['articleId'] && this.articleId) {
      this.reload();
    }
  }

  addSelected(): void {
    if (!this.articleId || !this.selectedCandidateId) {
      return;
    }
    const ids = [...this.configured().map((item) => item.articleId), this.selectedCandidateId];
    this.substituteService.replace(this.articleId, ids).subscribe({
      next: (items) => {
        this.configured.set(items);
        this.selectedCandidateId = null;
        this.reloadCandidates();
      },
      error: (err) => this.alert.showError(err?.error?.message || 'Impossible d\'associer ce substitut.'),
    });
  }

  clearAll(): void {
    if (!this.articleId) {
      return;
    }
    this.substituteService.replace(this.articleId, []).subscribe({
      next: (items) => {
        this.configured.set(items);
        this.reloadCandidates();
      },
      error: (err) => this.alert.showError(err?.error?.message || 'Impossible de retirer les substituts.'),
    });
  }

  private reload(): void {
    if (!this.articleId) {
      return;
    }
    this.substituteService.listConfigured(this.articleId).subscribe({
      next: (items) => this.configured.set(items),
      error: () => this.configured.set([]),
    });
    this.reloadCandidates();
  }

  private reloadCandidates(): void {
    if (!this.articleId) {
      return;
    }
    this.substituteService.listCandidates(this.articleId).subscribe({
      next: (items) => {
        const taken = new Set(this.configured().map((item) => item.articleId));
        this.candidates.set(items.filter((item) => !taken.has(item.articleId)));
      },
      error: () => this.candidates.set([]),
    });
  }
}
