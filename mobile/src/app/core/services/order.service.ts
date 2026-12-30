import { Injectable } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { Observable, from, of } from 'rxjs';
import { switchMap, tap, catchError, map } from 'rxjs/operators';
import { environment } from '../../../environments/environment';
import { DatabaseService } from './database.service';
import { Order } from '../../models/order.model';
import { OrderItem } from '../../models/order-item.model';
import { Article } from '../../models/article.model';
import { ApiResponse } from '../../models/api-response.model';
import { Store } from '@ngrx/store';
import { selectAuthUser } from '../../store/auth/auth.selectors';
import { HealthCheckService } from './health-check.service';

import { OrderRepositoryExtensions, OrderRepositoryFilters } from '../repositories/order.repository.extensions';
import { OrderRepository } from '../repositories/order.repository';
import { ArticleRepository } from '../repositories/article.repository';
import { Page } from '../repositories/repository.interface';
import { OrderView } from '../../models/order-view.model';
import { DailyConsentGuardService } from '../../features/daily-consent/daily-consent-guard.service';
import { DailyConsentStateService } from '../daily-consent/daily-consent-state.service';
import { AmountConfirmationService } from '../../features/amount-confirmation/amount-confirmation.service';
import { OrderSyncService } from './sync/order-sync.service';
import { OnlineFirstWriteCoordinator } from './online-first-write.coordinator';
import { SyncEngineService } from '../sync-v2/sync-engine.service';
import { FieldOperationGuardService } from './field-operation-guard.service';
import { requireSyncEngine } from '../sync-v2/require-sync-engine';

interface CreateOrderData {
  clientId: string;
  articles: Array<{ articleId: string; quantity: number; substitutedFromArticleId?: number | null }>;
  totalAmount: number;
  client?: any;
  forceOffline?: boolean;
}
import { generateUuidV7 } from '../sync-v2/uid.util';

@Injectable({
  providedIn: 'root'
})
export class OrderService {
  private commercialUsername: string | undefined;

  constructor(
    private http: HttpClient,
    private dbService: DatabaseService,
    private store: Store,
    private healthCheckService: HealthCheckService,
    private orderRepositoryExtensions: OrderRepositoryExtensions,
    private orderRepository: OrderRepository,
    private articleRepository: ArticleRepository,
    private dailyConsentGuard: DailyConsentGuardService,
    private dailyConsentState: DailyConsentStateService,
    private amountConfirmation: AmountConfirmationService,
    private orderSyncService: OrderSyncService,
    private onlineFirstWriteCoordinator: OnlineFirstWriteCoordinator,
    private syncEngine: SyncEngineService,
    private fieldGuard: FieldOperationGuardService
  ) {
    this.store.select(selectAuthUser).subscribe(user => {
      this.commercialUsername = user?.username;
    });
  }

  /**
   * Get paginated orders with client details (View)
   */
  getOrdersPaginated(page: number, size: number, filters?: OrderRepositoryFilters): Observable<Page<OrderView>> {
    const commercialId = this.commercialUsername;
    if (!commercialId) {
      return of({ content: [], totalElements: 0, totalPages: 0, page, size });
    }
    return from(this.orderRepositoryExtensions.findViewsByCommercialPaginated(commercialId, page, size, filters));
  }

  // Get orders from local database only
  /**
   * @deprecated Use getOrdersPaginated instead for list views
   */
  getOrders(): Observable<Order[]> {
    if (!this.commercialUsername) {
      return of([]);
    }
    // Warning: This might still load many orders if not careful.
    // Ideally we should remove this method or make it paginated.
    // For backward compatibility, we return empty or implement a fetch all via repository if absolutely needed.
    // But since we are optimizing, let's return empty and log warning.
    console.warn('OrderService.getOrders() is deprecated and returns empty array. Use getOrdersPaginated() instead.');
    return of([]);
  }

  // Get order by ID from local database
  getOrderById(orderId: string): Observable<Order | undefined> {
    if (!this.commercialUsername) {
      return of(undefined);
    }
    return from(this.orderRepository.findById(orderId)).pipe(
      map(order => order || undefined),
      catchError(error => {
        console.error('Failed to get order by ID:', error);
        return of(undefined);
      })
    );
  }

  // Get order items by order ID from local database
  getOrderItems(orderId: string): Observable<OrderItem[]> {
    return from(
      this.orderRepository.getItemsForOrder(orderId).then(async (items) => {
        const missingNameIds = items
          .filter((item: any) => !item.articleName && item.articleId)
          .map((item: any) => item.articleId);
        if (missingNameIds.length === 0) {
          return items as OrderItem[];
        }
        const articles = await this.articleRepository.findByIds(missingNameIds);
        return items.map((item: any) => {
          if (item.articleName) {
            return item as OrderItem;
          }
          const article = articles.find(a => a.id === item.articleId);
          return {
            ...item,
            articleName: article?.commercialName || article?.name
          } as OrderItem;
        });
      })
    ).pipe(
      catchError(error => {
        console.error(`Failed to get items for order ${orderId}:`, error);
        return of([]);
      })
    );
  }

  // Get available articles from local database (no stock check for orders)
  getAvailableArticles(): Observable<Article[]> {
    return from(this.articleRepository.findAll()).pipe(
      map(articles => {
        // Pour les commandes, on retourne tous les articles (pas de vérification de stock)
        return articles;
      }),
      catchError(error => {
        console.error('Failed to load articles from local database:', error);
        return of([]);
      })
    );
  }

  // Create a new order - save to local database only (no stock update)
  createOrder(orderData: CreateOrderData): Observable<Order> {
    return from(this.createLocalOrder(orderData)).pipe(
      map(order => {
        return order;
      }),
      catchError(error => {
        console.error('Failed to create order locally:', error);
        throw error;
      })
    );
  }

  private async createLocalOrder(orderData: CreateOrderData): Promise<Order> {
    if (!this.commercialUsername) {
      throw new Error('Commercial user not identified.');
    }
    await this.fieldGuard.assertClientWritable(orderData.clientId, 'CREDIT');

    // Consentement journalier
    await this.dailyConsentGuard.requireDailyConsent();
    const now = new Date().toISOString();

    // OPTIMIZATION: Use count instead of loading all orders
    const totalOrders = await this.orderRepositoryExtensions.countByCommercial(this.commercialUsername);
    const newCount = (totalOrders + 1).toString().padStart(6, '0');
    const commercialCode = this.commercialUsername?.slice(-2).toUpperCase() || 'XX';
    const reference = `CMD-${commercialCode}-${newCount}`;

    // Create order items
    // OPTIMIZATION: Fetch only needed articles
    const articleIds = orderData.articles.map(a => a.articleId);
    const articles = await this.articleRepository.findByIds(articleIds);

    const orderItems: OrderItem[] = orderData.articles.map(item => {
      const articleDetails = articles.find(a => a.id === item.articleId);
      const unitPrice = articleDetails?.creditSalePrice || 0;
      return {
        id: `o-item-${Date.now()}-${item.articleId}`,
        orderId: '',
        articleId: item.articleId,
        quantity: item.quantity,
        unitPrice: unitPrice,
        totalPrice: unitPrice * item.quantity,
        articleName: articleDetails?.commercialName || articleDetails?.name || undefined,
        substitutedFromArticleId: item.substitutedFromArticleId ?? null
      };
    });

    const order: Order = {
      // Le serveur n'accepte qu'un UUID comme identifiant d'agrégat.
      id: generateUuidV7(),
      reference,
      totalAmount: orderData.totalAmount,
      advance: 0, // Les commandes n'ont pas d'avance
      remainingAmount: orderData.totalAmount,
      dailyPayment: 0, // Pas de mise journalière pour les commandes
      startDate: now,
      endDate: '', // Pas de date de fin pour les commandes
      status: 'PENDING', // Statut initial pour les commandes
      clientId: orderData.clientId,
      commercialId: this.commercialUsername || 'unknown',
      isLocal: true,
      isSync: false,
      syncDate: '',
      createdAt: now,
      client: orderData.client,
      articleCount: orderData.articles.length,
      syncHash: '',
      items: orderItems
    };

    // Update order items with correct orderId
    orderItems.forEach(item => {
      item.orderId = order.id;
      item.id = `o-item-${order.id}-${item.articleId}`;
    });

    // Confirmation du montant
    const confirmedAmount = await this.amountConfirmation.confirmAmount(order.totalAmount);
    order.confirmedAmount = confirmedAmount;
    order.operationConsentCode = this.dailyConsentState.getActiveConsentCode() ?? undefined;

    const { forceOffline } = orderData;
    const engine = requireSyncEngine(this.syncEngine);
    {
      const localOrder = await this.persistOrder(order, orderItems, orderData, false);
      const outcome = await engine.enqueueAfterLocalWrite({
        mutation: {
          commercialUsername: this.commercialUsername || order.commercialId || '',
          aggregateType: 'ORDER',
          aggregateUid: localOrder.id,
          operation: 'CREATE',
          dependsOnUid: localOrder.clientId,
          operationConsentCode: localOrder.operationConsentCode ?? null,
          payload: {
            clientUid: localOrder.clientId,
            confirmedAmount: localOrder.confirmedAmount,
            operationConsentCode: localOrder.operationConsentCode,
            items: orderItems.map(i => ({
              articleUid: i.articleId,
              quantity: i.quantity,
              substitutedFromArticleId: i.substitutedFromArticleId ?? null
            }))
          }
        },
        localResult: localOrder,
        forceOffline
      });
      return outcome.mode === 'online'
        ? { ...outcome.data, isLocal: false, isSync: true }
        : outcome.data;
    }
  }

  private async persistOrder(
    order: Order,
    orderItems: OrderItem[],
    orderData: CreateOrderData,
    online: boolean
  ): Promise<Order> {
    let persistedOrder: Order = { ...order, items: orderItems };

    if (online) {
      const response = await this.orderSyncService.postCreateOrder(persistedOrder, orderItems);
      const serverId = response.id.toString();
      persistedOrder = {
        ...persistedOrder,
        id: serverId,
        isLocal: false,
        isSync: true,
        syncDate: new Date().toISOString(),
        items: orderItems.map((item) => ({
          ...item,
          orderId: serverId,
          id: `o-item-${serverId}-${item.articleId}`
        }))
      };
    }

    await this.orderRepository.saveAll([persistedOrder]);

    await this.dbService.addTransaction({
      id: `trans-${persistedOrder.id}`,
      clientId: persistedOrder.clientId,
      referenceId: persistedOrder.reference,
      type: 'ORDER',
      amount: persistedOrder.totalAmount,
      details: `Commande de ${orderData.articles.length} article(s) pour ${orderData.client?.fullName || 'client inconnu'}`,
      date: persistedOrder.createdAt,
      isSync: online,
      isLocal: !online
    });

    return persistedOrder;
  }

  // Update order locally
  updateOrder(orderData: any): Observable<Order> {
    return from(this.updateOrderLocally(orderData)).pipe(
      catchError(error => {
        console.error('Failed to update order:', error);
        throw error;
      })
    );
  }

  private async updateOrderLocally(orderData: any): Promise<Order> {
    if (!this.commercialUsername) {
      throw new Error('Commercial user not identified.');
    }
    try {
      const originalOrder = await this.orderRepository.findById(orderData.id);

      if (!originalOrder) {
        throw new Error('Order not found');
      }

      if (originalOrder.status !== 'PENDING') {
        throw new Error('Seules les commandes en attente peuvent être modifiées.');
      }

      const articleIds = orderData.articles.map((a: any) => a.articleId);
      const articles = await this.articleRepository.findByIds(articleIds);

      const orderItems: OrderItem[] = orderData.articles.map((article: any, index: number) => {
        const articleDetails = articles.find(a => a.id === article.articleId);
        const unitPrice = articleDetails?.creditSalePrice || 0;
        return {
          id: `${orderData.id}-item-${index + 1}`,
          orderId: orderData.id,
          articleId: article.articleId,
          quantity: article.quantity,
          unitPrice: unitPrice,
          totalPrice: unitPrice * article.quantity,
          articleName: articleDetails?.commercialName || articleDetails?.name || undefined
        };
      });

      const nextClientId = orderData.clientId || orderData.client?.id || originalOrder.clientId;
      const totalAmount = orderData.totalAmount ?? orderItems.reduce((sum, item) => sum + item.totalPrice, 0);

      const updatedOrder: Order = {
        ...originalOrder,
        clientId: nextClientId,
        totalAmount,
        remainingAmount: totalAmount,
        articleCount: orderData.articles.length,
        isSync: false,
        isLocal: true,
        syncDate: new Date().toISOString(),
        items: orderItems
      };

      await this.orderRepository.saveAll([updatedOrder]);

      return updatedOrder;
    } catch (error) {
      console.error('Failed to update order locally:', error);
      throw error;
    }
  }

  // Delete order locally
  deleteOrder(orderId: string): Observable<boolean> {
    return from(this.deleteOrderLocally(orderId)).pipe(
      catchError(error => {
        console.error('Failed to delete order:', error);
        return of(false);
      })
    );
  }

  private async deleteOrderLocally(orderId: string): Promise<boolean> {
    if (!this.commercialUsername) {
      throw new Error('Commercial user not identified.');
    }
    try {
      console.log(`Starting deletion of order: ${orderId}`);

      // Use Repository to delete
      await this.orderRepository.deleteOrder(orderId);

      console.log(`Successfully deleted order ${orderId}`);
      return true;
    } catch (error) {
      console.error('Failed to delete order locally:', error);
      return false;
    }
  }

  // Get orders by client ID
  getOrdersByClient(clientId: string): Observable<Order[]> {
    if (!this.commercialUsername) {
      return of([]);
    }
    // OPTIMIZATION: Use paginated query with filter
    return from(this.orderRepositoryExtensions.findByCommercialPaginated(
        this.commercialUsername,
        0,
        1000, // Reasonable limit
        { clientId: clientId }
    )).pipe(
      map(page => page.content),
      catchError(error => {
        console.error('Failed to get orders by client:', error);
        return of([]);
      })
    );
  }

  // Get pending orders (for sync)
  getPendingOrders(): Observable<Order[]> {
    if (!this.commercialUsername) {
      return of([]);
    }
    // OPTIMIZATION: Use findUnsynced
    return from(this.orderRepository.findUnsynced(this.commercialUsername, 1000, 0)).pipe(
      catchError(error => {
        console.error('Failed to get pending orders:', error);
        return of([]);
      })
    );
  }

  // Mark order as synced
  markOrderAsSynced(orderId: string): Observable<boolean> {
    return from(this.markOrderAsSyncedLocally(orderId)).pipe(
      catchError(error => {
        console.error('Failed to mark order as synced:', error);
        return of(false);
      })
    );
  }

  private async markOrderAsSyncedLocally(orderId: string): Promise<boolean> {
    if (!this.commercialUsername) {
      throw new Error('Commercial user not identified.');
    }
    try {
      // Same id: flags only. Different id handled by sync services via markAsSynced(local, server).
      await this.orderRepository.markAsSynced(orderId, orderId);
      return true;
    } catch (error) {
      console.error('Failed to mark order as synced:', error);
      return false;
    }
  }
}
