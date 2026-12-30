import { ChangeDetectionStrategy, Component, OnInit, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { HttpClient, HttpParams } from '@angular/common/http';
import {
  ElyEmptyStateComponent,
  ElyKpiCardComponent,
  ElyPageHeaderComponent,
  ElyPaginatorComponent,
  ElyPillComponent,
} from '@shared/ui';
import { environment } from '@env/environment';
import { TONTINE_PAGE_STYLES } from '../../tontine-page.styles';
import { apiMessage, fcfa } from '../../tontine-v2.service';

interface BoardSummary {
  year: number;
  sessionStatus: string;
  totals?: { members?: number; membersDelivered?: number };
  stages?: { stage: string; count: number }[];
}

interface BoardMember {
  memberId: number;
  clientName: string;
  commercial: string;
  stage: string;
  amount: number;
  plannedDeliveryDate: string | null;
  packName?: string | null;
}

@Component({
  selector: 'app-tontine-delivery-board',
  standalone: true,
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [FormsModule, ElyPageHeaderComponent, ElyKpiCardComponent, ElyEmptyStateComponent, ElyPaginatorComponent, ElyPillComponent],
  template: `
    <div class="tontine-page">
      <ely-page-header
        surtitle="Commandes & remises"
        title="Pilotage des livraisons"
        subtitle="Étape de chaque membre après la clôture : commande, demande de sortie, marchandise chez le commercial, remise."
        icon="dashboard"
      />
      <div class="tontine-kpis">
        <ely-kpi-card label="Membres" [value]="String(summary()?.totals?.members ?? 0)" />
        <ely-kpi-card label="Remis" [value]="String(summary()?.totals?.membersDelivered ?? 0)" />
        <ely-kpi-card label="Restant" [value]="String((summary()?.totals?.members ?? 0) - (summary()?.totals?.membersDelivered ?? 0))" />
      </div>
      <section class="tontine-card">
        <div class="tontine-toolbar">
          <label>Année <input type="number" [(ngModel)]="year" (change)="load()" /></label>
          <label>Commercial <input [(ngModel)]="commercial" (change)="load()" /></label>
          <label>Étape
            <select [(ngModel)]="stage" (change)="load()">
              <option value="REMAINING">Restant</option>
              <option value="ALL">Tous</option>
              <option value="NO_ORDER">Sans commande</option>
              <option value="ORDERED">Commandé</option>
              <option value="REQUESTED">Demandé</option>
              <option value="WITH_COMMERCIAL">Chez le commercial</option>
              <option value="DELIVERED">Remis</option>
            </select>
          </label>
        </div>
        @if (loading()) {
          <ely-empty-state title="Chargement du pilotage" [loading]="true" icon="hourglass_empty" />
        } @else if (error()) {
          <ely-empty-state title="Pilotage indisponible" [subtitle]="error()!" icon="error" />
        } @else if (members().length === 0) {
          <ely-empty-state title="Aucun membre" subtitle="Aucun membre ne correspond à ce filtre." icon="inbox" />
        } @else {
          <table class="tontine-table">
            <thead>
              <tr><th>Membre</th><th>Commercial</th><th>Étape</th><th>Montant</th><th>Prévue le</th></tr>
            </thead>
            <tbody>
              @for (m of members(); track m.memberId) {
                <tr>
                  <td>{{ m.clientName }} @if (m.packName) { <div class="tontine-muted">Pack : {{ m.packName }}</div> }</td>
                  <td class="tontine-mono">{{ m.commercial || '—' }}</td>
                  <td><ely-pill>{{ m.stage }}</ely-pill></td>
                  <td class="tontine-num">{{ money(m.amount) }}</td>
                  <td class="tontine-mono">{{ m.plannedDeliveryDate || '—' }}</td>
                </tr>
              }
            </tbody>
          </table>
          <ely-paginator
            [pageIndex]="page()"
            [pageSize]="20"
            [totalElements]="total()"
            [totalPages]="pages()"
            (pageChange)="onPage($event.page)"
          />
        }
      </section>
    </div>
  `,
  styles: [TONTINE_PAGE_STYLES],
})
export class TontineDeliveryBoardComponent implements OnInit {
  private readonly http = inject(HttpClient);
  readonly loading = signal(true);
  readonly error = signal<string | null>(null);
  readonly summary = signal<BoardSummary | null>(null);
  readonly members = signal<BoardMember[]>([]);
  readonly page = signal(0);
  readonly total = signal(0);
  readonly pages = signal(0);
  year = new Date().getFullYear();
  commercial = '';
  stage = 'REMAINING';

  ngOnInit(): void {
    this.load();
  }

  readonly String = String;

  onPage(page: number): void {
    this.page.set(page);
    this.loadMembers();
  }

  load(): void {
    this.page.set(0);
    this.loading.set(true);
    this.error.set(null);
    let params = new HttpParams().set('year', String(this.year));
    if (this.commercial.trim()) {
      params = params.set('commercial', this.commercial.trim());
    }
    this.http.get<{ data: BoardSummary }>(`${environment.apiUrl}/api/v1/tontines/delivery-board/summary`, { params }).subscribe({
      next: (res) => {
        this.summary.set(res.data);
        this.loadMembers();
      },
      error: (err) => {
        this.loading.set(false);
        this.error.set(apiMessage(err, 'Le pilotage des livraisons n’a pas pu être chargé.'));
      },
    });
  }

  money(value: number): string {
    return fcfa(value);
  }

  private loadMembers(): void {
    let params = new HttpParams()
      .set('year', String(this.year))
      .set('stage', this.stage)
      .set('page', String(this.page()))
      .set('size', '20');
    if (this.commercial.trim()) {
      params = params.set('commercial', this.commercial.trim());
    }
    this.http.get<{ data: { content: BoardMember[]; totalElements: number; totalPages: number } }>(
      `${environment.apiUrl}/api/v1/tontines/delivery-board/members`,
      { params },
    ).subscribe({
      next: (res) => {
        this.members.set(res.data?.content ?? []);
        this.total.set(res.data?.totalElements ?? 0);
        this.pages.set(res.data?.totalPages ?? 0);
        this.loading.set(false);
      },
      error: (err) => {
        this.loading.set(false);
        this.error.set(apiMessage(err, 'La liste du pilotage n’a pas pu être chargée.'));
      },
    });
  }
}
