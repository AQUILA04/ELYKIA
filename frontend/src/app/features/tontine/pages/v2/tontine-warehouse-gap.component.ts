import { ChangeDetectionStrategy, Component, OnInit, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { HttpClient, HttpParams } from '@angular/common/http';
import { ElyEmptyStateComponent, ElyPageHeaderComponent } from '@shared/ui';
import { environment } from '@env/environment';
import { TONTINE_PAGE_STYLES } from '../../tontine-page.styles';
import { apiMessage } from '../../tontine-v2.service';

interface GapLine {
  articleId: number;
  articleName: string;
  quantity: number;
  warehouseAvailable: number;
  shortage: number;
}

@Component({
  selector: 'app-tontine-warehouse-gap',
  standalone: true,
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [FormsModule, ElyPageHeaderComponent, ElyEmptyStateComponent],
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
        } @else if (requested().length === 0 && alert().length === 0) {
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
    this.http.get<{ data: { requested: GapLine[]; preventive: GapLine[] } }>(
      `${environment.apiUrl}/api/v1/tontines/warehouse-gap`,
      { params },
    ).subscribe({
      next: (res) => {
        this.requested.set(res.data?.requested ?? []);
        this.alert.set(res.data?.preventive ?? []);
        this.loading.set(false);
      },
      error: (err) => {
        this.loading.set(false);
        this.error.set(apiMessage(err, 'Les manques magasin n’ont pas pu être chargés.'));
      },
    });
  }
}
