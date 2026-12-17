import { Injectable } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { firstValueFrom } from 'rxjs';
import { environment } from '../../../environments/environment';
import { ApiResponse } from '../../models/api-response.model';
import { Client } from '../../models/client.model';
import { Recovery } from '../../models/recovery.model';
import { Distribution } from '../../models/distribution.model';
import { ConnectivityService } from './connectivity.service';
import { HybridSyncPreferenceService } from './hybrid-sync-preference.service';
import { ClientRepository } from '../repositories/client.repository';
import { ClientRepositoryExtensions, ClientRepositoryFilters } from '../repositories/client.repository.extensions';
import { RecoveryRepository } from '../repositories/recovery.repository';
import { RecoveryRepositoryExtensions, RecoveryRepositoryFilters } from '../repositories/recovery.repository.extensions';
import { DistributionRepositoryExtensions, DistributionRepositoryFilters } from '../repositories/distribution.repository.extensions';
import { DistributionRepository } from '../repositories/distribution.repository';
import { LocalityRepository } from '../repositories/locality.repository';
import { LocalityRepositoryExtensions, LocalityRepositoryFilters } from '../repositories/locality.repository.extensions';
import { Locality } from '../../models/locality.model';
import {
  TontineMemberRepositoryExtensions,
  TontineMemberRepositoryFilters
} from '../repositories/tontine-member.repository.extensions';
import {
  TontineCollectionRepositoryExtensions,
  TontineCollectionRepositoryFilters
} from '../repositories/tontine-collection.repository.extensions';
import {
  TontineDeliveryRepositoryExtensions,
  TontineDeliveryRepositoryFilters
} from '../repositories/tontine-delivery.repository.extensions';
import {
  TontineStockRepositoryExtensions,
  TontineStockRepositoryFilters
} from '../repositories/tontine-stock.repository.extensions';
import { CommercialStockRepository } from '../repositories/commercial-stock.repository';
import { StockSnapshotRepository } from '../repositories/stock-snapshot.repository';
import { ArticleRepository } from '../repositories/article.repository';
import { CommercialStockItemDto } from '../../models/commercial-stock-item.model';
import { Article } from '../../models/article.model';
import { DatabaseService } from './database.service';
import { Page } from '../repositories/repository.interface';
import { LoggerService } from './logger.service';
import { mapApiCollectionToLocal, mapApiMemberToLocal, shouldSkipPulledCollection } from './tontine-allocation.mapper';
import { hasPersistableTontineDeliveryId, memberIdsWithoutOpenServerDelivery, resolvePulledTontineDeliveryStatus } from '../utils/tontine-delivery-status.util';

@Injectable({
  providedIn: 'root'
})
export class OnlineListRefreshService {
  constructor(
    private readonly http: HttpClient,
    private readonly connectivityService: ConnectivityService,
    private readonly hybridSyncPreferenceService: HybridSyncPreferenceService,
    private readonly clientRepository: ClientRepository,
    private readonly clientRepositoryExtensions: ClientRepositoryExtensions,
    private readonly recoveryRepository: RecoveryRepository,
    private readonly recoveryRepositoryExtensions: RecoveryRepositoryExtensions,
    private readonly distributionRepository: DistributionRepository,
    private readonly distributionRepositoryExtensions: DistributionRepositoryExtensions,
    private readonly localityRepository: LocalityRepository,
    private readonly localityRepositoryExtensions: LocalityRepositoryExtensions,
    private readonly tontineMemberRepositoryExtensions: TontineMemberRepositoryExtensions,
    private readonly tontineCollectionRepositoryExtensions: TontineCollectionRepositoryExtensions,
    private readonly tontineDeliveryRepositoryExtensions: TontineDeliveryRepositoryExtensions,
    private readonly tontineStockRepositoryExtensions: TontineStockRepositoryExtensions,
    private readonly commercialStockRepository: CommercialStockRepository,
    private readonly stockSnapshotRepository: StockSnapshotRepository,
    private readonly articleRepository: ArticleRepository,
    private readonly databaseService: DatabaseService,
    private readonly log: LoggerService
  ) {}

  private async shouldRefreshFromServer(): Promise<boolean> {
    const hybridEnabled = await this.hybridSyncPreferenceService.isHybridSyncEnabled();
    if (!hybridEnabled) {
      return false;
    }
    return this.connectivityService.checkBackendReachable();
  }

  async refreshClientsPage(
    commercialUsername: string,
    page: number,
    size: number,
    filters?: ClientRepositoryFilters
  ): Promise<Page<any> | null> {
    if (!await this.shouldRefreshFromServer()) {
      return null;
    }

    try {
      const searchParam = filters?.searchQuery ? `&search=${encodeURIComponent(filters.searchQuery)}` : '';
      const url = `${environment.apiUrl}/api/v1/clients/by-commercial/${commercialUsername}?page=${page}&size=${size}&sort=id,desc${searchParam}`;
      const response = await firstValueFrom(
        this.http.get<ApiResponse<{ content: Client[]; page: { totalPages: number; number: number; totalElements: number } }>>(url)
      );

      const clients = response.data?.content || [];
      if (clients.length > 0) {
        await this.clientRepository.reconcileIncomingServerClients(clients, commercialUsername);
        await this.clientRepository.saveAll(clients);
      }

      return this.clientRepositoryExtensions.findViewsByCommercialPaginated(commercialUsername, page, size, filters);
    } catch (error) {
      void this.log.log(`[OnlineListRefresh] clients page ${page} failed: ${String(error)}`);
      return null;
    }
  }

  async refreshRecoveriesPage(
    commercialUsername: string,
    page: number,
    size: number,
    filters?: RecoveryRepositoryFilters
  ): Promise<Page<any> | null> {
    if (!await this.shouldRefreshFromServer()) {
      return null;
    }

    try {
      const url = `${environment.apiUrl}/api/v1/mobiles/credit-timelines/${commercialUsername}`;
      const response = await firstValueFrom(this.http.get<ApiResponse<Recovery[]>>(url));
      const recoveries = response.data || [];

      await this.recoveryRepository.deleteSynced(commercialUsername);
      const enrichedRecoveries = recoveries.map((recovery) => ({
        ...recovery,
        id: recovery.reference || recovery.id,
        commercialId: recovery.commercialId || commercialUsername,
        isSync: true,
        isLocal: false,
        syncDate: new Date().toISOString()
      }));
      if (enrichedRecoveries.length > 0) {
        await this.recoveryRepository.saveAll(enrichedRecoveries);
      }

      return this.recoveryRepositoryExtensions.findViewsByCommercialPaginated(commercialUsername, page, size, filters);
    } catch (error) {
      void this.log.log(`[OnlineListRefresh] recoveries page ${page} failed: ${String(error)}`);
      return null;
    }
  }

  async refreshDistributionsPage(
    commercialUsername: string,
    page: number,
    size: number,
    filters?: DistributionRepositoryFilters
  ): Promise<Page<any> | null> {
    if (!await this.shouldRefreshFromServer()) {
      return null;
    }

    try {
      const searchParam = filters?.searchQuery ? `&search=${encodeURIComponent(filters.searchQuery)}` : '';
      const url = `${environment.apiUrl}/api/v1/credits/by-commercial/${commercialUsername}?page=${page}&size=${size}&sort=id,desc${searchParam}`;
      const response = await firstValueFrom(this.http.get<ApiResponse<any>>(url));
      const distributions: Distribution[] = response.data?.content || [];

      if (distributions.length > 0) {
        await this.distributionRepository.reconcileIncomingServerDistributions(distributions);
        await this.distributionRepository.healSyncedLocalDuplicates(commercialUsername);
        await this.databaseService.saveDistributionsAndItems(distributions);
      }

      return this.distributionRepositoryExtensions.findViewsByCommercialPaginated(commercialUsername, page, size, filters);
    } catch (error) {
      void this.log.log(`[OnlineListRefresh] distributions page ${page} failed: ${String(error)}`);
      return null;
    }
  }

  async refreshLocalitiesPage(
    page: number,
    size: number,
    filters?: LocalityRepositoryFilters
  ): Promise<Page<Locality> | null> {
    if (!await this.shouldRefreshFromServer()) {
      return null;
    }

    try {
      const url = `${environment.apiUrl}/api/v1/localities?page=${page}&size=${size}&sort=name,asc`;
      const response = await firstValueFrom(
        this.http.get<ApiResponse<{
          content: Locality[];
          totalElements: number;
          totalPages: number;
          number: number;
        }>>(url)
      );

      const serverPage = response.data;
      const localities = (serverPage?.content || []).map((locality) => ({
        ...locality,
        id: String(locality.id),
        isSync: true,
        isLocal: false,
        syncDate: new Date().toISOString()
      }));

      if (localities.length > 0) {
        await this.localityRepository.saveAll(localities);
      }

      return this.localityRepositoryExtensions.findAllPaginated(page, size, filters);
    } catch (error) {
      void this.log.log(`[OnlineListRefresh] localities page ${page} failed: ${String(error)}`);
      return null;
    }
  }

  async refreshTontineMembersPage(
    sessionId: string,
    commercialUsername: string,
    page: number,
    size: number,
    filters?: TontineMemberRepositoryFilters
  ): Promise<Page<any> | null> {
    if (!sessionId || !commercialUsername || !await this.shouldRefreshFromServer()) {
      return null;
    }

    try {
      const searchParam = filters?.searchQuery ? `&search=${encodeURIComponent(filters.searchQuery)}` : '';
      const statusParam = filters?.deliveryStatus
        ? `&deliveryStatus=${encodeURIComponent(filters.deliveryStatus)}`
        : filters?.excludeDelivered ? '&excludeDelivered=true' : '';
      const url =
        `${environment.apiUrl}/api/v1/tontines/members?page=${page}&size=${size}` +
        `&commercial=${encodeURIComponent(commercialUsername)}${searchParam}${statusParam}`;

      const response = await firstValueFrom(this.http.get<ApiResponse<any>>(url));
      const pageData = response.data;
      const members = pageData?.content || [];
      const unsyncedTotals = await this.databaseService.getUnsyncedCollectionsTotals();
      const unsyncedMap = new Map<string, number>();
      unsyncedTotals.forEach((t) => unsyncedMap.set(String(t.tontineMemberId), t.total));

      const mappedMembers = members.map((m: any) => {
        const memberIdStr = String(m.id);
        const localUnsynced = unsyncedMap.get(memberIdStr) || 0;
        return mapApiMemberToLocal(m, sessionId, commercialUsername, localUnsynced);
      });

      const deliveries: any[] = [];
      members.forEach((m: any) => {
        if (!hasPersistableTontineDeliveryId(m.delivery?.id)) {
          return;
        }
        deliveries.push({
          id: String(m.delivery.id),
          reference: m.delivery.reference ?? null,
          authenticityCode: m.delivery.authenticityCode ?? null,
          plannedDeliveryDate: m.delivery.plannedDeliveryDate ?? null,
          tontineMemberId: String(m.id),
          commercialUsername,
          requestDate: m.delivery.requestDate,
          deliveryDate: m.delivery.deliveryDate,
          totalAmount: m.delivery.totalAmount,
          status: resolvePulledTontineDeliveryStatus(m.delivery, m.deliveryStatus),
          isLocal: false,
          isSync: true,
          items: (m.delivery.items || []).map((i: any) => {
            const articleId = i.articleId || i.articles?.id || i.article?.id;
            return {
              id: String(i.id),
              tontineDeliveryId: String(m.delivery.id),
              articleId: articleId != null ? String(articleId) : null,
              quantity: i.quantity,
              unitPrice: i.unitPrice,
              totalPrice: i.totalPrice
            };
          })
        });
      });

      if (mappedMembers.length > 0) {
        await this.databaseService.saveTontineMembers(mappedMembers);
      }
      await this.databaseService.cancelSyncedDeliveriesForMembers(
        memberIdsWithoutOpenServerDelivery(members));
      if (deliveries.length > 0) {
        await this.databaseService.saveTontineDeliveries(deliveries);
      }

      return this.tontineMemberRepositoryExtensions.findBySessionAndCommercialPaginated(
        sessionId,
        commercialUsername,
        page,
        size,
        filters
      );
    } catch (error) {
      void this.log.log(`[OnlineListRefresh] tontine members page ${page} failed: ${String(error)}`);
      return null;
    }
  }

  async refreshTontineCollectionsPage(
    commercialUsername: string,
    page: number,
    size: number,
    filters?: TontineCollectionRepositoryFilters
  ): Promise<Page<any> | null> {
    if (!commercialUsername || !await this.shouldRefreshFromServer()) {
      return null;
    }

    try {
      const url = `${environment.apiUrl}/api/v1/tontines/collections?page=${page}&size=${size}`;
      const response = await firstValueFrom(this.http.get<ApiResponse<any>>(url));
      const pageData = response.data;
      const collections = pageData?.content || [];

      const unsyncedIds = new Set(await this.databaseService.getUnsyncedLocalCollectionIds());
      const mappedCollections = collections
        .filter((c: any) => !shouldSkipPulledCollection(c, unsyncedIds))
        .map((c: any) => mapApiCollectionToLocal(c, commercialUsername))
        .filter((c: any) => !!c.tontineMemberId && c.tontineMemberId !== 'undefined');

      if (mappedCollections.length > 0) {
        await this.databaseService.saveTontineCollections(mappedCollections);
      }

      return this.tontineCollectionRepositoryExtensions.findViewsByCommercialPaginated(
        commercialUsername,
        page,
        size,
        filters
      );
    } catch (error) {
      void this.log.log(`[OnlineListRefresh] tontine collections page ${page} failed: ${String(error)}`);
      return null;
    }
  }

  async refreshTontineDeliveriesPage(
    commercialUsername: string,
    page: number,
    size: number,
    filters?: TontineDeliveryRepositoryFilters
  ): Promise<Page<any> | null> {
    if (!commercialUsername || !await this.shouldRefreshFromServer()) {
      return null;
    }

    try {
      const searchParam = filters?.searchQuery ? `&search=${encodeURIComponent(filters.searchQuery)}` : '';
      const url =
        `${environment.apiUrl}/api/v1/tontines/deliveries/list?page=${page}&size=${size}` +
        `&commercial=${encodeURIComponent(commercialUsername)}${searchParam}`;

      const response = await firstValueFrom(this.http.get<ApiResponse<any>>(url));
      const pageData = response.data;
      const deliveries = pageData?.content || [];

      const mappedDeliveries = deliveries.map((d: any) => ({
        id: String(d.id),
        reference: d.reference ?? null,
        authenticityCode: d.authenticityCode ?? null,
        plannedDeliveryDate: d.plannedDeliveryDate ?? null,
        tontineMemberId: String(d.tontineMemberId || d.tontineMember?.id || d.memberId),
        commercialUsername: d.commercialUsername || d.commercial || commercialUsername,
        requestDate: d.requestDate,
        deliveryDate: d.deliveryDate,
        totalAmount: d.totalAmount,
        status: resolvePulledTontineDeliveryStatus(d),
        isLocal: false,
        isSync: true,
        items: (d.items || []).map((i: any) => {
          const articleId = i.articleId || i.articles?.id || i.article?.id;
          return {
            id: String(i.id),
            tontineDeliveryId: String(d.id),
            articleId: articleId != null ? String(articleId) : null,
            quantity: i.quantity,
            unitPrice: i.unitPrice,
            totalPrice: i.totalPrice
          };
        })
      })).filter((d: any) => hasPersistableTontineDeliveryId(d.id)
        && !!d.tontineMemberId && d.tontineMemberId !== 'undefined');

      if (mappedDeliveries.length > 0) {
        await this.databaseService.saveTontineDeliveries(mappedDeliveries);
      }

      return this.tontineDeliveryRepositoryExtensions.findViewsByCommercialPaginated(
        commercialUsername,
        page,
        size,
        filters
      );
    } catch (error) {
      void this.log.log(`[OnlineListRefresh] tontine deliveries page ${page} failed: ${String(error)}`);
      return null;
    }
  }

  async refreshTontineStocksPage(
    sessionId: string,
    commercialUsername: string,
    page: number,
    size: number,
    filters?: TontineStockRepositoryFilters
  ): Promise<Page<any> | null> {
    if (!sessionId || !commercialUsername || !await this.shouldRefreshFromServer()) {
      return null;
    }

    try {
      const { rows } = await this.fetchTontineStocksPage(sessionId, commercialUsername, page, size);
      if (rows.length > 0) {
        await this.databaseService.saveTontineStocks(rows);
      }

      return this.tontineStockRepositoryExtensions.findAvailableStocksByCommercialPaginated(
        commercialUsername,
        sessionId,
        page,
        size,
        filters
      );
    } catch (error) {
      void this.log.log(`[OnlineListRefresh] tontine stocks page ${page} failed: ${String(error)}`);
      return null;
    }
  }

  /** Une page du stock tontine du serveur, déjà au format local ; `totalPages` vaut 1 si le serveur ne pagine pas. */
  private async fetchTontineStocksPage(
    sessionId: string,
    commercialUsername: string,
    page: number,
    size: number
  ): Promise<{ rows: any[]; totalPages: number }> {
    const url =
      `${environment.apiUrl}/api/v1/tontines/stock?page=${page}&size=${size}&sort=id,asc` +
      `&commercial=${encodeURIComponent(commercialUsername)}`;
    const response = await firstValueFrom(this.http.get<ApiResponse<any>>(url));
    const pageData = response.data;
    const stocks = Array.isArray(pageData?.content) ? pageData.content : (Array.isArray(pageData) ? pageData : []);
    return {
      rows: stocks.map((s: any) => this.mapServerTontineStock(s, commercialUsername, sessionId)),
      totalPages: Number(pageData?.page?.totalPages ?? pageData?.totalPages ?? 1) || 1
    };
  }

  private mapServerTontineStock(s: any, commercialUsername: string, sessionId: string): any {
    return {
      id: s.id?.toString() || String(s.id),
      commercial: s.commercial || commercialUsername,
      creditId: s.creditId?.toString(),
      articleId: s.articleId?.toString(),
      articleName: s.articleName,
      unitPrice: s.unitPrice || 0,
      totalQuantity: s.totalQuantity || 0,
      availableQuantity: s.availableQuantity || 0,
      distributedQuantity: s.distributedQuantity || 0,
      year: s.year,
      tontineSessionId: s.tontineSessionId?.toString() || sessionId
    };
  }

  /**
   * Recharge tout le stock tontine du commercial depuis le serveur (toutes les pages) quand le mode
   * hybride est actif et le serveur joignable. Sert aux parcours qui décident sur le stock (récapitulatif
   * et remise d'une livraison, ajout d'un article) : une base locale incomplète ne doit pas y bloquer un
   * commercial en ligne.
   *
   * @returns `true` seulement si toutes les pages ont été lues et enregistrées : le stock local est alors
   *          celui du serveur et une ligne absente vaut réellement 0. `false` : hors ligne, hybride
   *          désactivé ou échec, le stock local reste utilisé tel quel (jamais d'exception).
   */
  async refreshAllTontineStocks(sessionId: string, commercialUsername: string, pageSize = 500): Promise<boolean> {
    if (!sessionId || !commercialUsername || !await this.shouldRefreshFromServer()) {
      return false;
    }

    try {
      let page = 0;
      let totalPages = 1;
      do {
        const fetched = await this.fetchTontineStocksPage(sessionId, commercialUsername, page, pageSize);
        totalPages = fetched.totalPages;
        if (fetched.rows.length > 0) {
          await this.databaseService.saveTontineStocks(fetched.rows);
        }
        page++;
      } while (page < totalPages);
      return true;
    } catch (error) {
      void this.log.log(`[OnlineListRefresh] tontine stocks full refresh failed: ${String(error)}`);
      return false;
    }
  }

  async refreshCommercialStockPage(
    commercialUsername: string,
    page: number,
    size: number,
    filters?: { searchQuery?: string }
  ): Promise<Page<any> | null> {
    if (!commercialUsername || !await this.shouldRefreshFromServer()) {
      return null;
    }

    try {
      const url = `${environment.apiUrl}/api/commercial-stocks/available/${encodeURIComponent(commercialUsername)}`;
      const items = await firstValueFrom(this.http.get<CommercialStockItemDto[]>(url));

      await this.commercialStockRepository.reconcileServerStock(items, commercialUsername);

      if (items.length > 0) {
        const articles: Article[] = items.map(item => ({
          id: String(item.articleId),
          name: item.articleName || item.commercialName || '',
          commercialName: item.commercialName || item.articleName || '',
          marque: '',
          model: '',
          type: '',
          creditSalePrice: item.creditSalePrice || 0,
          sellingPrice: item.sellingPrice ?? item.creditSalePrice ?? 0,
          stockQuantity: 0
        }));
        await this.articleRepository.saveAll(articles);

        const totalStock = items.reduce(
          (sum, item) => sum + ((item.quantityRemaining || 0) * (item.creditSalePrice || 0)),
          0
        );
        await this.stockSnapshotRepository.upsertSnapshot(commercialUsername, totalStock);
      }

      const localPage = await this.commercialStockRepository.findAvailableArticlesPaginated(
        commercialUsername,
        page,
        size,
        filters
      );
      return { ...localPage, page, size };
    } catch (error) {
      void this.log.log(`[OnlineListRefresh] commercial stock page ${page} failed: ${String(error)}`);
      return null;
    }
  }

  /** Retient le stock magasin renvoyé par le serveur, avec l'heure de lecture. */
  private async storeWarehouseStocks(serverArticles: any[]): Promise<void> {
    const stocks = serverArticles
      .filter((a) => a && a.id !== undefined && a.id !== null && typeof a.stockQuantity === 'number')
      .map((a) => ({ id: String(a.id), quantity: a.stockQuantity as number }));
    try {
      await this.articleRepository.saveWarehouseStocks(stocks, new Date().toISOString());
    } catch (error) {
      void this.log.log(`[OnlineListRefresh] stock magasin non enregistré: ${String(error)}`);
    }
  }

  /**
   * Relit le stock magasin de tout le catalogue sur le serveur (hybride actif et serveur joignable).
   * @returns true si les valeurs viennent d'être rafraîchies.
   */
  async refreshWarehouseStocks(): Promise<boolean> {
    if (!await this.shouldRefreshFromServer()) {
      return false;
    }
    try {
      const url = `${environment.apiUrl}/api/v1/articles/enabled/all`;
      const response = await firstValueFrom(this.http.get<ApiResponse<any[]>>(url));
      await this.storeWarehouseStocks(Array.isArray(response.data) ? response.data : []);
      return true;
    } catch (error) {
      void this.log.log(`[OnlineListRefresh] stock magasin non rafraîchi: ${String(error)}`);
      return false;
    }
  }

  /**
   * Hybrid SWR for Catalogue: upsert enabled articles from server, reconcile
   * local ENABLED set so deleted/disabled server articles leave the Catalogue
   * (rows stay in SQLite as DISABLED for historical references).
   */
  async refreshArticlesCataloguePage(
    page: number,
    size: number,
    filters?: { searchQuery?: string }
  ): Promise<Page<Article> | null> {
    if (!await this.shouldRefreshFromServer()) {
      return null;
    }

    try {
      const searchQuery = (filters?.searchQuery || '').trim();
      let serverArticles: any[] = [];

      if (searchQuery) {
        const url = `${environment.apiUrl}/api/v1/articles/elasticsearch/enabled?page=${page}&size=${size}`;
        const response = await firstValueFrom(
          this.http.post<ApiResponse<{ content: any[]; totalElements?: number; totalPages?: number; number?: number }>>(
            url,
            { keyword: searchQuery }
          )
        );
        serverArticles = response.data?.content || [];
      } else if (page === 0) {
        const url = `${environment.apiUrl}/api/v1/articles/enabled/all`;
        const response = await firstValueFrom(this.http.get<ApiResponse<any[]>>(url));
        serverArticles = Array.isArray(response.data) ? response.data : [];
      } else {
        // commercialName est un libellé calculé (type, marque, modèle), pas une colonne.
        const url = `${environment.apiUrl}/api/v1/articles/enabled?page=${page}&size=${size}&sort=type,asc&sort=marque,asc&sort=model,asc`;
        const response = await firstValueFrom(
          this.http.get<ApiResponse<{ content: any[] }>>(url)
        );
        serverArticles = response.data?.content || [];
      }

      const existing = await this.articleRepository.findByIds(
        serverArticles.map((a) => String(a.id)).filter(Boolean)
      );
      const stockById = new Map(existing.map((a) => [String(a.id), a.stockQuantity ?? 0]));

      const mapped: Article[] = serverArticles
        .filter((a) => a && a.id !== undefined && a.id !== null)
        .map((a) => ({
          id: String(a.id),
          name: a.name || '',
          commercialName: a.commercialName || a.name || '',
          marque: a.marque || '',
          model: a.model || '',
          type: a.type || '',
          creditSalePrice: a.creditSalePrice ?? 0,
          sellingPrice: a.sellingPrice ?? a.creditSalePrice ?? 0,
          stockQuantity: stockById.get(String(a.id)) ?? 0,
          state: a.state || a.status || 'ENABLED',
          packagingType: a.packagingType ?? null,
          unitsPerPackage: a.unitsPerPackage ?? null,
          unitsPerHalfPackage: a.unitsPerHalfPackage ?? null,
          wholesaleSalePrice: a.wholesaleSalePrice ?? null,
          halfWholesaleSalePrice: a.halfWholesaleSalePrice ?? null,
          salePacks: Array.isArray(a.salePacks) ? a.salePacks : []
        }));

      if (mapped.length > 0) {
        await this.articleRepository.saveAll(mapped);
      }
      await this.storeWarehouseStocks(serverArticles);

      if (!searchQuery && page === 0) {
        await this.articleRepository.markMissingEnabledAsDisabled(mapped.map((a) => a.id));
      }

      return this.articleRepository.searchCatalogueArticles(page, size, filters);
    } catch (error) {
      void this.log.log(`[OnlineListRefresh] articles catalogue page ${page} failed: ${String(error)}`);
      return null;
    }
  }
}
