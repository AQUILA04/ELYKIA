import { ChangeDetectionStrategy, Component, OnInit, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { HttpClient, HttpParams } from '@angular/common/http';
import { ElyEmptyStateComponent, ElyPageHeaderComponent } from '@shared/ui';
import { environment } from '@env/environment';
import { TONTINE_PAGE_STYLES } from '../../tontine-page.styles';
import { apiMessage } from '../../tontine-v2.service';
import { StatusFrPipe } from '@shared/pipes/status-fr.pipe';

interface GapLine {
  articleId: number;
  articleName: string;
  quantity: number;
  warehouseAvailable: number;
  shortage: number;
}

interface GapMember {
  deliveryId: number;
  reference: string;
  memberName: string;
  commercial: string;
  plannedDate: string | null;
  missingArticleCount: number;
}

interface OpenRequest {
  id: number;
  reference: string;
  status: string;
  requestDate: string | null;
  ageDays: number;
  stale: boolean;
}

@Component({
  selector: 'app-tontine-warehouse-gap',
  standalone: true,
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [StatusFrPipe, FormsModule, ElyPageHeaderComponent, ElyEmptyStateComponent],
  template: `
    <div class="tontine-page">
      <ely-page-header
        surtitle="Stock magasin"
        title="Manques magasin"
        subtitle="Articles à sortir pour les livraisons prévues, comparés au stock magasin disponible."
        icon="inventory_2"
      />
      <section class="tontine-card">
        <div class="tontine-toolbar">
          <label>Date prévue <input type="date" [(ngModel)]="date" (change)="load()" /></label>
          <label><input type="checkbox" [(ngModel)]="unplanned" (change)="load()" /> Non planifié</label>
        </div>
        @if (loading()) {
          <ely-empty-state title="Chargement des manques" [loading]="true" icon="hourglass_empty" />
        } @else if (error()) {
          <ely-empty-state title="Manques indisponibles" [subtitle]="error()!" icon="error" />
        } @else {
          <p class="tontine-muted">
            À sortir : {{ requestedQuantity() }} · Manque à sortir : {{ requestedShortage() }} ·
            Manque d'alerte : {{ preventiveShortage() }}
          </p>
          @if (requested().length === 0 && alert().length === 0 && members().length === 0) {
            <ely-empty-state title="Aucun manque" subtitle="Le magasin couvre les livraisons de ce jour." icon="check_circle" />
          } @else {
            <h2>À sortir</h2>
            <table class="tontine-table">
              <thead><tr><th>Article</th><th>Demandé</th><th>Magasin</th><th>Manque</th></tr></thead>
              <tbody>
                @for (line of requested(); track line.articleId) {
                  <tr>
                    <td>{{ line.articleName }}</td>
                    <td class="tontine-num">{{ line.quantity }}</td>
                    <td class="tontine-num">{{ line.warehouseAvailable }}</td>
                    <td class="tontine-num">{{ line.shortage }}</td>
                  </tr>
                }
              </tbody>
            </table>
            <h2>Alerte</h2>
            <table class="tontine-table">
              <thead><tr><th>Article</th><th>Besoin</th><th>Magasin</th><th>Manque</th></tr></thead>
              <tbody>
                @for (line of alert(); track line.articleId) {
                  <tr>
                    <td>{{ line.articleName }}</td>
                    <td class="tontine-num">{{ line.quantity }}</td>
                    <td class="tontine-num">{{ line.warehouseAvailable }}</td>
                    <td class="tontine-num">{{ line.shortage }}</td>
                  </tr>
                }
              </tbody>
            </table>
            <h2>Membres en manque</h2>
            <table class="tontine-table">
              <thead><tr><th>Membre</th><th>Commande</th><th>Commercial</th><th>Prévue le</th><th>Articles manquants</th></tr></thead>
              <tbody>
                @for (member of members(); track member.deliveryId) {
                  <tr>
                    <td>{{ member.memberName }}</td>
                    <td class="tontine-mono">{{ member.reference }}</td>
                    <td class="tontine-mono">{{ member.commercial || '—' }}</td>
                    <td>{{ member.plannedDate || '—' }}</td>
                    <td class="tontine-num">{{ member.missingArticleCount }}</td>
                  </tr>
                }
              </tbody>
            </table>
            @if (openRequests().length) {
              <h2>Demandes de sortie encore ouvertes</h2>
              <table class="tontine-table">
                <thead><tr><th>Référence</th><th>Statut</th><th>Depuis</th></tr></thead>
                <tbody>
                  @for (req of openRequests(); track req.id) {
                    <tr>
                      <td class="tontine-mono">{{ req.reference }}</td>
                      <td>{{ req.status | statusFr }}</td>
                      <td>{{ req.ageDays }} jour{{ req.ageDays === 1 ? '' : 's' }}{{ req.stale ? ' · en retard' : '' }}</td>
                    </tr>
                  }
                </tbody>
              </table>
            }
          }
        }
      </section>
    </div>
  `,
  styles: [TONTINE_PAGE_STYLES],
})
export class TontineWarehouseGapComponent implements OnInit {
  private readonly http = inject(HttpClient);
  readonly loading = signal(true);
  readonly error = signal<string | null>(null);
  readonly requested = signal<GapLine[]>([]);
  readonly alert = signal<GapLine[]>([]);
  readonly members = signal<GapMember[]>([]);
  readonly openRequests = signal<OpenRequest[]>([]);
  readonly requestedQuantity = signal(0);
  readonly requestedShortage = signal(0);
  readonly preventiveShortage = signal(0);
  date = new Date().toISOString().slice(0, 10);
  unplanned = false;

  ngOnInit(): void {
    this.load();
  }

  load(): void {
    this.loading.set(true);
    this.error.set(null);
    let params = new HttpParams().set('unplanned', String(this.unplanned));
    if (!this.unplanned && this.date) {
      params = params.set('date', this.date);
    }
    this.http.get<{ data: {
      requested: GapLine[];
      preventive: GapLine[];
      requestedQuantity?: number;
      requestedShortage?: number;
      preventiveShortage?: number;
      openRequests?: OpenRequest[];
    } }>(
      `${environment.apiUrl}/api/v1/tontines/warehouse-gap`,
      { params },
    ).subscribe({
      next: (res) => {
        this.requested.set(res.data?.requested ?? []);
        this.alert.set(res.data?.preventive ?? []);
        this.requestedQuantity.set(res.data?.requestedQuantity ?? 0);
        this.requestedShortage.set(res.data?.requestedShortage ?? 0);
        this.preventiveShortage.set(res.data?.preventiveShortage ?? 0);
        this.openRequests.set(res.data?.openRequests ?? []);
        this.loadMembers(params);
      },
      error: (err) => {
        this.loading.set(false);
        this.error.set(apiMessage(err, 'Les manques magasin n’ont pas pu être chargés.'));
      },
    });
  }

  private loadMembers(params: HttpParams): void {
    this.http.get<{ data: { orders: GapMember[] } }>(
      `${environment.apiUrl}/api/v1/tontines/warehouse-gap/members`,
      { params: params.set('page', '0').set('size', '50') },
    ).subscribe({
      next: (res) => {
        this.members.set(res.data?.orders ?? []);
        this.loading.set(false);
      },
      error: (err) => {
        this.loading.set(false);
        this.error.set(apiMessage(err, 'Les membres en manque n’ont pas pu être chargés.'));
      },
    });
  }
}
