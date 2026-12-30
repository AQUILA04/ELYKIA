import { ChangeDetectionStrategy, Component, DestroyRef, OnInit, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { DialogRef } from '@angular/cdk/dialog';
import { DecimalPipe } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { Subject, of } from 'rxjs';
import { catchError, debounceTime, distinctUntilChanged, switchMap } from 'rxjs/operators';
import { Article, ItemService } from '@features/article/service/item.service';
import { AlertService } from '@shared/service/alert.service';
import { TontineSessionService } from '../../services/tontine-session.service';
import { TontineSession, TontineSessionStatus } from '../../types/tontine.types';
import { TontinePackV2Service, TontinePackView } from '../../services/tontine-pack-v2.service';

interface DraftLine {
  uid: number;
  article: Article | null;
  query: string;
  quantity: number;
  open: boolean;
}

/**
 * Modale « Nouveau pack » (brouillon) — CDK Dialog, même habillage que les dialogues Elykia
 * (`elykia-alert-dialog-panel`), tokens `--ely-*` uniquement.
 * Résultat : le pack créé, ou `undefined` si l'utilisateur annule.
 */
/** @deprecated composition libre, remplacée par {@link TontinePackOfferDialogComponent}. */
@Component({
  selector: 'app-tontine-pack-create-dialog',
  standalone: true,
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [FormsModule, DecimalPipe],
  template: `
    <div class="pcd" role="dialog" aria-modal="true" aria-labelledby="pcd-title" data-testid="e2e-pack-create-dialog">
      <header class="pcd__head">
        <span class="pcd__icon" aria-hidden="true">
          <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round">
            <path d="M21 8l-9-5-9 5v8l9 5 9-5V8z" />
            <path d="M3 8l9 5 9-5" />
            <path d="M12 13v8" />
          </svg>
        </span>
        <div>
          <h2 id="pcd-title" class="pcd__title">Nouveau pack prédéfini</h2>
          <p class="pcd__sub">
            Le pack est créé en brouillon. Les prix tontine par article et la répartition du prix du pack sont
            calculés à l'enregistrement ; le pack pourra ensuite être publié depuis le catalogue.
          </p>
        </div>
      </header>

      <div class="pcd__body">
        <div class="pcd__grid">
          <label class="pcd__field">
            <span>Édition de tontine *</span>
            <select class="pcd__input" name="session" [ngModel]="sessionId()" (ngModelChange)="sessionId.set($event)">
              <option [ngValue]="null" disabled>Choisir une édition…</option>
              @for (s of sessions(); track s.id) {
                <option [ngValue]="s.id">{{ sessionLabel(s) }}</option>
              }
            </select>
          </label>
          <label class="pcd__field">
            <span>Code *</span>
            <input class="pcd__input pcd__mono" name="code" type="text" maxlength="60" placeholder="PACK-OR-2027" [(ngModel)]="code" />
          </label>
          <label class="pcd__field pcd__field--wide">
            <span>Nom du pack *</span>
            <input class="pcd__input" name="name" type="text" maxlength="160" placeholder="Pack Famille Or" [(ngModel)]="name" />
          </label>
          <label class="pcd__field">
            <span>Prix du pack (FCFA) *</span>
            <input class="pcd__input pcd__mono" name="price" type="number" min="1" step="1" [(ngModel)]="packPrice" />
          </label>
          <label class="pcd__field">
            <span>Quota d'inscrits (facultatif)</span>
            <input class="pcd__input pcd__mono" name="quota" type="number" min="1" step="1" placeholder="Illimité" [(ngModel)]="quota" />
          </label>
          <label class="pcd__field pcd__field--wide">
            <span>Description</span>
            <textarea class="pcd__input pcd__textarea" name="description" rows="2" maxlength="500" [(ngModel)]="description"></textarea>
          </label>
        </div>

        <section class="pcd__lines" aria-label="Composition du pack">
          <div class="pcd__lines-head">
            <div>
              <strong>Composition</strong>
              <span class="pcd__hint">2 articles distincts minimum (RG-01)</span>
            </div>
            <button type="button" class="pcd__btn pcd__btn--ghost" (click)="addLine()">+ Ajouter un article</button>
          </div>

          @for (line of lines(); track line.uid; let i = $index) {
            <div class="pcd__line">
              <div class="pcd__combo">
                <label class="pcd__field">
                  <span>Article #{{ i + 1 }}</span>
                  <input
                    class="pcd__input"
                    type="text"
                    autocomplete="off"
                    placeholder="Rechercher un article…"
                    [name]="'article-' + line.uid"
                    [ngModel]="line.query"
                    (ngModelChange)="onQuery(line, $event)"
                    (focus)="line.open = !!line.query && !line.article"
                  />
                </label>
                @if (line.open && results().length) {
                  <ul class="pcd__results" role="listbox">
                    @for (a of results(); track a.id) {
                      <li>
                        <button type="button" class="pcd__result" role="option" (click)="pick(line, a)">
                          <span>{{ a.commercialName || a.name }}</span>
                          <span class="pcd__mono pcd__muted">{{ a.creditSalePrice || a.sellingPrice | number: '1.0-0' }} F</span>
                        </button>
                      </li>
                    }
                  </ul>
                }
              </div>
              <label class="pcd__field pcd__field--qty">
                <span>Quantité</span>
                <input class="pcd__input pcd__mono" type="number" min="1" step="1" [name]="'qty-' + line.uid" [(ngModel)]="line.quantity" />
              </label>
              <button
                type="button"
                class="pcd__btn pcd__btn--warn"
                [disabled]="lines().length <= 2"
                (click)="removeLine(line.uid)"
                aria-label="Retirer cette ligne"
              >
                Retirer
              </button>
            </div>
          }
        </section>

        @if (error()) {
          <p class="pcd__error" role="alert">{{ error() }}</p>
        }
      </div>

      <footer class="pcd__foot">
        <button type="button" class="pcd__btn" (click)="cancel()">Annuler</button>
        <button type="button" class="pcd__btn pcd__btn--primary" [disabled]="saving()" (click)="submit()" data-testid="e2e-pack-create-submit">
          {{ saving() ? 'Création…' : 'Créer le brouillon' }}
        </button>
      </footer>
    </div>
  `,
  styles: [
    `
      :host { display: block; }
      .pcd {
        width: min(720px, calc(100vw - 32px));
        max-height: calc(100vh - 48px);
        display: flex;
        flex-direction: column;
        background: var(--ely-surface-card);
        border: 1px solid var(--ely-border);
        border-radius: var(--ely-radius-lg);
        box-shadow: var(--ely-shadow-md);
        font-family: var(--ely-font-sans);
        color: var(--ely-text);
        box-sizing: border-box;
      }
      .pcd__head { display: flex; gap: 14px; padding: 20px 24px 12px; align-items: flex-start; }
      .pcd__icon {
        flex-shrink: 0; width: 44px; height: 44px; border-radius: var(--ely-radius-md);
        display: flex; align-items: center; justify-content: center;
        background: var(--ely-color-primary-subtle); color: var(--ely-color-primary);
      }
      .pcd__icon svg { width: 22px; height: 22px; }
      .pcd__title { margin: 0 0 4px; font-size: 17px; font-weight: 700; }
      .pcd__sub { margin: 0; font-size: 13px; line-height: 1.45; color: var(--ely-text-muted); }
      .pcd__body { padding: 8px 24px 16px; overflow-y: auto; display: flex; flex-direction: column; gap: 16px; }
      .pcd__grid { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 12px; }
      .pcd__field { display: flex; flex-direction: column; gap: 4px; font-size: 12px; font-weight: 600; color: var(--ely-text-muted); }
      .pcd__field--wide { grid-column: 1 / -1; }
      .pcd__input {
        padding: 8px 10px; font-size: 13px; font-family: inherit; color: var(--ely-text);
        background: var(--ely-surface-card); border: 1px solid var(--ely-border-strong);
        border-radius: var(--ely-radius-sm); box-sizing: border-box; width: 100%;
      }
      .pcd__input:focus-visible { outline: 2px solid var(--ely-color-primary); outline-offset: 1px; }
      .pcd__textarea { resize: vertical; min-height: 56px; }
      .pcd__mono { font-family: var(--ely-font-mono); font-variant-numeric: tabular-nums; }
      .pcd__muted { color: var(--ely-text-muted); }
      .pcd__lines { display: flex; flex-direction: column; gap: 10px; padding: 12px; border: 1px solid var(--ely-border); border-radius: var(--ely-radius-md); background: var(--ely-surface-page); }
      .pcd__lines-head { display: flex; align-items: center; justify-content: space-between; gap: 8px; flex-wrap: wrap; font-size: 13px; }
      .pcd__hint { margin-left: 8px; font-size: 12px; color: var(--ely-text-subtle); }
      .pcd__line { display: grid; grid-template-columns: minmax(0, 1fr) 96px auto; gap: 10px; align-items: end; }
      .pcd__combo { position: relative; }
      .pcd__results {
        position: absolute; z-index: 5; left: 0; right: 0; top: 100%; margin: 4px 0 0; padding: 4px; list-style: none;
        max-height: 220px; overflow-y: auto; background: var(--ely-surface-card);
        border: 1px solid var(--ely-border-strong); border-radius: var(--ely-radius-sm); box-shadow: var(--ely-shadow-md);
      }
      .pcd__result {
        display: flex; justify-content: space-between; gap: 12px; width: 100%; padding: 8px 10px; text-align: left;
        background: transparent; border: 0; border-radius: var(--ely-radius-sm); font: inherit; font-size: 13px;
        color: var(--ely-text); cursor: pointer;
      }
      .pcd__result:hover, .pcd__result:focus-visible { background: var(--ely-color-primary-subtle); outline: none; }
      .pcd__foot { display: flex; justify-content: flex-end; gap: 8px; padding: 14px 24px 20px; border-top: 1px solid var(--ely-border); }
      .pcd__btn {
        padding: 8px 14px; border-radius: var(--ely-radius-sm); border: 1px solid var(--ely-border-strong);
        background: var(--ely-surface-card); color: var(--ely-text); font: inherit; font-size: 13px; font-weight: 600; cursor: pointer;
      }
      .pcd__btn:disabled { opacity: 0.5; cursor: not-allowed; }
      .pcd__btn--primary { background: var(--ely-color-primary); border-color: var(--ely-color-primary); color: var(--ely-color-on-primary); }
      .pcd__btn--ghost { background: transparent; color: var(--ely-color-primary); border-color: var(--ely-color-primary); }
      .pcd__btn--warn { background: var(--ely-status-warn-bg); border-color: var(--ely-status-warn); color: var(--ely-status-warn); }
      .pcd__error {
        margin: 0; padding: 10px 12px; font-size: 13px; border-radius: var(--ely-radius-sm);
        background: var(--ely-status-late-bg); color: var(--ely-status-late); border: 1px solid var(--ely-status-late);
      }
      @media (max-width: 640px) {
        .pcd__grid { grid-template-columns: 1fr; }
        .pcd__line { grid-template-columns: 1fr 80px; }
        .pcd__line .pcd__btn { grid-column: 1 / -1; }
      }
    `,
  ],
})
export class TontinePackCreateDialogComponent implements OnInit {
  private readonly dialogRef = inject<DialogRef<TontinePackView | undefined>>(DialogRef);
  private readonly packService = inject(TontinePackV2Service);
  private readonly sessionService = inject(TontineSessionService);
  private readonly itemService = inject(ItemService);
  private readonly alerts = inject(AlertService);
  private readonly destroyRef = inject(DestroyRef);

  private uid = 0;
  private readonly query$ = new Subject<string>();

  readonly sessions = signal<TontineSession[]>([]);
  readonly sessionId = signal<number | null>(null);
  readonly results = signal<Article[]>([]);
  readonly lines = signal<DraftLine[]>([this.newLine(), this.newLine()]);
  readonly saving = signal(false);
  readonly error = signal<string | null>(null);

  code = '';
  name = '';
  description = '';
  packPrice: number | null = null;
  quota: number | null = null;

  ngOnInit(): void {
    this.sessionService
      .getAllSessions()
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: (res) => {
          const list = (res.data ?? []).filter((s) => s.status !== TontineSessionStatus.CLOSED);
          this.sessions.set(list);
          const active = list.find((s) => s.status === TontineSessionStatus.ACTIVE) ?? list[0];
          if (active) this.sessionId.set(active.id);
        },
        error: () => this.error.set('Impossible de charger les éditions de tontine.'),
      });

    this.query$
      .pipe(
        debounceTime(250),
        distinctUntilChanged(),
        switchMap((q) =>
          q.trim().length < 2
            ? of([] as Article[])
            : this.itemService.getEnabledArticlesPage(0, 8, 'name,asc', q).pipe(
                switchMap((r) => of(r?.data?.content ?? [])),
                catchError(() => of([] as Article[])),
              ),
        ),
        takeUntilDestroyed(this.destroyRef),
      )
      .subscribe((list) => this.results.set(list));
  }

  sessionLabel(s: TontineSession): string {
    return s.name || s.code || `Tontine ${s.year}`;
  }

  addLine(): void {
    this.lines.update((l) => [...l, this.newLine()]);
  }

  removeLine(uid: number): void {
    this.lines.update((l) => (l.length > 2 ? l.filter((x) => x.uid !== uid) : l));
  }

  onQuery(line: DraftLine, value: string): void {
    line.query = value;
    line.article = null;
    line.open = true;
    this.lines().forEach((l) => {
      if (l !== line) l.open = false;
    });
    this.query$.next(value);
  }

  pick(line: DraftLine, article: Article): void {
    const alreadyUsed = this.lines().some((l) => l !== line && l.article?.id === article.id);
    if (alreadyUsed) {
      this.alerts.showWarning('Cet article figure déjà dans le pack (RG-01 : articles distincts).');
      return;
    }
    line.article = article;
    line.query = article.commercialName || article.name;
    line.open = false;
    this.results.set([]);
    this.lines.update((l) => [...l]);
  }

  cancel(): void {
    this.dialogRef.close(undefined);
  }

  submit(): void {
    this.error.set(null);
    const items = this.lines()
      .filter((l) => l.article && l.quantity > 0)
      .map((l) => ({ articleId: l.article!.id, quantity: Number(l.quantity) }));
    if (!this.sessionId() || !this.code.trim() || !this.name.trim() || !this.packPrice || this.packPrice <= 0) {
      this.error.set("Renseignez l'édition, le code, le nom et un prix de pack strictement positif.");
      return;
    }
    if (items.length < 2) {
      this.error.set('Sélectionnez au moins 2 articles distincts dans la liste de recherche.');
      return;
    }
    this.saving.set(true);
    this.packService
      .createPack({
        tontineSessionId: this.sessionId()!,
        code: this.code.trim(),
        name: this.name.trim(),
        description: this.description.trim() || null,
        scopeAllAgencies: true,
        packPrice: Number(this.packPrice),
        quota: this.quota ? Number(this.quota) : null,
        items,
      })
      .subscribe({
        next: (created) => {
          this.saving.set(false);
          this.dialogRef.close(created);
        },
        error: (err) => {
          this.saving.set(false);
          this.error.set(err?.error?.message || 'Impossible de créer le pack.');
        },
      });
  }

  private newLine(): DraftLine {
    return { uid: ++this.uid, article: null, query: '', quantity: 1, open: false };
  }
}
