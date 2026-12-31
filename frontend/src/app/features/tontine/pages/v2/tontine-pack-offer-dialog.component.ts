import { ChangeDetectionStrategy, Component, DestroyRef, OnInit, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { DIALOG_DATA, DialogRef } from '@angular/cdk/dialog';
import { DecimalPipe } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { Subject, of } from 'rxjs';
import { catchError, debounceTime, switchMap } from 'rxjs/operators';
import { CatalogPackService, CatalogPackView } from '@features/stock/services/catalog-pack.service';
import { GestionService } from '@features/gestion/service/gestion.service';
import { TontineSessionService } from '../../services/tontine-session.service';
import { TontineSession, TontineSessionStatus } from '../../types/tontine.types';
import {
  SaveTontineOfferRequest,
  TontineOfferPreview,
  TontinePackV2Service,
  TontinePackView,
} from '../../services/tontine-pack-v2.service';

/**
 * Ajout ou modification d'une offre d'édition à partir d'un pack de Stock > Packs.
 * La composition est affichée, jamais saisie. La mise proposée suit le prix.
 */
@Component({
  selector: 'app-tontine-pack-offer-dialog',
  standalone: true,
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [FormsModule, DecimalPipe],
  template: `
    <div class="pod" role="dialog" aria-modal="true" aria-labelledby="pod-title" data-testid="e2e-pack-offer-dialog">
      <h2 id="pod-title" class="pod__title">{{ offer ? "Modifier l'offre" : 'Ajouter depuis le catalogue' }}</h2>
      <p class="pod__muted">La composition vient du pack du catalogue (Stock &gt; Packs).</p>

      <div class="pod__grid">
        <label class="pod__field">
          <span>Édition de tontine *</span>
          <select class="pod__input" name="session" [disabled]="!!offer" [ngModel]="sessionId()" (ngModelChange)="sessionId.set($event)">
            <option [ngValue]="null" disabled>Choisir une édition…</option>
            @for (s of sessions(); track s.id) {
              <option [ngValue]="s.id">{{ s.name || s.code }}</option>
            }
          </select>
        </label>
        <label class="pod__field">
          <span>Pack du catalogue *</span>
          <select class="pod__input" name="catalogPack" [disabled]="!!offer" [ngModel]="catalogPackId()" (ngModelChange)="onPackChange($event)">
            <option [ngValue]="null" disabled>Choisir un pack actif…</option>
            @for (c of catalogPacks(); track c.id) {
              <option [ngValue]="c.id">{{ c.code }} · {{ c.name }}</option>
            }
          </select>
        </label>
        <label class="pod__field">
          <span>Prix du pack (FCFA) *</span>
          <input class="pod__input" name="price" type="number" min="1" step="1" [ngModel]="packPrice" (ngModelChange)="onPriceChange($event)" />
        </label>
        <label class="pod__field">
          <span>Mise par jour (FCFA)</span>
          <input class="pod__input" name="stake" type="number" min="100" step="100" [(ngModel)]="stake" />
          @if (preview()?.proposedDailyStake; as proposed) {
            <span class="pod__muted">Proposée : {{ proposed | number: '1.0-0' }} F</span>
          }
        </label>
        <label class="pod__field">
          <span>Adhésion à partir du</span>
          <input class="pod__input" name="start" type="date" [(ngModel)]="startDate" />
        </label>
        <label class="pod__field">
          <span>Adhésion jusqu'au</span>
          <input class="pod__input" name="end" type="date" [(ngModel)]="endDate" />
        </label>
        <label class="pod__field">
          <span>Quota d'inscrits</span>
          <input class="pod__input" name="quota" type="number" min="1" step="1" placeholder="Illimité" [(ngModel)]="quota" />
        </label>
        <fieldset class="pod__field">
          <legend>Agences</legend>
          <label class="pod__check">
            <input type="checkbox" name="allAgencies" [(ngModel)]="allAgencies" /> Toutes les agences
          </label>
          @if (!allAgencies) {
            @for (a of agencies(); track a.id) {
              <label class="pod__check">
                <input type="checkbox" [checked]="agencyIds.has(a.id)" (change)="toggleAgency(a.id)" /> {{ a.name || a.code }}
              </label>
            }
          }
        </fieldset>
      </div>

      @if (preview(); as p) {
        <table class="pod__table" aria-label="Composition du pack">
          <thead>
            <tr><th>Poste</th><th>Article par défaut</th><th>Quantité</th><th>Prix tontine</th><th>Montant</th></tr>
          </thead>
          <tbody>
            @for (line of p.lines; track $index) {
              <tr>
                <td>{{ line.slotLabel || line.articleName }}</td>
                <td>
                  {{ line.articleName }}
                  @for (v of line.variants ?? []; track v.articleName) {
                    <div class="pod__muted" [class.pod__warn]="!v.samePrice">
                      ou {{ v.articleName }}
                      @if (!v.samePrice) {
                        · {{ v.unitPrice | number: '1.0-0' }} F : prix différent, enregistrement impossible
                      }
                    </div>
                  }
                </td>
                <td>{{ line.quantity }}</td>
                <td>{{ line.unitPrice | number: '1.0-0' }} F</td>
                <td>{{ line.lineAmount | number: '1.0-0' }} F</td>
              </tr>
            }
          </tbody>
        </table>
        <p class="pod__muted">Valeur au détail : {{ p.retailValue | number: '1.0-0' }} F (version {{ p.versionNumber }})</p>
      }

      @if (error()) {
        <p class="pod__error" role="alert">{{ error() }}</p>
      }

      <footer class="pod__foot">
        <button type="button" class="pod__btn" (click)="cancel()">Annuler</button>
        <button type="button" class="pod__btn pod__btn--primary" [disabled]="saving()" (click)="submit()" data-testid="e2e-pack-offer-submit">
          {{ saving() ? 'Enregistrement…' : 'Enregistrer le brouillon' }}
        </button>
      </footer>
    </div>
  `,
  styles: [
    `
      :host { display: block; }
      .pod {
        width: min(720px, calc(100vw - 32px)); max-height: calc(100vh - 48px); overflow-y: auto; box-sizing: border-box;
        padding: 20px 24px; display: flex; flex-direction: column; gap: 12px; color: var(--ely-text);
        background: var(--ely-surface-card); border: 1px solid var(--ely-border); border-radius: var(--ely-radius-lg);
        box-shadow: var(--ely-shadow-md); font-family: var(--ely-font-sans);
      }
      .pod__title { margin: 0; font-size: 17px; font-weight: 700; }
      .pod__muted { margin: 0; font-size: 12px; font-weight: 500; color: var(--ely-text-muted); }
      .pod__grid { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 12px; }
      .pod__field { display: flex; flex-direction: column; gap: 4px; margin: 0; padding: 0; border: 0; font-size: 12px; font-weight: 600; color: var(--ely-text-muted); }
      .pod__check { display: flex; gap: 6px; align-items: center; color: var(--ely-text); font-weight: 500; }
      .pod__input {
        width: 100%; box-sizing: border-box; padding: 8px 10px; font: inherit; font-size: 13px; color: var(--ely-text);
        background: var(--ely-surface-card); border: 1px solid var(--ely-border-strong); border-radius: var(--ely-radius-sm);
      }
      .pod__table { width: 100%; border-collapse: collapse; font-size: 13px; }
      .pod__table th, .pod__table td { padding: 6px 8px; text-align: left; border-bottom: 1px solid var(--ely-border); }
      .pod__warn { color: var(--ely-status-late); }
      .pod__foot { display: flex; justify-content: flex-end; gap: 8px; }
      .pod__btn {
        padding: 8px 14px; border-radius: var(--ely-radius-sm); border: 1px solid var(--ely-border-strong);
        background: var(--ely-surface-card); color: var(--ely-text); font: inherit; font-size: 13px; font-weight: 600; cursor: pointer;
      }
      .pod__btn:disabled { opacity: 0.5; cursor: not-allowed; }
      .pod__btn--primary { background: var(--ely-color-primary); border-color: var(--ely-color-primary); color: var(--ely-color-on-primary); }
      .pod__error {
        margin: 0; padding: 10px 12px; font-size: 13px; border-radius: var(--ely-radius-sm);
        background: var(--ely-status-late-bg); color: var(--ely-status-late); border: 1px solid var(--ely-status-late);
      }
      @media (max-width: 640px) { .pod__grid { grid-template-columns: 1fr; } }
    `,
  ],
})
export class TontinePackOfferDialogComponent implements OnInit {
  private readonly dialogRef = inject<DialogRef<TontinePackView | undefined>>(DialogRef);
  private readonly packService = inject(TontinePackV2Service);
  private readonly catalogService = inject(CatalogPackService);
  private readonly sessionService = inject(TontineSessionService);
  private readonly gestionService = inject(GestionService);
  private readonly destroyRef = inject(DestroyRef);
  readonly offer = inject<TontinePackView | null>(DIALOG_DATA, { optional: true }) ?? null;

  private readonly preview$ = new Subject<void>();

  readonly sessions = signal<TontineSession[]>([]);
  readonly catalogPacks = signal<CatalogPackView[]>([]);
  readonly agencies = signal<Array<{ id: number; name?: string; code?: string }>>([]);
  readonly sessionId = signal<number | null>(this.offer?.tontineSessionId ?? null);
  readonly catalogPackId = signal<number | null>(this.offer?.catalogPackId ?? null);
  readonly preview = signal<TontineOfferPreview | null>(null);
  readonly saving = signal(false);
  readonly error = signal<string | null>(null);

  packPrice: number | null = this.offer?.packPrice ?? null;
  stake: number | null = this.offer?.associatedDailyStake ?? null;
  quota: number | null = this.offer?.quota ?? null;
  startDate = this.offer?.enrollmentStartDate ?? '';
  endDate = this.offer?.enrollmentEndDate ?? '';
  allAgencies = this.offer?.scopeAllAgencies ?? true;
  readonly agencyIds = new Set<number>(this.offer?.agencyIds ?? []);
  /** La mise suit la proposition tant qu'elle n'a pas été saisie à la main. */
  private proposedApplied: number | null = null;

  ngOnInit(): void {
    this.sessionService.getAllSessions().pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: (res) => {
        const open = (res.data ?? []).filter((s) => s.status === TontineSessionStatus.ACTIVE);
        this.sessions.set(open);
        if (!this.sessionId() && open.length) this.sessionId.set(open[0].id);
      },
      error: () => this.error.set('Impossible de charger les éditions de tontine.'),
    });
    this.catalogService.list('ACTIVE', null, 0, 200).pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: (page) => this.catalogPacks.set((page?.content ?? []).filter((c) => c.usages.includes('TONTINE'))),
      error: () => this.error.set('Impossible de charger le catalogue des packs.'),
    });
    this.gestionService.getAllAgencies().pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: (list) => this.agencies.set(list ?? []),
      error: () => this.error.set('Impossible de charger les agences.'),
    });
    this.preview$
      .pipe(
        debounceTime(300),
        switchMap(() => {
          const id = this.catalogPackId();
          if (!id) return of(null);
          return this.packService.previewOffer(id, this.packPrice).pipe(
            catchError((err) => {
              this.error.set(err?.error?.message || 'Impossible de lire ce pack.');
              return of(null);
            }),
          );
        }),
        takeUntilDestroyed(this.destroyRef),
      )
      .subscribe((preview) => this.applyPreview(preview));
    if (this.catalogPackId()) this.preview$.next();
  }

  onPackChange(id: number): void {
    this.catalogPackId.set(id);
    this.error.set(null);
    this.preview$.next();
  }

  onPriceChange(price: number | null): void {
    this.packPrice = price;
    this.preview$.next();
  }

  applyPreview(preview: TontineOfferPreview | null): void {
    this.preview.set(preview);
    const proposed = preview?.proposedDailyStake ?? null;
    if (proposed && (this.stake == null || this.stake === this.proposedApplied)) {
      this.stake = proposed;
      this.proposedApplied = proposed;
    }
  }

  toggleAgency(id: number): void {
    if (!this.agencyIds.delete(id)) this.agencyIds.add(id);
  }

  cancel(): void {
    this.dialogRef.close(undefined);
  }

  submit(): void {
    this.error.set(null);
    const sessionId = this.sessionId();
    const catalogPackId = this.catalogPackId();
    if (!sessionId || !catalogPackId || !this.packPrice || this.packPrice <= 0) {
      this.error.set("Choisissez l'édition et le pack, puis saisissez un prix strictement positif.");
      return;
    }
    if (!this.allAgencies && this.agencyIds.size === 0) {
      this.error.set('Cochez au moins une agence, ou « Toutes les agences ».');
      return;
    }
    const request: SaveTontineOfferRequest = {
      tontineSessionId: sessionId,
      catalogPackId,
      packPrice: Number(this.packPrice),
      associatedDailyStake: this.stake ? Number(this.stake) : null,
      scopeAllAgencies: this.allAgencies,
      agencyIds: this.allAgencies ? [] : [...this.agencyIds],
      quota: this.quota ? Number(this.quota) : null,
      enrollmentStartDate: this.startDate || null,
      enrollmentEndDate: this.endDate || null,
    };
    this.saving.set(true);
    const call = this.offer
      ? this.packService.updateOffer(this.offer.id, request)
      : this.packService.createOffer(request);
    call.subscribe({
      next: (saved) => {
        this.saving.set(false);
        this.dialogRef.close(saved);
      },
      error: (err) => {
        this.saving.set(false);
        this.error.set(err?.error?.message || "Impossible d'enregistrer l'offre.");
      },
    });
  }
}
