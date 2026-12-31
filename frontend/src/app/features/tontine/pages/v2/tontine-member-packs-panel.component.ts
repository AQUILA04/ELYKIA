import { CommonModule } from '@angular/common';
import { ChangeDetectionStrategy, Component, OnInit, inject, input, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { Article, ItemService } from '@features/article/service/item.service';
import { AlertService } from '@shared/service/alert.service';
import { TONTINE_PAGE_STYLES } from '../../tontine-page.styles';
import {
  TontineHandoverPreview,
  TontineMemberPackView,
  TontinePackChange,
  TontinePackV2Service,
  TontinePackView,
} from '../../services/tontine-pack-v2.service';
import { TontineV2Service } from '../../tontine-v2.service';
import { TontineChoice, TontinePackChoicesComponent } from './tontine-pack-choices.component';

const CHANGE_LABELS: Record<TontinePackChange['status'], string> = {
  APPLIED: 'Appliqué',
  PENDING_APPROVAL: 'En attente de validation',
  PENDING_REGULARIZATION: 'En attente du versement',
  REJECTED: 'Refusé',
};

/** Packs d'un membre : suivi, changement, versement de montée, aperçu de remise et substitution (E06). */
@Component({
  selector: 'app-tontine-member-packs-panel',
  standalone: true,
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [CommonModule, FormsModule, TontinePackChoicesComponent],
  template: `
    <div data-testid="e2e-member-packs">
      @for (p of current(); track p.packId) {
        <p><strong>{{ p.packName }}</strong> · {{ p.dailyStake | number:'1.0-0' }} F par jour · depuis le {{ p.startDate | date:'dd/MM/yyyy' }}</p>
        <app-tontine-pack-choices [packName]="p.packName" [slots]="p.slots ?? []" [editable]="!!p.editable"
          (chosen)="saveChoices(p.packId, $event)" />
      } @empty {
        <p>Formule libre : aucun pack suivi.</p>
      }

      @if (preview(); as h) {
        <p data-testid="e2e-member-packs-preview">
          Remise : disponible {{ h.availableContribution | number:'1.0-0' }} F ·
          @if (h.topupRequired > 0) { <strong>manque {{ h.topupRequired | number:'1.0-0' }} F</strong> }
          @else { surplus {{ h.surplusAmount | number:'1.0-0' }} F }
        </p>
        @for (line of h.packs ?? []; track line.packId) {
          <p>{{ line.packName }} : propre {{ line.ownBalance | number:'1.0-0' }} F, reçu des autres
            {{ line.receivedFromOthers | number:'1.0-0' }} F, manque {{ line.missing | number:'1.0-0' }} F</p>
        }
      }

      <div class="tontine-toolbar">
        <select class="tontine-input" [(ngModel)]="targetPackId" aria-label="Nouveau pack">
          <option [ngValue]="null">Formule libre</option>
          @for (p of offers(); track p.id) { <option [ngValue]="p.id">{{ p.name }} · {{ p.associatedDailyStake }} F</option> }
        </select>
        <input class="tontine-input" [(ngModel)]="reason" placeholder="Motif du changement" />
        <button type="button" class="tontine-btn" [disabled]="busy() || !reason.trim()" (click)="change()">Changer de pack</button>
      </div>

      @for (c of history(); track c.id) {
        <p>
          {{ c.occurredAt | date:'dd/MM/yyyy' }} · {{ packName(c.oldPackId) }} → {{ packName(c.newPackId) }} · {{ statusLabel(c) }}
          @if (c.status === 'PENDING_REGULARIZATION') {
            <button type="button" class="tontine-btn tontine-btn--primary" [disabled]="busy()" (click)="regularize(c)">
              Encaisser {{ c.regularizationAmount | number:'1.0-0' }} F
            </button>
          }
        </p>
      }

      @if (deliveryId(); as delivery) {
        <h4>Substitution d'article</h4>
        <div class="tontine-toolbar">
          <select class="tontine-input" [(ngModel)]="originalArticleId" aria-label="Article remplacé">
            <option [ngValue]="null">Article à remplacer</option>
            @for (i of packItems(); track i.articleId) { <option [ngValue]="i.articleId">{{ i.articleName }}</option> }
          </select>
          <input class="tontine-input" placeholder="Chercher le remplaçant" (input)="search($any($event.target).value)" />
          <select class="tontine-input" [(ngModel)]="replacementArticleId" aria-label="Article de remplacement">
            <option [ngValue]="null">Remplaçant</option>
            @for (a of results(); track a.id) { <option [ngValue]="a.id">{{ a.commercialName || a.name }}</option> }
          </select>
          <input class="tontine-input" type="number" min="1" [(ngModel)]="quantity" aria-label="Quantité" />
          <input class="tontine-input" [(ngModel)]="substitutionReason" placeholder="Motif" />
          <button type="button" class="tontine-btn"
            [disabled]="busy() || !originalArticleId || !replacementArticleId || !substitutionReason.trim()"
            (click)="substitute(delivery)">Demander la substitution</button>
        </div>
      }
    </div>
  `,
  styles: [TONTINE_PAGE_STYLES],
})
export class TontineMemberPacksPanelComponent implements OnInit {
  private readonly packs = inject(TontinePackV2Service);
  private readonly tontine = inject(TontineV2Service);
  private readonly items = inject(ItemService);
  private readonly alerts = inject(AlertService);

  readonly memberId = input.required<number>();
  readonly sessionId = input<number | null>(null);

  readonly current = signal<TontineMemberPackView[]>([]);
  readonly offers = signal<TontinePackView[]>([]);
  readonly history = signal<TontinePackChange[]>([]);
  readonly preview = signal<TontineHandoverPreview | null>(null);
  readonly deliveryId = signal<number | null>(null);
  readonly results = signal<Article[]>([]);
  readonly busy = signal(false);

  targetPackId: number | null = null;
  reason = '';
  originalArticleId: number | null = null;
  replacementArticleId: number | null = null;
  quantity = 1;
  substitutionReason = '';

  ngOnInit(): void {
    this.packs.listPublished(this.sessionId()).subscribe({
      next: (list) => this.offers.set(list),
      error: () => this.fail('Impossible de charger les offres.'),
    });
    this.reload();
    this.tontine.orders({ sessionId: this.sessionId(), size: 500 }).subscribe({
      next: (page) => this.deliveryId.set(
        page.content.find((o) => o.memberId === this.memberId() && o.status !== 'DELIVERED')?.deliveryId ?? null),
      error: () => this.deliveryId.set(null),
    });
  }

  reload(): void {
    const id = this.memberId();
    this.packs.memberPackList(id).subscribe({
      next: (list) => {
        this.current.set(list);
        if (!list.length) {
          this.preview.set(null);
          return;
        }
        this.packs.handoverPreview(id).subscribe({
          next: (p) => this.preview.set(p),
          error: () => this.preview.set(null),
        });
      },
      error: () => this.fail('Impossible de charger les packs du membre.'),
    });
    this.packs.memberHistory(id).subscribe({
      next: (h) => this.history.set(h),
      error: () => this.fail("Impossible de charger l'historique des packs."),
    });
  }

  /** Articles retenus par le membre ; à défaut ceux de l'offre. */
  packItems(): Array<{ articleId: number; articleName: string }> {
    const ids = new Set(this.current().map((p) => p.packId));
    const chosen = this.current().flatMap((p) => p.slots ?? []);
    return chosen.length
      ? chosen
      : this.offers().filter((o) => ids.has(o.id)).flatMap((o) => o.items);
  }

  packName(packId: number | null): string {
    if (packId == null) return 'Libre';
    return this.offers().find((o) => o.id === packId)?.name ?? `Pack #${packId}`;
  }

  statusLabel(change: TontinePackChange): string {
    return CHANGE_LABELS[change.status];
  }

  saveChoices(packId: number, choices: TontineChoice[]): void {
    this.run(this.packs.updateChoices(this.memberId(), packId, choices), 'Choix enregistrés.');
  }

  change(): void {
    this.run(this.packs.changePack(this.memberId(), this.targetPackId, this.reason.trim()), 'Changement enregistré.');
  }

  regularize(change: TontinePackChange): void {
    if (change.regularizationAmount == null) return;
    this.run(
      this.packs.regularizeChange(change.id, change.regularizationAmount, `REG-${change.id}-${Date.now()}`),
      'Versement encaissé, nouveau pack appliqué.',
    );
  }

  substitute(deliveryId: number): void {
    this.run(
      this.packs.requestSubstitution(deliveryId, {
        originalArticleId: this.originalArticleId!,
        replacementArticleId: this.replacementArticleId!,
        quantity: this.quantity,
        reason: this.substitutionReason.trim(),
      }),
      'Substitution demandée.',
    );
  }

  search(query: string): void {
    if (query.trim().length < 2) {
      this.results.set([]);
      return;
    }
    this.items.getEnabledArticlesPage(0, 10, 'name,asc', query.trim()).subscribe({
      next: (r) => this.results.set(r?.data?.content ?? []),
      error: () => this.results.set([]),
    });
  }

  private run(action: import('rxjs').Observable<unknown>, success: string): void {
    this.busy.set(true);
    action.subscribe({
      next: () => {
        this.busy.set(false);
        this.reason = '';
        this.substitutionReason = '';
        this.alerts.showSuccess(success);
        this.reload();
      },
      error: (err) => {
        this.busy.set(false);
        this.fail(err?.error?.message || "L'opération a échoué.");
      },
    });
  }

  private fail(message: string): void {
    this.alerts.showError(message);
  }
}
