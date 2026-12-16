import { Component, Input, Output, EventEmitter } from '@angular/core';
import { Router } from '@angular/router';
import { LinkedTontineOrder, StockRequest } from '../../models/stock-request.model';
import { StockApiService } from '../../services/stock-api.service';

@Component({
  selector: 'app-request-list',
  templateUrl: './request-list.component.html',
  styleUrls: ['./request-list.component.scss'],
  standalone: false
})
export class RequestListComponent {
  @Input() context: 'STANDARD' | 'TONTINE' = 'STANDARD';
  @Input() requests: StockRequest[] = [];
  @Input() loading: boolean = false;
  @Input() cancellingId: number | null = null;
  @Output() operationTap = new EventEmitter<StockRequest>();
  @Output() cancelTap = new EventEmitter<StockRequest>();

  linkedOrdersRequest: StockRequest | null = null;
  linkedOrders: LinkedTontineOrder[] = [];
  linkedOrdersLoading = false;

  constructor(
    private router: Router,
    private stockApi: StockApiService
  ) {}

  requestAge(request: StockRequest): number {
    const raw = request.requestDate || request.createdAt;
    if (!raw) {
      return 0;
    }
    const start = new Date(raw);
    const today = new Date();
    const utc = Date.UTC(today.getFullYear(), today.getMonth(), today.getDate())
      - Date.UTC(start.getFullYear(), start.getMonth(), start.getDate());
    return Math.max(0, Math.round(utc / 86400000));
  }

  linkedOrderBadge(count: number | undefined): string {
    const value = count || 0;
    return value > 1 ? `${value} commandes liées` : `${value} commande liée`;
  }

  linkedOrderStatusLabel(status: string | null | undefined): string {
    switch (status) {
      case 'PENDING': return 'En attente';
      case 'VALIDATED': return 'Validée';
      case 'DELIVERED': return 'Livrée';
      case 'SESSION_INPROGRESS': return 'Session en cours';
      case 'CANCELLED': return 'Annulée';
      default: return status || '—';
    }
  }

  openLinkedOrders(event: Event, request: StockRequest): void {
    event.stopPropagation();
    this.linkedOrdersRequest = request;
    this.linkedOrders = [];
    this.linkedOrdersLoading = true;
    this.stockApi.getTontineLinkedOrders(request.id).subscribe({
      next: orders => {
        this.linkedOrders = orders || [];
        this.linkedOrdersLoading = false;
      },
      error: () => {
        this.linkedOrders = [];
        this.linkedOrdersLoading = false;
      }
    });
  }

  closeLinkedOrders(): void {
    this.linkedOrdersRequest = null;
    this.linkedOrders = [];
    this.linkedOrdersLoading = false;
  }

  openLinkedOrder(order: LinkedTontineOrder): void {
    if (!order.memberId) {
      return;
    }
    this.closeLinkedOrders();
    this.router.navigate(['/tontine/member-detail', order.memberId]);
  }

  onOperationTap(request: StockRequest): void {
    this.operationTap.emit(request);
  }

  onCancelTap(event: Event, request: StockRequest): void {
    event.stopPropagation(); // prevent triggering operationTap
    this.cancelTap.emit(request);
  }

  isCancellable(status: string | null | undefined): boolean {
    return status === 'CREATED' || status === 'PENDING';
  }

  /**
   * Returns the CSS modifier class for a request status badge.
   * Handles null/undefined status safely to avoid 'status-null' CSS classes.
   */
  getBadgeClass(status: string | null | undefined): string {
    if (!status) return 'status-pending';
    return `status-${status.toLowerCase()}`;
  }

  /** trackBy function for ngFor — prevents full DOM re-render on data refresh. */
  trackById(_index: number, request: StockRequest): number {
    return request.id;
  }

  /**
   * Returns a French label for a status code (maquette: EN ATTENTE / VALIDÉE / LIVRÉE).
   * Falls back to the raw status string if not recognised.
   */
  getStatusLabel(status: string | null | undefined): string {
    if (!status) return 'EN ATTENTE';
    const map: Record<string, string> = {
      CREATED:   'EN ATTENTE',
      PENDING:   'EN ATTENTE',
      VALIDATED: 'VALIDÉE',
      APPROVED:  'VALIDÉE',
      DELIVERED: 'LIVRÉE',
      REFUSED:   'REFUSÉE',
      CANCELLED: 'ANNULÉE',
    };
    return map[status.toUpperCase()] ?? status.toUpperCase();
  }
}
