import {
  Component,
  OnInit,
  OnDestroy,
  ChangeDetectionStrategy,
  ChangeDetectorRef,
  ViewEncapsulation
} from '@angular/core';
import { ActivatedRoute, Router } from '@angular/router';
import { Subject } from 'rxjs';
import { takeUntil, finalize } from 'rxjs/operators'; // CORRECTION : Ajout de 'finalize'
import { MatDialog } from '@angular/material/dialog';
import { MatSnackBar } from '@angular/material/snack-bar';

import { OrderService } from '../../services/order.service';
import {
  Order,
  OrderAction,
  OrderStatus,
  OrderSource,
  getAvailableActions,
  getOrderStatusLabel,
  getOrderStatusColor,
  formatCurrency,
  formatDateTime,
  canModifyOrder,
  canDeleteOrder,
  canSellOrder,
  OrderItem,
  getOrderClientName,
  getOrderCommercial,
  getOrderItemArticleName,
  getOrderItemArticleSubtitle,
  getOrderItemTotal,
} from '../../types/order.types';
import { AuthService } from '@features/auth/service/auth.service';
import { UserService } from '@features/user/service/user.service';
import { UserProfile } from '@shared/models/user-profile.enum';
import { OrderConfirmationModalComponent } from '../../components/modals/order-confirmation-modal/order-confirmation-modal.component';
import {
  OrderStockRequestModalComponent,
  OrderStockRequestModalResult
} from '../../components/modals/order-stock-request-modal/order-stock-request-modal.component';

@Component({
  selector: 'app-order-details',
  templateUrl: './order-details.component.html',
  styleUrls: ['./order-details.component.scss'],
  changeDetection: ChangeDetectionStrategy.OnPush,
  encapsulation: ViewEncapsulation.None,
  standalone: false
})
export class OrderDetailsComponent implements OnInit, OnDestroy {
  private destroy$ = new Subject<void>();
  private dateIntervalId?: ReturnType<typeof setInterval>;

  order: Order | null = null;
  isLoading = true;
  isProcessing = false;
  orderId: number | null = null;
  currentDate = new Date();
  onlineMode = false;

  OrderStatus = OrderStatus;
  OrderAction = OrderAction;

  constructor(
    private route: ActivatedRoute,
    private router: Router,
    private orderService: OrderService,
    private dialog: MatDialog,
    private snackBar: MatSnackBar,
    private cdr: ChangeDetectorRef,
    private authService: AuthService,
    private userService: UserService
  ) { }

  ngOnInit(): void {
    this.onlineMode = this.route.snapshot.data['source'] === OrderSource.CUSTOMER_SPACE
      || this.router.url.includes('/orders/online');
    this.route.params.pipe(
      takeUntil(this.destroy$)
    ).subscribe(params => {
      if (params['id']) {
        this.orderId = +params['id'];
        this.loadOrder();
      } else {
        this.isLoading = false;
      }
    });

    this.dateIntervalId = setInterval(() => {
      this.currentDate = new Date();
    }, 1000);
  }

  ngOnDestroy(): void {
    this.destroy$.next();
    this.destroy$.complete();
    if (this.dateIntervalId) {
      clearInterval(this.dateIntervalId);
    }
  }

  private loadOrder(): void {
    if (!this.orderId) return;

    this.isLoading = true;
    this.orderService.getOrderById(this.orderId).pipe(
      takeUntil(this.destroy$),
      // L'opérateur finalize s'assure que isLoading passe à false même en cas d'erreur
      finalize(() => {
        this.isLoading = false;
        // CORRECTION : On notifie Angular que l'état a changé
        this.cdr.markForCheck();
      })
    ).subscribe({
      next: (response) => {
        this.order = response.data ?? null;
        if (!this.order) {
          this.showError('Commande non trouvée');
          this.router.navigate(['/orders']);
        }
      },
      error: () => {
        this.showError('Erreur lors du chargement de la commande');
        this.router.navigate(['/orders']);
      }
    });
  }

  // === GETTERS POUR LE TEMPLATE ===
  get availableActions(): OrderAction[] {
    if (!this.order) {
      return [];
    }
    const user = this.authService.getCurrentUser();
    return getAvailableActions(this.order, {
      onlineMode: this.onlineMode,
      username: user?.username ?? null,
      canDelete: this.authService.hasRole('ROLE_DEL_ORDER'),
      canDeny: this.userService.hasProfile(UserProfile.GESTIONNAIRE)
        || this.userService.hasProfile(UserProfile.ADMIN)
        || this.userService.hasProfile(UserProfile.SUPER_ADMIN),
      canRequestStock: this.authService.hasRole('ROLE_ORDER_STOCK_REQUEST')
    }).filter(action => action !== OrderAction.VIEW);
  }
  get canEdit(): boolean { return this.order && !this.onlineMode ? canModifyOrder(this.order.status) : false; }
  get canDelete(): boolean {
    return !!this.order && this.authService.hasRole('ROLE_DEL_ORDER') && canDeleteOrder(this.order.status);
  }
  get canSell(): boolean { return this.order ? canSellOrder(this.order.status) : false; }
  get statusLabel(): string { return this.order ? getOrderStatusLabel(this.order.status) : ''; }
  get statusColor(): string { return this.order ? getOrderStatusColor(this.order.status) : 'secondary'; }
  get totalItems(): number { return this.order ? (this.order.items || []).reduce((total, item) => total + item.quantity, 0) : 0; }
  get uniqueItemsCount(): number { return this.order ? (this.order.items || []).length : 0; }
  getClientName = getOrderClientName;
  getCommercial = getOrderCommercial;
  getItemArticleName = getOrderItemArticleName;
  getItemArticleSubtitle = getOrderItemArticleSubtitle;
  getItemTotal = getOrderItemTotal;

  // === ACTIONS ===
  goBack(): void {
    this.router.navigate([this.onlineMode ? '/orders/online' : '/orders']);
  }
  editOrder(): void { if (this.order && this.canEdit) this.router.navigate(['/orders/edit', this.order.id]); }

  deleteOrder(): void {
    if (!this.order || !this.canDelete) return;
    this.confirmAction(
      'Supprimer la commande',
      `Êtes-vous sûr de vouloir supprimer la commande #${this.order.id} ? Cette action est irréversible.`,
      () => this.performDelete()
    );
  }

  acceptOrder(): void {
    if (this.order) {
      this.updateOrderStatus(OrderStatus.ACCEPTED, this.onlineMode ? 'validée' : 'acceptée');
    }
  }
  denyOrder(): void { if (this.order) this.updateOrderStatus(OrderStatus.DENIED, 'refusée'); }
  cancelOrder(): void { if (this.order) this.updateOrderStatus(OrderStatus.CANCEL, 'annulée'); }

  sellOrder(): void {
    if (!this.order || !this.canSell) return;
    const title = this.onlineMode ? 'Marquer comme livrée' : 'Transformer en vente';
    const message = this.onlineMode
      ? `Marquer la commande #${this.order.id} comme livrée et créer la vente ?`
      : `Êtes-vous sûr de vouloir transformer la commande #${this.order.id} en vente ?`;
    this.confirmAction(title, message, () => this.performSell());
  }

  downloadSheet(): void {
    if (!this.order || this.isProcessing) {
      return;
    }
    const orderId = this.order.id;
    this.isProcessing = true;
    this.cdr.markForCheck();
    this.orderService.downloadOrderSheet(orderId).pipe(
      takeUntil(this.destroy$),
      finalize(() => {
        this.isProcessing = false;
        this.cdr.markForCheck();
      })
    ).subscribe({
      next: (data) => {
        const blob = new Blob([data], { type: 'application/pdf' });
        const url = window.URL.createObjectURL(blob);
        const link = document.createElement('a');
        link.href = url;
        link.download = `fiche-commande-${orderId}.pdf`;
        link.click();
        window.URL.revokeObjectURL(url);
        this.showSuccess('Fiche de commande téléchargée');
      },
      error: (err) => this.showError(err?.error?.message || 'Erreur lors du téléchargement de la fiche')
    });
  }

  createStockRequest(): void {
    if (!this.order) return;
    const dialogRef = this.dialog.open(OrderStockRequestModalComponent, {
      width: '560px',
      data: { orders: [this.order] }
    });
    dialogRef.afterClosed().subscribe((result: OrderStockRequestModalResult | undefined) => {
      if (!result?.confirmed || !this.order) {
        return;
      }
      this.isProcessing = true;
      this.cdr.markForCheck();
      this.orderService.createStockRequestFromOrders([this.order.id], result.forNextMonth).pipe(
        takeUntil(this.destroy$),
        finalize(() => {
          this.isProcessing = false;
          this.cdr.markForCheck();
        })
      ).subscribe({
        next: () => {
          this.showSuccess('Demande de stock créée avec succès');
          this.loadOrder();
        },
        error: (err) => {
          this.showError(err?.error?.message || 'Erreur lors de la création de la demande de stock');
        }
      });
    });
  }

  // === MÉTHODES PRIVÉES ===
  private updateOrderStatus(newStatus: OrderStatus, actionLabel: string): void {
    if (!this.order) return;
    this.isProcessing = true;
    this.orderService.updateOrdersStatus({ orderIds: [this.order.id], newStatus }).pipe(
      takeUntil(this.destroy$),
      finalize(() => {
        this.isProcessing = false;
        this.cdr.markForCheck(); // Notifier Angular après l'action
      })
    ).subscribe({
      next: (response) => {
        this.order = response.data?.[0] || this.order;
        this.showSuccess(`Commande ${actionLabel} avec succès`);
      },
      error: () => {
        this.showError(`Erreur lors de la mise à jour du statut`);
      }
    });
  }

  private performDelete(): void {
    if (!this.order) return;
    this.isProcessing = true;
    this.cdr.markForCheck();
    this.orderService.deleteOrder(this.order.id).pipe(
      takeUntil(this.destroy$),
      finalize(() => {
        this.isProcessing = false;
        this.cdr.markForCheck();
      })
    ).subscribe({
      next: () => {
        this.showSuccess('Commande supprimée avec succès');
        this.router.navigate(['/orders']);
      },
      error: () => {
        this.showError('Erreur lors de la suppression de la commande');
      }
    });
  }

  private performSell(): void {
    if (!this.order) return;
    this.isProcessing = true;
    this.cdr.markForCheck();
    this.orderService.sellOrder(this.order.id).pipe(
      takeUntil(this.destroy$),
      finalize(() => {
        this.isProcessing = false;
        this.cdr.markForCheck();
      })
    ).subscribe({
      next: () => {
        this.showSuccess(this.onlineMode ? 'Commande marquée comme livrée' : 'Commande transformée en vente avec succès');
        this.loadOrder();
      },
      error: () => {
        this.showError('Erreur lors de la transformation en vente');
      }
    });
  }

  private confirmAction(title: string, message: string, callback: () => void): void {
    const dialogRef = this.dialog.open(OrderConfirmationModalComponent, { width: '400px', data: { title, message } });
    dialogRef.afterClosed().subscribe(result => { if (result) callback(); });
  }

  private showSuccess(message: string): void { this.snackBar.open(message, 'Fermer', { duration: 3000, panelClass: ['success-snackbar'] }); }
  private showError(message: string): void { this.snackBar.open(message, 'Fermer', { duration: 5000, panelClass: ['error-snackbar'] }); }

  // === MÉTHODES UTILITAIRES POUR LE TEMPLATE ===
  formatCurrency = (amount: number | undefined): string => {
    if (amount === undefined || amount === null) {
      return '...';
    }
    return formatCurrency(amount);
  };

  formatDateTime = (dateString: string | undefined): string => {
    if (!dateString) {
      return '--';
    }
    return formatDateTime(dateString);
  };

  getActionIcon(action: OrderAction): string {
    const icons: Record<OrderAction, string> = {
      [OrderAction.VIEW]: 'visibility', [OrderAction.EDIT]: 'edit', [OrderAction.DELETE]: 'delete',
      [OrderAction.ACCEPT]: 'check', [OrderAction.DENY]: 'close',
      [OrderAction.SELL]: this.onlineMode ? 'local_shipping' : 'monetization_on',
      [OrderAction.MARK_READY]: 'inventory',
      [OrderAction.CANCEL]: 'cancel',
      [OrderAction.STOCK_REQUEST]: 'inventory_2'
    };
    return icons[action] || 'more_vert';
  }

  getActionLabel(action: OrderAction): string {
    const labels: Record<OrderAction, string> = {
      [OrderAction.VIEW]: 'Voir', [OrderAction.EDIT]: 'Modifier', [OrderAction.DELETE]: 'Supprimer',
      [OrderAction.ACCEPT]: this.onlineMode ? 'Valider' : 'Accepter',
      [OrderAction.DENY]: 'Refuser',
      [OrderAction.SELL]: this.onlineMode ? 'Marquer comme livrée' : 'Transformer en vente',
      [OrderAction.MARK_READY]: 'Marquer prête',
      [OrderAction.CANCEL]: 'Annuler',
      [OrderAction.STOCK_REQUEST]: 'Faire une demande de stock'
    };
    return labels[action] || action;
  }

  getStatusBadgeClass(status: OrderStatus): string {
    const classes: Record<string, string> = {
      [OrderStatus.PENDING]: 'status-pending',
      [OrderStatus.ACCEPTED]: 'status-accepted',
      [OrderStatus.READY]: 'status-accepted',
      [OrderStatus.SOLD]: 'status-sold',
      [OrderStatus.DENIED]: 'status-denied',
      [OrderStatus.CANCEL]: 'status-cancelled'
    };
    return classes[status] || 'status-default';
  }

  getActionButtonClass(action: OrderAction): string {
    switch (action) {
      case OrderAction.ACCEPT:
      case OrderAction.MARK_READY:
      case OrderAction.SELL:
      case OrderAction.STOCK_REQUEST:
        return 'btn-success';
      case OrderAction.DELETE:
      case OrderAction.DENY:
      case OrderAction.CANCEL:
        return 'btn-danger';
      default:
        return '';
    }
  }

  executeAction(action: OrderAction): void {
    switch (action) {
      case OrderAction.EDIT: this.editOrder(); break;
      case OrderAction.DELETE: this.deleteOrder(); break;
      case OrderAction.ACCEPT: this.acceptOrder(); break;
      case OrderAction.MARK_READY: this.updateOrderStatus(OrderStatus.READY, 'prête'); break;
      case OrderAction.DENY: this.denyOrder(); break;
      case OrderAction.SELL: this.sellOrder(); break;
      case OrderAction.CANCEL: this.cancelOrder(); break;
      case OrderAction.STOCK_REQUEST: this.createStockRequest(); break;
    }
  }

  trackByItemId = (index: number, item: OrderItem): number => item.id;
}

