import { Injectable, Optional } from '@angular/core';
import { HttpClient, HttpHeaders } from '@angular/common/http';
import { Observable, from, throwError, EMPTY, forkJoin } from 'rxjs';
import { switchMap, map, catchError, tap, expand, reduce, take } from 'rxjs/operators';
import { Store } from '@ngrx/store';
import { selectToken } from '../../../store/auth/auth.selectors';
import { environment } from 'src/environments/environment';
import { DatabaseService } from '../database.service';
import { LoggerService } from '../logger.service';
import { TontineDeliveryItemsHydrator } from './tontine-delivery-items-hydrator.service';
import { mapApiCollectionToLocal, mapApiMemberToLocal, shouldSkipPulledCollection } from '../tontine-allocation.mapper';
import { hasPersistableTontineDeliveryId, memberIdsWithoutOpenServerDelivery, resolvePulledTontineDeliveryStatus } from '../../utils/tontine-delivery-status.util';
import {
  ISequentialSyncManager,
  SyncOptions,
  MembersSyncResult,
  CollectionsSyncResult,
  StocksSyncResult,
  SyncError,
  SyncErrorType,
  SyncContext
} from '../../models/tontine-sync.models';

/**
 * Gestionnaire de synchronisation séquentielle
 * 
 * Responsabilité: Gérer la synchronisation séquentielle des données paginées
 * - Traite chaque page séquentiellement (une à la fois)
 * - Gère la pagination correctement et s'arrête à la dernière page
 * - Implémente le batching pour optimiser les performances
 * - Empêche les synchronisations concurrentes via un système de verrous
 */
@Injectable({
  providedIn: 'root'
})
export class SequentialSyncManager implements ISequentialSyncManager {
  private apiUrl = environment.apiUrl + '/api/v1';
  
  // Verrous pour empêcher les synchronisations concurrentes
  private membersSyncLock = false;
  private collectionsSyncLock = false;
  private stocksSyncLock = false;

  constructor(
    private http: HttpClient,
    private dbService: DatabaseService,
    private log: LoggerService,
    private store: Store,
    @Optional() private itemsHydrator?: TontineDeliveryItemsHydrator
  ) {}

  /**
   * Obtient les headers HTTP avec le token d'authentification
   */
  private getHeaders(): Observable<HttpHeaders> {
    return this.store.select(selectToken).pipe(
      take(1),
      map(token => {
        let headers = new HttpHeaders();
        if (token) {
          headers = headers.set('Authorization', `Bearer ${token}`);
        }
        return headers;
      })
    );
  }

  /**
   * Crée un contexte d'erreur pour le logging
   */
  private createErrorContext(
    sessionId: string,
    commercialUsername: string,
    currentStep: string,
    currentPage?: number
  ): SyncContext {
    return {
      sessionId,
      commercialUsername,
      currentStep,
      currentPage,
      timestamp: new Date()
    };
  }

  /**
   * Crée une erreur de synchronisation
   */
  private createSyncError(
    type: SyncErrorType,
    message: string,
    context: SyncContext,
    retryable: boolean = false
  ): SyncError {
    return {
      type,
      message,
      context,
      timestamp: new Date(),
      retryable
    };
  }

  /**
   * Rapatrie les articles des commandes non livrées dont la liste serveur n'a pas fourni les lignes.
   * Jamais bloquant : une erreur réseau laisse la commande telle quelle (réessayée à l'ouverture de la fiche).
   */
  private async hydrateMissingItems(deliveries: any[]): Promise<void> {
    if (!this.itemsHydrator) {
      return;
    }
    const missing = deliveries.filter(d =>
      (d.items == null || d.items.length === 0)
      && String(d.status || '').toUpperCase() !== 'DELIVERED');
    for (const d of missing) {
      await this.itemsHydrator.hydrate(String(d.id), String(d.tontineMemberId));
    }
  }

  /**
   * Synchronise les membres de manière séquentielle
   * 
   * Exigences: 2.1, 2.2, 2.3, 5.3
   * - Traite chaque page séquentiellement
   * - Attend la complétion de chaque page avant de traiter la suivante
   * - S'arrête à la dernière page
   * - Utilise le batching pour les performances
   */
  syncMembers(sessionId: string, options: SyncOptions): Observable<MembersSyncResult> {
    // Exigence 2.4: Empêcher les synchronisations concurrentes
    if (this.membersSyncLock) {
      const error = this.createSyncError(
        SyncErrorType.VALIDATION,
        'Une synchronisation des membres est déjà en cours',
        this.createErrorContext(sessionId, options.commercialUsername, 'syncMembers'),
        false
      );
      
      return throwError(() => error);
    }

    this.membersSyncLock = true;
    this.log.log(`SequentialSyncManager: Starting members sync for session ${sessionId}`);

    const result: MembersSyncResult = {
      sessionId,
      totalPages: 0,
      processedPages: 0,
      totalItems: 0,
      savedItems: 0,
      errors: []
    };

    // IDs des membres reçus du serveur, pour purger ensuite les membres obsolètes
    const receivedMemberIds = new Set<string>();

    // Récupérer les totaux non synchronisés pour ajustement
    return from(this.dbService.getUnsyncedCollectionsTotals()).pipe(
      switchMap(unsyncedTotals => {
        const unsyncedMap = new Map<string, number>();
        unsyncedTotals.forEach(t => unsyncedMap.set(String(t.tontineMemberId), t.total));

        // Traitement séquentiel des pages avec expand
        return this.getHeaders().pipe(
          switchMap(headers => {
            // Fonction récursive pour traiter les pages séquentiellement
            const fetchPage = (page: number): Observable<any> => {
              const context = this.createErrorContext(
                sessionId,
                options.commercialUsername,
                'fetchMembers',
                page
              );

              return this.http.get<any>(
                `${this.apiUrl}/tontines/members?page=${page}&size=${options.batchSize}&sort=id,asc`,
                { headers }
              ).pipe(
                catchError(error => {
                  const syncError = this.createSyncError(
                    SyncErrorType.NETWORK,
                    `Erreur réseau lors de la récupération de la page ${page}: ${error.message}`,
                    context,
                    true
                  );
                  result.errors.push(syncError);
                  this.log.log(`SequentialSyncManager: Network error on page ${page}: ${error.message}`);
                  return throwError(() => syncError);
                }),
                switchMap(response => {
                  const pageData = response.data;
                  const members = pageData.content || [];
                  const currentPage = pageData.page.number || 0;
                  const totalPages = pageData.page.totalPages || 1;
                  const totalElements = pageData.page.totalElements || 0;

                  // Mise à jour des métadonnées du résultat
                  if (result.totalPages === 0) {
                    result.totalPages = totalPages;
                    result.totalItems = totalElements;
                  }

                  this.log.log(
                    `SequentialSyncManager: Processing members page ${currentPage + 1}/${totalPages} - ${members.length} members`
                  );

                  if (members.length === 0) {
                    return EMPTY;
                  }

                  members.forEach((m: any) => receivedMemberIds.add(String(m.id)));

                  // Mapper les membres avec ajustement des totaux
                  const mappedMembers = members.map((m: any) => {
                    const memberIdStr = String(m.id);
                    const localUnsynced = unsyncedMap.get(memberIdStr) || 0;
                    return mapApiMemberToLocal(m, sessionId, options.commercialUsername, localUnsynced);
                  });

                  // Mapper les deliveries
                  const deliveries: any[] = [];
                  members.forEach((m: any) => {
                    if (hasPersistableTontineDeliveryId(m.delivery?.id)) {
                      deliveries.push({
                        id: m.delivery.id,
                        reference: m.delivery.reference ?? null,
                        authenticityCode: m.delivery.authenticityCode ?? null,
                        plannedDeliveryDate: m.delivery.plannedDeliveryDate ?? null,
                        tontineMemberId: m.id,
                        commercialUsername: options.commercialUsername,
                        requestDate: m.delivery.requestDate,
                        deliveryDate: m.delivery.deliveryDate,
                        totalAmount: m.delivery.totalAmount,
                        status: resolvePulledTontineDeliveryStatus(m.delivery, m.deliveryStatus),
                        isLocal: false,
                        isSync: true,
                        items: m.delivery.items ? m.delivery.items.map((i: any) => {
                          const articleId = i.articleId || i.articles?.id || i.article?.id;
                          return {
                            id: i.id,
                            tontineDeliveryId: m.delivery.id,
                            articleId: articleId,
                            quantity: i.quantity,
                            unitPrice: i.unitPrice,
                            totalPrice: i.totalPrice
                          };
                        }) : []
                      });
                    }
                  });

                  // Sauvegarder les membres et deliveries
                  return from(this.dbService.saveTontineMembers(mappedMembers)).pipe(
                    switchMap(() => from(this.dbService.cancelSyncedDeliveriesForMembers(
                      memberIdsWithoutOpenServerDelivery(members)))),
                    switchMap(() => {
                      if (deliveries.length > 0) {
                        return from(this.dbService.saveTontineDeliveries(deliveries));
                      }
                      return from(Promise.resolve());
                    }),
                    // Filet de sécurité : si le serveur n'a pas renvoyé les articles d'une commande à traiter,
                    // on les rapatrie maintenant pour qu'ils soient disponibles hors ligne.
                    switchMap(() => from(this.hydrateMissingItems(deliveries))),
                    map(() => {
                      result.processedPages++;
                      result.savedItems += mappedMembers.length;
                      
                      this.log.log(
                        `SequentialSyncManager: Saved page ${currentPage + 1}/${totalPages} - ${mappedMembers.length} members, ${deliveries.length} deliveries`
                      );

                      // Exigence 2.3: S'arrêter à la dernière page
                      return {
                        currentPage,
                        totalPages,
                        hasMore: currentPage < totalPages - 1
                      };
                    }),
                    catchError(error => {
                      const syncError = this.createSyncError(
                        SyncErrorType.DATABASE,
                        `Erreur de base de données lors de la sauvegarde de la page ${page}: ${error.message}`,
                        context,
                        false
                      );
                      result.errors.push(syncError);
                      this.log.log(`SequentialSyncManager: Database error on page ${page}: ${error.message}`);
                      return throwError(() => syncError);
                    })
                  );
                })
              );
            };

            // Exigence 2.1 et 2.2: Traitement séquentiel avec expand
            // expand traite chaque page séquentiellement et attend la complétion
            return fetchPage(0).pipe(
              expand(pageInfo => 
                pageInfo.hasMore ? fetchPage(pageInfo.currentPage + 1) : EMPTY
              ),
              reduce(() => result, result),
              // Purge des membres obsolètes : seulement si la liste serveur est complète.
              switchMap(async () => {
                if (result.errors.length === 0 && result.totalItems > 0 && receivedMemberIds.size === result.totalItems) {
                  try {
                    const purged = await this.dbService.purgeStaleSyncedTontineMembers(
                      sessionId, options.commercialUsername, Array.from(receivedMemberIds)
                    );
                    if (purged > 0) {
                      await this.log.log(`SequentialSyncManager: ${purged} membre(s) obsolète(s) supprimé(s) (absents du serveur)`);
                    }
                  } catch (purgeError: any) {
                    await this.log.log(`SequentialSyncManager: Purge des membres obsolètes ignorée: ${purgeError?.message ?? purgeError}`);
                  }
                }
                return result;
              })
            );
          })
        );
      }),
      tap(() => {
        this.membersSyncLock = false;
        this.log.log(
          `SequentialSyncManager: Members sync completed - ${result.savedItems}/${result.totalItems} items saved, ${result.errors.length} errors`
        );
      }),
      catchError(error => {
        this.membersSyncLock = false;
        this.log.log(`SequentialSyncManager: Members sync failed: ${error.message}`);
        return throwError(() => error);
      })
    );
  }

  /**
   * Synchronise les collections de manière séquentielle
   * 
   * Exigences: 2.1, 2.2, 2.3, 5.3
   */
  syncCollections(options: SyncOptions): Observable<CollectionsSyncResult> {
    // Exigence 2.4: Empêcher les synchronisations concurrentes
    if (this.collectionsSyncLock) {
      const error = this.createSyncError(
        SyncErrorType.VALIDATION,
        'Une synchronisation des collections est déjà en cours',
        this.createErrorContext('', options.commercialUsername, 'syncCollections'),
        false
      );
      
      return throwError(() => error);
    }

    this.collectionsSyncLock = true;
    this.log.log('SequentialSyncManager: Starting collections sync');

    const result: CollectionsSyncResult = {
      totalPages: 0,
      processedPages: 0,
      totalItems: 0,
      savedItems: 0,
      membersProcessed: 0,
      errors: []
    };

    // Collectes synchronisées avant le téléchargement : celles que le serveur ne renvoie plus seront retirées.
    const syncedBefore = this.snapshotSyncedCollectionIds(options.commercialUsername);
    const receivedCollectionIds = new Set<string>();

    return this.getHeaders().pipe(
      switchMap(headers => {
        // Fonction récursive pour traiter les pages séquentiellement
        const fetchPage = (page: number): Observable<any> => {
          const context = this.createErrorContext(
            '',
            options.commercialUsername,
            'fetchCollections',
            page
          );

          return forkJoin({
            response: this.http.get<any>(
              `${this.apiUrl}/tontines/collections?page=${page}&size=${options.batchSize}&sort=id,asc`,
              { headers }
            ),
            unsyncedIds: from(this.dbService.getUnsyncedLocalCollectionIds())
          }).pipe(
            catchError(error => {
              const syncError = this.createSyncError(
                SyncErrorType.NETWORK,
                `Erreur réseau lors de la récupération de la page ${page}: ${error.message}`,
                context,
                true
              );
              result.errors.push(syncError);
              this.log.log(`SequentialSyncManager: Network error on collections page ${page}: ${error.message}`);
              return throwError(() => syncError);
            }),
            switchMap(({ response, unsyncedIds }) => {
              const pageData = response.data;
              const collections = pageData.content || [];
              const currentPage = pageData.page.number || 0;
              const totalPages = pageData.page.totalPages || 1;
              const totalElements = pageData.page.totalElements || 0;

              if (result.totalPages === 0) {
                result.totalPages = totalPages;
                result.totalItems = totalElements;
              }

              this.log.log(
                `SequentialSyncManager: Processing collections page ${currentPage + 1}/${totalPages} - ${collections.length} collections`
              );

              if (collections.length === 0) {
                return EMPTY;
              }
              for (const c of collections) {
                if (c?.id != null) {
                  receivedCollectionIds.add(String(c.id));
                }
              }

              const unsyncedSet = new Set(unsyncedIds || []);
              const mappedCollections = collections
                .filter((c: any) => !shouldSkipPulledCollection(c, unsyncedSet))
                .map((c: any) => mapApiCollectionToLocal(c, options.commercialUsername));

              if (mappedCollections.length === 0) {
                result.processedPages++;
                return from(Promise.resolve({
                  currentPage,
                  totalPages,
                  hasMore: currentPage < totalPages - 1
                }));
              }

              return from(this.dbService.saveTontineCollections(mappedCollections)).pipe(
                map(() => {
                  result.processedPages++;
                  result.savedItems += mappedCollections.length;
                  this.log.log(
                    `SequentialSyncManager: Saved collections page ${currentPage + 1}/${totalPages} - ${mappedCollections.length} collections`
                  );
                  return {
                    currentPage,
                    totalPages,
                    hasMore: currentPage < totalPages - 1
                  };
                }),
                catchError(error => {
                  const syncError = this.createSyncError(
                    SyncErrorType.DATABASE,
                    `Erreur de base de données lors de la sauvegarde de la page ${page}: ${error.message}`,
                    context,
                    false
                  );
                  result.errors.push(syncError);
                  this.log.log(`SequentialSyncManager: Database error on collections page ${page}: ${error.message}`);
                  return throwError(() => syncError);
                })
              );
            })
          );
        };

        return fetchPage(0).pipe(
          expand(pageInfo =>
            pageInfo.hasMore ? fetchPage(pageInfo.currentPage + 1) : EMPTY
          ),
          reduce(() => result, result),
          // Collectes annulées côté serveur (écart de carnet accepté...) : seulement si la liste est complète.
          switchMap(async () => {
            await this.purgeCancelledCollections(result, receivedCollectionIds, await syncedBefore);
            return result;
          })
        );
      }),
      tap(() => {
        this.collectionsSyncLock = false;
        this.log.log(
          `SequentialSyncManager: Collections sync completed - ${result.savedItems}/${result.totalItems} items saved, ${result.errors.length} errors`
        );
      }),
      catchError(error => {
        this.collectionsSyncLock = false;
        this.log.log(`SequentialSyncManager: Collections sync failed: ${error.message}`);
        return throwError(() => error);
      })
    );
  }

  private async snapshotSyncedCollectionIds(commercialUsername: string): Promise<string[]> {
    try {
      return await this.dbService.getSyncedTontineCollectionIds(commercialUsername, new Date().getFullYear());
    } catch (error: any) {
      await this.log.log(`SequentialSyncManager: Liste des collectes synchronisées indisponible: ${error?.message ?? error}`);
      return [];
    }
  }

  /**
   * Retire du téléphone les collectes synchronisées que le serveur ne renvoie plus : sans cela,
   * le solde recalculé hors ligne les compte encore (solde de commande tontine gonflé).
   */
  private async purgeCancelledCollections(
    result: CollectionsSyncResult,
    receivedIds: Set<string>,
    syncedBefore: string[]
  ): Promise<void> {
    if (result.errors.length > 0 || result.totalItems <= 0 || receivedIds.size !== result.totalItems) {
      return;
    }
    const cancelled = syncedBefore.filter(id => !receivedIds.has(id));
    if (cancelled.length === 0) {
      return;
    }
    try {
      const deleted = await this.dbService.deleteSyncedTontineCollections(cancelled);
      if (deleted > 0) {
        await this.log.log(`SequentialSyncManager: ${deleted} collecte(s) annulée(s) côté serveur retirée(s) du téléphone`);
      }
    } catch (error: any) {
      await this.log.log(`SequentialSyncManager: Purge des collectes annulées ignorée: ${error?.message ?? error}`);
    }
  }

  /**
   * Synchronise les stocks de manière séquentielle
   * 
   * Exigences: 2.1, 2.2, 2.3, 5.3
   */
  syncStocks(sessionId: string, options: SyncOptions): Observable<StocksSyncResult> {
    // Exigence 2.4: Empêcher les synchronisations concurrentes
    if (this.stocksSyncLock) {
      const error = this.createSyncError(
        SyncErrorType.VALIDATION,
        'Une synchronisation des stocks est déjà en cours',
        this.createErrorContext(sessionId, options.commercialUsername, 'syncStocks'),
        false
      );
      
      return throwError(() => error);
    }

    this.stocksSyncLock = true;
    this.log.log(`SequentialSyncManager: Starting stocks sync for session ${sessionId}`);

    const result: StocksSyncResult = {
      sessionId,
      totalPages: 0,
      processedPages: 0,
      totalItems: 0,
      savedItems: 0,
      errors: []
    };

    // Le serveur pagine (défaut Spring : 20 lignes). L'ancien appel sans page/size ne lisait que la
    // 1re page : stock local 20 lignes pour 75 au serveur. On parcourt donc toutes les pages, une à la
    // fois, avec un tri stable (id) pour qu'aucune ligne ne soit sautée ni lue deux fois.
    const pageSize = options.batchSize > 0 ? options.batchSize : 500;
    const receivedStockIds = new Set<string>();

    return this.getHeaders().pipe(
      switchMap(headers => {
        const fetchPage = (page: number): Observable<{ currentPage: number; hasMore: boolean }> => {
          const context = this.createErrorContext(
            sessionId,
            options.commercialUsername,
            'fetchStocks',
            page
          );

          return this.http.get<any>(
            `${this.apiUrl}/tontines/stock?page=${page}&size=${pageSize}&sort=id,asc` +
            `&commercial=${encodeURIComponent(options.commercialUsername)}`,
            { headers }
          ).pipe(
            catchError(error => {
              const syncError = this.createSyncError(
                SyncErrorType.NETWORK,
                `Erreur réseau lors de la récupération des stocks (page ${page}): ${error.message}`,
                context,
                true
              );
              result.errors.push(syncError);
              void this.log.log(`SequentialSyncManager: Network error on stocks page ${page}: ${error.message}`);
              return throwError(() => syncError);
            }),
            switchMap(response => {
              const pageData = response?.data;
              const stocks = Array.isArray(pageData?.content)
                ? pageData.content
                : (Array.isArray(pageData) ? pageData : []);
              // Réponse non paginée (ancien serveur) : une seule page.
              const pageMeta = pageData?.page ?? {
                number: pageData?.number,
                totalPages: pageData?.totalPages,
                totalElements: pageData?.totalElements
              };
              const currentPage = Number(pageMeta?.number ?? page) || 0;
              const totalPages = Number(pageMeta?.totalPages ?? 1) || 1;
              const totalElements = Number(pageMeta?.totalElements ?? stocks.length) || 0;

              if (result.totalPages === 0) {
                result.totalPages = totalPages;
                result.totalItems = totalElements;
              }

              void this.log.log(
                `SequentialSyncManager: Processing stocks page ${currentPage + 1}/${totalPages} - ${stocks.length} stocks`
              );

              if (stocks.length === 0) {
                result.processedPages++;
                return from([{ currentPage, hasMore: false }]);
              }

              const mappedStocks = stocks.map((s: any) => ({
                id: s.id?.toString() || this.generateUuid(),
                commercial: s.commercial || options.commercialUsername,
                creditId: s.creditId?.toString(),
                articleId: s.articleId?.toString(),
                articleName: s.articleName,
                unitPrice: s.unitPrice || 0,
                totalQuantity: s.totalQuantity || 0,
                availableQuantity: s.availableQuantity || 0,
                distributedQuantity: s.distributedQuantity || 0,
                year: s.year,
                tontineSessionId: s.tontineSessionId?.toString() || sessionId
              }));
              mappedStocks.forEach((s: any) => receivedStockIds.add(String(s.id)));

              return from(this.dbService.saveTontineStocks(mappedStocks)).pipe(
                map(() => {
                  result.processedPages++;
                  result.savedItems += mappedStocks.length;
                  void this.log.log(
                    `SequentialSyncManager: Saved stocks page ${currentPage + 1}/${totalPages} - ${mappedStocks.length} stocks`
                  );
                  return { currentPage, hasMore: currentPage < totalPages - 1 };
                }),
                catchError(error => {
                  const syncError = this.createSyncError(
                    SyncErrorType.DATABASE,
                    `Erreur de base de données lors de la sauvegarde des stocks (page ${page}): ${error.message}`,
                    context,
                    false
                  );
                  result.errors.push(syncError);
                  void this.log.log(`SequentialSyncManager: Database error on stocks page ${page}: ${error.message}`);
                  return throwError(() => syncError);
                })
              );
            })
          );
        };

        return fetchPage(0).pipe(
          expand(pageInfo => pageInfo.hasMore ? fetchPage(pageInfo.currentPage + 1) : EMPTY),
          reduce(() => result, result),
          map(() => {
            if (result.totalItems > 0 && receivedStockIds.size !== result.totalItems) {
              void this.log.log(
                `SequentialSyncManager: Stocks incomplets - ${receivedStockIds.size} lignes distinctes reçues pour ${result.totalItems} annoncées`
              );
            }
            return result;
          })
        );
      }),
      tap(() => {
        this.stocksSyncLock = false;
        void this.log.log(
          `SequentialSyncManager: Stocks sync completed - ${result.savedItems}/${result.totalItems} items saved, ${result.errors.length} errors`
        );
      }),
      catchError(error => {
        this.stocksSyncLock = false;
        void this.log.log(`SequentialSyncManager: Stocks sync failed: ${error.message}`);
        return throwError(() => error);
      })
    );
  }

  /**
   * Génère un UUID v4
   */
  private generateUuid(): string {
    return 'xxxxxxxx-xxxx-4xxx-yxxx-xxxxxxxxxxxx'.replace(/[xy]/g, function (c) {
      const r = Math.random() * 16 | 0;
      const v = c === 'x' ? r : (r & 0x3 | 0x8);
      return v.toString(16);
    });
  }
}
