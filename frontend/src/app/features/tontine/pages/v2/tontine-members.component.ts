import { ChangeDetectionStrategy, Component, OnInit, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { ActivatedRoute, RouterLink } from '@angular/router';
import {
  ElyEmptyStateComponent,
  ElyKpiCardComponent,
  ElyPageChangeEvent,
  ElyPageHeaderComponent,
  ElyPaginatorComponent,
  ElyPillComponent,
} from '@shared/ui';
import { ElyPage, emptyElyPage } from '@shared/models/ely-page.model';
import { AlertService } from '@shared/service/alert.service';
import { TONTINE_PAGE_STYLES } from '../../tontine-page.styles';
import {
  TontineMemberRow,
  TontineMembersSummary,
  TontineSessionRow,
  TontineV2Service,
  apiMessage,
  fcfa,
} from '../../tontine-v2.service';

@Component({
  selector: 'app-tontine-members',
  standalone: true,
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [
    FormsModule,
    RouterLink,
    ElyPageHeaderComponent,
    ElyKpiCardComponent,
    ElyEmptyStateComponent,
    ElyPaginatorComponent,
    ElyPillComponent,
  ],
  template: `
    <div class="tontine-page">
      <ely-page-header
        surtitle="Sessions & membres"
        title="Membres de la tontine"
        subtitle="Un membre est un client inscrit dans une session avec sa mise et son commercial. Le solde se recalcule à partir des collectes."
        icon="groups"
      >
        <div header-actions class="tontine-actions">
          <a class="tontine-btn tontine-btn--primary" routerLink="/tontine/enroll">Nouvelle adhésion</a>
        </div>
      </ely-page-header>

      @if (summary(); as sum) {
        <section class="tontine-kpis" aria-label="Synthèse membres">
          <ely-kpi-card label="Membres" [value]="String(sum.totalMembers)" [subtext]="sum.carnetVerifiedCount + ' carnets vérifiés'" tone="primary" />
          <ely-kpi-card label="Total cotisé" [value]="money(sum.totalGrossContribution)" tone="accent" />
          <ely-kpi-card label="Épargne détenue" [value]="money(sum.totalAvailableContribution)" [subtext]="'Part société : ' + money(sum.totalSocietyShare)" tone="ok" />
          <ely-kpi-card label="Dormants" [value]="String(sum.dormantMembersCount)" subtext="Sans cotisation récente" [tone]="sum.dormantMembersCount > 0 ? 'warn' : 'ok'" />
        </section>
      }

      <section class="tontine-card">
        <div class="tontine-toolbar">
          <input
            class="tontine-input"
            type="search"
            [(ngModel)]="search"
            (keyup.enter)="applyFilters()"
            placeholder="Nom, téléphone, commercial…"
            aria-label="Rechercher un membre"
          />
          <select class="tontine-input" [(ngModel)]="sessionId" (ngModelChange)="applyFilters()" aria-label="Session">
            <option [ngValue]="null">Toutes les sessions</option>
            @for (s of sessions(); track s.id) {
              <option [ngValue]="s.id">{{ s.name }}</option>
            }
          </select>
          <input
            class="tontine-input"
            [(ngModel)]="commercial"
            (keyup.enter)="applyFilters()"
            placeholder="Commercial (ex. COM003)"
            aria-label="Commercial"
          />
          <select class="tontine-input" [(ngModel)]="status" (ngModelChange)="applyFilters()" aria-label="État">
            <option value="">Tous les états</option>
            <option value="SESSION_INPROGRESS">En cotisation</option>
            <option value="PENDING">À commander</option>
            <option value="ORDER_AWAITING">Commande en attente</option>
            <option value="VALIDATED">Commande validée</option>
            <option value="READY">Prête à remettre</option>
            <option value="DELIVERED">Livrée</option>
            <option value="SETTLED_NO_DELIVERY">Soldé sans livraison</option>
          </select>
          <label class="tontine-actions">
            <input type="checkbox" [(ngModel)]="dormantOnly" (ngModelChange)="applyFilters()" />
            <span class="tontine-muted">Dormants uniquement</span>
          </label>
          <button type="button" class="tontine-btn" (click)="applyFilters()">Filtrer</button>
        </div>

        @if (loading()) {
          <ely-empty-state title="Chargement des membres" [loading]="true" icon="hourglass_empty" />
        } @else if (pageData().content.length === 0) {
          <ely-empty-state title="Aucun membre trouvé" description="Ajustez les filtres ou inscrivez un nouveau membre." icon="groups" />
        } @else {
          <div class="tontine-table-wrap">
            <table class="tontine-table">
              <thead>
                <tr>
                  <th>Membre</th>
                  <th>Session</th>
                  <th>Commercial</th>
                  <th class="tontine-num">Mise</th>
                  <th class="tontine-num">Cotisé</th>
                  <th class="tontine-num">Part société</th>
                  <th class="tontine-num">Disponible</th>
                  <th>État</th>
                  <th></th>
                </tr>
              </thead>
              <tbody>
                @for (m of pageData().content; track m.id) {
                  <tr>
                    <td>
                      <a class="tontine-link" [routerLink]="['/tontine/members', m.id]">{{ m.clientName }}</a>
                      <div class="tontine-muted">{{ m.clientPhone || '—' }}</div>
                      @if (m.packName) { <div class="tontine-muted">Pack : {{ m.packName }}</div> }
                    </td>
                    <td>{{ m.sessionName || '—' }}</td>
                    <td class="tontine-mono">{{ m.commercialUsername || '—' }}</td>
                    <td class="tontine-num">{{ money(m.dailyStake) }}</td>
                    <td class="tontine-num">{{ money(m.totalContribution) }}</td>
                    <td class="tontine-num">{{ money(m.societyShare) }}</td>
                    <td class="tontine-num">{{ money(m.availableContribution) }}</td>
                    <td>
                      <ely-pill [tone]="pillTone(m)">{{ labelStatus(m) }}</ely-pill>
                    </td>
                    <td><a class="tontine-link" [routerLink]="['/tontine/members', m.id]">Fiche</a></td>
                  </tr>
                }
              </tbody>
            </table>
          </div>
          <ely-paginator
            [pageIndex]="pageData().page.number"
            [pageSize]="pageData().page.size"
            [totalElements]="pageData().page.totalElements"
            [totalPages]="pageData().page.totalPages"
            (pageChange)="onPageChange($event)"
          />
        }
      </section>
    </div>
  `,
  styles: [TONTINE_PAGE_STYLES],
})
export class TontineMembersComponent implements OnInit {
  private readonly api = inject(TontineV2Service);
  private readonly route = inject(ActivatedRoute);
  private readonly alerts = inject(AlertService);

  readonly String = String;
  readonly loading = signal(true);
  readonly sessions = signal<TontineSessionRow[]>([]);
  readonly summary = signal<TontineMembersSummary | null>(null);
  readonly page = signal(0);
  readonly size = signal(20);
  readonly pageData = signal<ElyPage<TontineMemberRow>>(emptyElyPage());

  sessionId: number | null = null;
  commercial = '';
  status = '';
  search = '';
  dormantOnly = false;

  ngOnInit(): void {
    const qp = this.route.snapshot.queryParamMap;
    const sid = qp.get('sessionId');
    if (sid) this.sessionId = Number(sid);
    if (qp.get('dormant') === 'true') this.dormantOnly = true;
    this.api.sessions({ page: 0, size: 50 }).subscribe({
      next: (p) => this.sessions.set(p.content),
    });
    this.load();
  }

  applyFilters(): void {
    this.page.set(0);
    this.load();
  }

  onPageChange(ev: ElyPageChangeEvent): void {
    this.page.set(ev.page);
    this.size.set(ev.size);
    this.load();
  }

  load(): void {
    this.loading.set(true);
    const params = {
      sessionId: this.sessionId,
      commercial: this.commercial.trim() || undefined,
      status: this.status || undefined,
      dormant: this.dormantOnly,
      search: this.search.trim() || undefined,
    };
    this.api.members({ ...params, page: this.page(), size: this.size() }).subscribe({
      next: (data) => {
        this.pageData.set(data);
        this.loading.set(false);
      },
      error: (err) => {
        this.loading.set(false);
        this.alerts.showError(apiMessage(err, 'Impossible de charger les membres.'));
      },
    });
    this.api.membersSummary(params).subscribe({
      next: (s) => this.summary.set(s),
    });
  }

  money(v: number): string {
    return fcfa(v);
  }

  labelStatus(m: TontineMemberRow): string {
    if (m.dormant) return 'Dormant';
    switch (m.deliveryStatus) {
      case 'SESSION_INPROGRESS':
        return 'En cotisation';
      case 'PENDING':
        return 'À commander';
      case 'ORDER_AWAITING':
        return 'Commande en attente';
      case 'VALIDATED':
        return 'Commande validée';
      case 'READY':
        return 'Prête';
      case 'DELIVERED':
        return 'Livrée';
      case 'SETTLED_NO_DELIVERY':
        return 'Soldé sans livraison';
      default:
        return m.deliveryStatus || '—';
    }
  }

  pillTone(m: TontineMemberRow): 'ok' | 'warn' | 'late' | 'info' | 'primary' | 'neutral' {
    if (m.dormant) return 'late';
    if (m.deliveryStatus === 'DELIVERED' || m.deliveryStatus === 'SESSION_INPROGRESS') return 'ok';
    if (m.deliveryStatus === 'ORDER_AWAITING' || m.deliveryStatus === 'PENDING') return 'warn';
    if (m.deliveryStatus === 'VALIDATED' || m.deliveryStatus === 'READY') return 'primary';
    return 'neutral';
  }
}
