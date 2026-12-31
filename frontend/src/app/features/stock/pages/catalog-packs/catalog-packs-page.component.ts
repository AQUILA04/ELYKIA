import { CommonModule } from '@angular/common';
import { ChangeDetectionStrategy, Component, DestroyRef, OnInit, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { FormsModule } from '@angular/forms';
import { NgxPermissionsModule } from 'ngx-permissions';
import { Subject, of } from 'rxjs';
import { catchError, debounceTime, distinctUntilChanged, switchMap } from 'rxjs/operators';
import { Article, ItemService } from '@features/article/service/item.service';
import { ElyDataTableComponent, ElyPageHeaderComponent, ElyPillComponent } from '@shared/ui';
import { AlertService } from '@shared/service/alert.service';
import {
  CatalogPackItemView,
  CatalogPackService,
  CatalogPackStatus,
  CatalogPackUsage,
  CatalogPackView,
  SaveCatalogPackRequest,
} from '../../services/catalog-pack.service';

interface DraftLine {
  uid: number;
  article: Article | null;
  query: string;
  quantity: number;
  open: boolean;
  slotLabel: string;
  variants: Array<{ articleId: number; name: string }>;
  variantQuery: string;
  variantOpen: boolean;
}

@Component({
  selector: 'app-catalog-packs-page',
  standalone: true,
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [
    CommonModule,
    FormsModule,
    NgxPermissionsModule,
    ElyPageHeaderComponent,
    ElyDataTableComponent,
    ElyPillComponent,
  ],
  template: `
    <div class="stock-v2-page" data-testid="e2e-catalog-packs">
      <ely-page-header
        surtitle="STOCK & LOGISTIQUE · CATALOGUE"
        title="Packs"
        subtitle="Composez les packs réutilisables. Le magasinier prépare le brouillon ; le gestionnaire active le pack. Le prix se fixe ensuite sur l'offre d'édition."
        icon="inventory_2"
      >
        <div header-actions>
          <button
            *ngxPermissionsOnly="['ROLE_CATALOG_PACK_DRAFT', 'ROLE_CATALOG_PACK_ACTIVATE', 'ROLE_ADMIN']"
            type="button"
            class="ely-btn ely-btn--primary"
            (click)="startCreate()"
            data-testid="e2e-catalog-pack-new"
          >
            Nouveau pack
          </button>
        </div>
      </ely-page-header>

      <section class="stock-v2-card">
        <div class="stock-v2-toolbar">
          <label class="stock-v2-field">
            <span>Statut</span>
            <select [ngModel]="statusFilter()" (ngModelChange)="onStatus($event)">
              <option [ngValue]="null">Tous</option>
              <option value="DRAFT">Brouillon</option>
              <option value="ACTIVE">Actif</option>
              <option value="ARCHIVED">Archivé</option>
            </select>
          </label>
          <label class="stock-v2-field">
            <span>Recherche</span>
            <input [ngModel]="query()" (ngModelChange)="onQueryFilter($event)" placeholder="Code ou nom" />
          </label>
          <button type="button" class="ely-btn" (click)="load()" [disabled]="loading()">
            {{ loading() ? 'Actualisation…' : 'Actualiser' }}
          </button>
        </div>

        <ely-data-table>
          <table class="ely-table">
            <thead>
              <tr>
                <th>Code</th>
                <th>Pack</th>
                <th>Version</th>
                <th>Articles</th>
                <th>Usages</th>
                <th>Statut</th>
                <th>Actions</th>
              </tr>
            </thead>
            <tbody>
              @for (p of packs(); track p.id) {
                <tr>
                  <td><strong>{{ p.code }}</strong></td>
                  <td>
                    <div>{{ p.name }}</div>
                    @if (p.category) {
                      <div class="muted">{{ p.category }}</div>
                    }
                  </td>
                  <td>v{{ p.currentVersionNumber }}</td>
                  <td>
                    {{ p.items.length }} article(s)
                    @if (p.warnings?.length) {
                      <div class="error" [title]="p.warnings!.join('\n')">Prix des variantes à corriger</div>
                    }
                  </td>
                  <td>{{ usageLabels(p.usages) }}</td>
                  <td><ely-pill [tone]="pillTone(p.status)">{{ statusLabel(p.status) }}</ely-pill></td>
                  <td>
                    <div class="row-actions">
                      <button type="button" class="ely-btn" (click)="openDetail(p)">Voir</button>
                      @if (p.status !== 'ARCHIVED') {
                        <button
                          *ngxPermissionsOnly="['ROLE_CATALOG_PACK_DRAFT', 'ROLE_CATALOG_PACK_ACTIVATE', 'ROLE_ADMIN']"
                          type="button"
                          class="ely-btn"
                          (click)="startEdit(p)"
                        >
                          Modifier
                        </button>
                      }
                      @if (p.status === 'DRAFT') {
                        <button
                          *ngxPermissionsOnly="['ROLE_CATALOG_PACK_ACTIVATE', 'ROLE_ADMIN']"
                          type="button"
                          class="ely-btn ely-btn--primary"
                          (click)="activate(p)"
                        >
                          Activer
                        </button>
                      }
                      @if (p.status !== 'ARCHIVED') {
                        <button
                          *ngxPermissionsOnly="['ROLE_CATALOG_PACK_ACTIVATE', 'ROLE_ADMIN']"
                          type="button"
                          class="ely-btn"
                          (click)="archive(p)"
                        >
                          Archiver
                        </button>
                      }
                    </div>
                  </td>
                </tr>
              } @empty {
                <tr>
                  <td colspan="7" class="muted">Aucun pack dans le catalogue.</td>
                </tr>
              }
            </tbody>
          </table>
        </ely-data-table>
      </section>

      @if (editorOpen()) {
        <section class="stock-v2-card" data-testid="e2e-catalog-pack-editor">
          <h2>{{ editingId() ? 'Modifier le pack' : 'Nouveau pack' }}</h2>
          <div class="stock-v2-grid">
            <label class="stock-v2-field">
              <span>Code *</span>
              <input [(ngModel)]="code" maxlength="60" [disabled]="editingStatus() === 'ACTIVE'" />
            </label>
            <label class="stock-v2-field">
              <span>Nom *</span>
              <input [(ngModel)]="name" maxlength="160" />
            </label>
            <label class="stock-v2-field">
              <span>Catégorie</span>
              <input [(ngModel)]="category" maxlength="120" />
            </label>
            <label class="stock-v2-field stock-v2-field--wide">
              <span>Description</span>
              <textarea [(ngModel)]="description" rows="2"></textarea>
            </label>
          </div>
          <div class="usages">
            <label><input type="checkbox" [ngModel]="usageTontine()" (ngModelChange)="usageTontine.set($event)" /> Tontine</label>
            <label><input type="checkbox" [ngModel]="usageCredit()" (ngModelChange)="usageCredit.set($event)" /> Crédit</label>
            <label><input type="checkbox" [ngModel]="usageCash()" (ngModelChange)="usageCash.set($event)" /> Comptant</label>
          </div>
          <p class="muted">
            Le pack n'a pas de prix de vente. Au moins 2 postes distincts. Chaque poste a un article par défaut ;
            les variantes au choix doivent être au même prix tontine.
          </p>
          @for (line of lines(); track line.uid) {
            <div class="slot" data-testid="e2e-catalog-pack-slot">
              <div class="line">
                <input
                  [(ngModel)]="line.slotLabel"
                  maxlength="255"
                  placeholder="Libellé du poste (ex. Riz)"
                  aria-label="Libellé du poste"
                  data-testid="e2e-slot-label"
                />
                <div class="search">
                  <input
                    [ngModel]="line.query"
                    (ngModelChange)="onLineQuery(line, $event)"
                    placeholder="Article par défaut"
                    aria-label="Article par défaut"
                  />
                  @if (line.open && results().length) {
                    <ul class="suggest">
                      @for (a of results(); track a.id) {
                        <li>
                          <button type="button" (click)="pick(line, a)">{{ a.commercialName || a.name }}</button>
                        </li>
                      }
                    </ul>
                  }
                </div>
                <input type="number" min="1" [(ngModel)]="line.quantity" aria-label="Quantité" />
                <button type="button" class="ely-btn" (click)="removeLine(line.uid)">Retirer</button>
              </div>
              <div class="variants">
                <span class="muted">Variantes au choix :</span>
                @for (v of line.variants; track v.articleId) {
                  <span class="chip">
                    {{ v.name }}
                    <button type="button" (click)="removeVariant(line, v.articleId)" [attr.aria-label]="'Retirer ' + v.name">×</button>
                  </span>
                } @empty {
                  <span class="muted">aucune</span>
                }
                <div class="search search--variant">
                  <input
                    [ngModel]="line.variantQuery"
                    (ngModelChange)="onVariantQuery(line, $event)"
                    placeholder="Ajouter une variante"
                    aria-label="Ajouter une variante"
                    data-testid="e2e-slot-variant-search"
                  />
                  @if (line.variantOpen && results().length) {
                    <ul class="suggest">
                      @for (a of results(); track a.id) {
                        <li>
                          <button type="button" (click)="pickVariant(line, a)">{{ a.commercialName || a.name }}</button>
                        </li>
                      }
                    </ul>
                  }
                </div>
              </div>
            </div>
          }
          <button type="button" class="ely-btn" (click)="addLine()">Ajouter un poste</button>
          @if (formError()) {
            <p class="error">{{ formError() }}</p>
          }
          <div class="footer">
            <button type="button" class="ely-btn" (click)="closeEditor()">Annuler</button>
            <button type="button" class="ely-btn ely-btn--primary" (click)="save()" [disabled]="saving()">
              Enregistrer le brouillon
            </button>
          </div>
        </section>
      }

      @if (detail()) {
        <section class="stock-v2-card">
          <h2>{{ detail()!.name }} · versions</h2>
          @for (warning of detail()!.warnings ?? []; track warning) {
            <p class="error">{{ warning }}</p>
          }
          @for (v of detail()!.versions; track v.id) {
            <div class="version">
              <strong>Version {{ v.versionNumber }}</strong>
              <ul>
                @for (item of v.items; track item.id) {
                  <li>
                    @if (item.slotLabel && item.slotLabel !== item.articleName) {
                      <strong>{{ item.slotLabel }} :</strong>
                    }
                    {{ item.articleName }} × {{ item.quantity }}
                    @if ((item.variants?.length ?? 0) > 1) {
                      <span class="muted"> · au choix : {{ variantNames(item) }}</span>
                    }
                    @if (!item.articleEnabled) {
                      <span class="muted"> (article désactivé)</span>
                    }
                  </li>
                }
              </ul>
            </div>
          }
          <button type="button" class="ely-btn" (click)="detail.set(null)">Fermer</button>
        </section>
      }
    </div>
  `,
  styles: [
    `
      .stock-v2-page { display: flex; flex-direction: column; gap: 16px; font-family: var(--ely-font-sans); }
      .stock-v2-card {
        padding: 18px; background: var(--ely-surface-card); border: 1px solid var(--ely-border);
        border-radius: var(--ely-radius-md); display: flex; flex-direction: column; gap: 16px;
      }
      .stock-v2-toolbar, .row-actions, .footer, .usages { display: flex; gap: 8px; flex-wrap: wrap; align-items: flex-end; }
      .stock-v2-grid { display: grid; grid-template-columns: repeat(3, minmax(0, 1fr)); gap: 14px; }
      .stock-v2-field { display: flex; flex-direction: column; gap: 6px; font-size: 12px; color: var(--ely-text-muted); }
      .stock-v2-field--wide { grid-column: 1 / -1; }
      .stock-v2-field input, .stock-v2-field select, .stock-v2-field textarea, .line input {
        padding: 7px 10px; border: 1px solid var(--ely-border-strong); border-radius: var(--ely-radius-sm);
        color: var(--ely-text); background: var(--ely-surface-card);
      }
      .ely-btn {
        padding: 8px 12px; border-radius: var(--ely-radius-sm); font-size: 12px; font-weight: 600; cursor: pointer;
        border: 1px solid var(--ely-border-strong); background: var(--ely-surface-card); color: var(--ely-text);
      }
      .ely-btn--primary {
        border-color: var(--ely-color-primary); background: var(--ely-color-primary); color: var(--ely-color-on-primary);
      }
      .muted { color: var(--ely-text-muted); font-size: 12px; }
      .error { color: var(--ely-status-late); }
      .slot { display: flex; flex-direction: column; gap: 6px; border-top: 1px solid var(--ely-border); padding-top: 10px; }
      .line { display: grid; grid-template-columns: 200px 1fr 90px auto; gap: 8px; }
      .search { position: relative; display: flex; flex-direction: column; }
      .search--variant { min-width: 240px; }
      .search--variant input {
        padding: 7px 10px; border: 1px solid var(--ely-border-strong); border-radius: var(--ely-radius-sm);
        color: var(--ely-text); background: var(--ely-surface-card);
      }
      .variants { display: flex; gap: 8px; flex-wrap: wrap; align-items: center; }
      .chip {
        display: inline-flex; gap: 6px; align-items: center; padding: 3px 8px; font-size: 12px;
        border: 1px solid var(--ely-border-strong); border-radius: var(--ely-radius-sm);
      }
      .chip button { border: 0; background: transparent; cursor: pointer; color: var(--ely-text-muted); }
      .suggest {
        position: absolute; z-index: 2; top: 38px; left: 0; right: 0; margin: 0; padding: 4px;
        list-style: none; background: var(--ely-surface-card); border: 1px solid var(--ely-border);
      }
      .suggest button { width: 100%; text-align: left; border: 0; background: transparent; padding: 6px; cursor: pointer; }
      .version { border-top: 1px solid var(--ely-border); padding-top: 8px; }
      @media (max-width: 900px) { .stock-v2-grid, .line { grid-template-columns: 1fr; } }
    `,
  ],
})
export class CatalogPacksPageComponent implements OnInit {
  private readonly service = inject(CatalogPackService);
  private readonly itemsApi = inject(ItemService);
  private readonly alert = inject(AlertService);
  private readonly destroyRef = inject(DestroyRef);

  readonly packs = signal<CatalogPackView[]>([]);
  readonly loading = signal(false);
  readonly statusFilter = signal<CatalogPackStatus | null>(null);
  readonly query = signal('');
  readonly editorOpen = signal(false);
  readonly editingId = signal<number | null>(null);
  readonly editingStatus = signal<CatalogPackStatus | null>(null);
  readonly saving = signal(false);
  readonly formError = signal<string | null>(null);
  readonly detail = signal<CatalogPackView | null>(null);
  readonly results = signal<Article[]>([]);
  readonly lines = signal<DraftLine[]>([]);
  readonly usageTontine = signal(true);
  readonly usageCredit = signal(false);
  readonly usageCash = signal(false);

  code = '';
  name = '';
  category = '';
  description = '';
  private uid = 0;
  private readonly articleQuery$ = new Subject<string>();

  ngOnInit(): void {
    this.load();
    this.articleQuery$
      .pipe(
        debounceTime(250),
        distinctUntilChanged(),
        switchMap((q) =>
          q.trim().length < 2
            ? of([] as Article[])
            : this.itemsApi.getEnabledArticlesPage(0, 8, 'name,asc', q).pipe(
                switchMap((r) => of(r?.data?.content ?? [])),
                catchError(() => of([] as Article[])),
              ),
        ),
        takeUntilDestroyed(this.destroyRef),
      )
      .subscribe((list) => this.results.set(list));
  }

  load(): void {
    this.loading.set(true);
    this.service.list(this.statusFilter(), this.query(), 0, 50).subscribe({
      next: (page) => {
        this.packs.set(page?.content ?? []);
        this.loading.set(false);
      },
      error: (err) => {
        this.loading.set(false);
        this.alert.showError(err?.error?.message || 'Impossible de charger le catalogue des packs.');
      },
    });
  }

  onStatus(status: CatalogPackStatus | null): void {
    this.statusFilter.set(status);
    this.load();
  }

  onQueryFilter(value: string): void {
    this.query.set(value);
    this.load();
  }

  startCreate(): void {
    this.editingId.set(null);
    this.editingStatus.set('DRAFT');
    this.code = '';
    this.name = '';
    this.category = '';
    this.description = '';
    this.usageTontine.set(true);
    this.usageCredit.set(false);
    this.usageCash.set(false);
    this.lines.set([this.newLine(), this.newLine()]);
    this.formError.set(null);
    this.editorOpen.set(true);
  }

  startEdit(pack: CatalogPackView): void {
    this.editingId.set(pack.id);
    this.editingStatus.set(pack.status);
    this.code = pack.code;
    this.name = pack.name;
    this.category = pack.category ?? '';
    this.description = pack.description ?? '';
    this.usageTontine.set(pack.usages.includes('TONTINE'));
    this.usageCredit.set(pack.usages.includes('CREDIT'));
    this.usageCash.set(pack.usages.includes('CASH'));
    this.lines.set(
      pack.items.map((item) => ({
        uid: ++this.uid,
        article: {
          id: item.articleId,
          name: item.articleName,
          marque: '',
          type: '',
          purchasePrice: 0,
          sellingPrice: 0,
        },
        query: item.articleName,
        quantity: item.quantity,
        open: false,
        slotLabel: item.slotLabel ?? item.articleName,
        variants: (item.variants ?? [])
          .filter((v) => v.articleId !== item.articleId)
          .map((v) => ({ articleId: v.articleId, name: v.articleName })),
        variantQuery: '',
        variantOpen: false,
      })),
    );
    this.formError.set(null);
    this.editorOpen.set(true);
  }

  closeEditor(): void {
    this.editorOpen.set(false);
  }

  addLine(): void {
    this.lines.update((rows) => [...rows, this.newLine()]);
  }

  removeLine(uid: number): void {
    this.lines.update((rows) => (rows.length > 2 ? rows.filter((r) => r.uid !== uid) : rows));
  }

  onLineQuery(line: DraftLine, value: string): void {
    line.query = value;
    line.article = null;
    line.open = true;
    this.closeSuggestions(line, 'default');
    this.articleQuery$.next(value);
  }

  onVariantQuery(line: DraftLine, value: string): void {
    line.variantQuery = value;
    line.variantOpen = true;
    this.closeSuggestions(line, 'variant');
    this.articleQuery$.next(value);
  }

  pickVariant(line: DraftLine, article: Article): void {
    if (article.id != null && article.id !== line.article?.id && !line.variants.some((v) => v.articleId === article.id)) {
      line.variants = [...line.variants, { articleId: article.id, name: article.commercialName || article.name }];
    }
    line.variantQuery = '';
    line.variantOpen = false;
    this.results.set([]);
  }

  removeVariant(line: DraftLine, articleId: number): void {
    line.variants = line.variants.filter((v) => v.articleId !== articleId);
  }

  variantNames(item: CatalogPackItemView): string {
    return (item.variants ?? []).map((v) => v.articleName).join(', ');
  }

  pick(line: DraftLine, article: Article): void {
    line.article = article;
    line.query = article.commercialName || article.name;
    line.open = false;
    line.variants = line.variants.filter((v) => v.articleId !== article.id);
    if (!line.slotLabel.trim()) {
      line.slotLabel = article.commercialName || article.name;
    }
    this.results.set([]);
  }

  save(): void {
    const usages: CatalogPackUsage[] = [];
    if (this.usageTontine()) usages.push('TONTINE');
    if (this.usageCredit()) usages.push('CREDIT');
    if (this.usageCash()) usages.push('CASH');
    const items = this.lines()
      .filter((l) => l.article)
      .map((l) => ({
        articleId: l.article!.id!,
        defaultArticleId: l.article!.id!,
        quantity: Number(l.quantity) || 0,
        slotLabel: l.slotLabel.trim() || null,
        variants: l.variants.map((v, index) => ({ articleId: v.articleId, sortOrder: index + 1 })),
      }));
    if (!this.code.trim() || !this.name.trim()) {
      this.formError.set('Le code et le nom sont obligatoires.');
      return;
    }
    if (items.length < 2) {
      this.formError.set('Ajoutez au moins 2 articles distincts.');
      return;
    }
    if (!usages.length) {
      this.formError.set('Cochez au moins un usage.');
      return;
    }
    const req: SaveCatalogPackRequest = {
      code: this.code.trim(),
      name: this.name.trim(),
      description: this.description.trim() || null,
      category: this.category.trim() || null,
      usages,
      items,
    };
    this.saving.set(true);
    const call = this.editingId() ? this.service.update(this.editingId()!, req) : this.service.create(req);
    call.subscribe({
      next: (saved) => {
        this.saving.set(false);
        this.editorOpen.set(false);
        if (saved?.warnings?.length) {
          this.alert.showError(saved.warnings.join(' '));
        } else {
          this.alert.toastSuccess('Pack enregistré.');
        }
        this.load();
      },
      error: (err) => {
        this.saving.set(false);
        this.formError.set(err?.error?.message || 'Enregistrement impossible.');
      },
    });
  }

  activate(pack: CatalogPackView): void {
    this.alert.showConfirmation('Activer le pack', `Activer « ${pack.name} » ?`, 'Activer', 'Annuler').then((ok) => {
      if (!ok) return;
      this.service.activate(pack.id).subscribe({
        next: () => {
          this.alert.toastSuccess('Pack activé.');
          this.load();
        },
        error: (err) => this.alert.showError(err?.error?.message || 'Activation refusée.'),
      });
    });
  }

  archive(pack: CatalogPackView): void {
    this.alert.showConfirmation('Archiver le pack', `Archiver « ${pack.name} » ?`, 'Archiver', 'Annuler').then((ok) => {
      if (!ok) return;
      this.service.archive(pack.id).subscribe({
        next: () => {
          this.alert.toastSuccess('Pack archivé.');
          this.load();
        },
        error: (err) => this.alert.showError(err?.error?.message || 'Archivage refusé.'),
      });
    });
  }

  openDetail(pack: CatalogPackView): void {
    this.service.get(pack.id).subscribe({
      next: (full) => this.detail.set(full),
      error: (err) => this.alert.showError(err?.error?.message || 'Détail indisponible.'),
    });
  }

  statusLabel(status: CatalogPackStatus): string {
    return status === 'DRAFT' ? 'Brouillon' : status === 'ACTIVE' ? 'Actif' : 'Archivé';
  }

  pillTone(status: CatalogPackStatus): 'warn' | 'ok' | 'neutral' {
    return status === 'DRAFT' ? 'warn' : status === 'ACTIVE' ? 'ok' : 'neutral';
  }

  usageLabels(usages: CatalogPackUsage[]): string {
    const labels: Record<CatalogPackUsage, string> = { TONTINE: 'Tontine', CREDIT: 'Crédit', CASH: 'Comptant' };
    return (usages ?? []).map((u) => labels[u] ?? u).join(', ');
  }

  private newLine(): DraftLine {
    return {
      uid: ++this.uid,
      article: null,
      query: '',
      quantity: 1,
      open: false,
      slotLabel: '',
      variants: [],
      variantQuery: '',
      variantOpen: false,
    };
  }

  /** Une seule liste de suggestions ouverte à la fois : les résultats sont partagés. */
  private closeSuggestions(active: DraftLine, field: 'default' | 'variant'): void {
    for (const line of this.lines()) {
      if (line !== active || field !== 'default') line.open = false;
      if (line !== active || field !== 'variant') line.variantOpen = false;
    }
    this.results.set([]);
  }
}
