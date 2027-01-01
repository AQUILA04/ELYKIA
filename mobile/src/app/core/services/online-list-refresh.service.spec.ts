import { provideHttpClient, withInterceptorsFromDi } from '@angular/common/http';
import type { MockedObject } from "vitest";
import { TestBed } from '@angular/core/testing';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { OnlineListRefreshService } from './online-list-refresh.service';
import { ConnectivityService } from './connectivity.service';
import { HybridSyncPreferenceService } from './hybrid-sync-preference.service';
import { ClientRepository } from '../repositories/client.repository';
import { ClientRepositoryExtensions } from '../repositories/client.repository.extensions';
import { RecoveryRepository } from '../repositories/recovery.repository';
import { RecoveryRepositoryExtensions } from '../repositories/recovery.repository.extensions';
import { DistributionRepositoryExtensions } from '../repositories/distribution.repository.extensions';
import { DistributionRepository } from '../repositories/distribution.repository';
import { LocalityRepository } from '../repositories/locality.repository';
import { LocalityRepositoryExtensions } from '../repositories/locality.repository.extensions';
import { TontineMemberRepositoryExtensions } from '../repositories/tontine-member.repository.extensions';
import { TontineCollectionRepositoryExtensions } from '../repositories/tontine-collection.repository.extensions';
import { TontineDeliveryRepositoryExtensions } from '../repositories/tontine-delivery.repository.extensions';
import { TontineStockRepositoryExtensions } from '../repositories/tontine-stock.repository.extensions';
import { CommercialStockRepository } from '../repositories/commercial-stock.repository';
import { StockSnapshotRepository } from '../repositories/stock-snapshot.repository';
import { ArticleRepository } from '../repositories/article.repository';
import { DatabaseService } from './database.service';
import { LoggerService } from './logger.service';
import { environment } from '../../../environments/environment';

describe('OnlineListRefreshService', () => {
    let service: OnlineListRefreshService;
    let httpMock: HttpTestingController;
    let connectivityService: MockedObject<ConnectivityService>;
    let hybridSyncPreferenceService: MockedObject<HybridSyncPreferenceService>;
    let localityRepository: MockedObject<LocalityRepository>;
    let localityRepositoryExtensions: MockedObject<LocalityRepositoryExtensions>;
    let tontineMemberRepositoryExtensions: MockedObject<TontineMemberRepositoryExtensions>;
    let commercialStockRepository: MockedObject<CommercialStockRepository>;
    let stockSnapshotRepository: MockedObject<StockSnapshotRepository>;
    let articleRepository: MockedObject<ArticleRepository>;
    let databaseService: MockedObject<DatabaseService>;

    beforeEach(() => {
        connectivityService = {
            checkBackendReachable: vi.fn().mockName("ConnectivityService.checkBackendReachable")
        } as unknown as MockedObject<ConnectivityService>;
        hybridSyncPreferenceService = {
            isHybridSyncEnabled: vi.fn().mockName("HybridSyncPreferenceService.isHybridSyncEnabled")
        } as unknown as MockedObject<HybridSyncPreferenceService>;
        localityRepository = {
            saveAll: vi.fn().mockName("LocalityRepository.saveAll")
        } as unknown as MockedObject<LocalityRepository>;
        localityRepositoryExtensions = {
            findAllPaginated: vi.fn().mockName("LocalityRepositoryExtensions.findAllPaginated")
        } as unknown as MockedObject<LocalityRepositoryExtensions>;
        tontineMemberRepositoryExtensions = {
            findBySessionAndCommercialPaginated: vi.fn().mockName("TontineMemberRepositoryExtensions.findBySessionAndCommercialPaginated")
        } as unknown as MockedObject<TontineMemberRepositoryExtensions>;
        commercialStockRepository = {
            reconcileServerStock: vi.fn().mockName("CommercialStockRepository.reconcileServerStock"),
            saveWithCommercialUsername: vi.fn().mockName("CommercialStockRepository.saveWithCommercialUsername"),
            findAvailableArticlesPaginated: vi.fn().mockName("CommercialStockRepository.findAvailableArticlesPaginated")
        } as unknown as MockedObject<CommercialStockRepository>;
        stockSnapshotRepository = {
            upsertSnapshot: vi.fn().mockName("StockSnapshotRepository.upsertSnapshot")
        } as unknown as MockedObject<StockSnapshotRepository>;
        articleRepository = {
            saveAll: vi.fn().mockName("ArticleRepository.saveAll"),
            saveWarehouseStocks: vi.fn().mockName("ArticleRepository.saveWarehouseStocks"),
            findByIds: vi.fn().mockName("ArticleRepository.findByIds"),
            searchCatalogueArticles: vi.fn().mockName("ArticleRepository.searchCatalogueArticles"),
            markMissingEnabledAsDisabled: vi.fn().mockName("ArticleRepository.markMissingEnabledAsDisabled")
        } as unknown as MockedObject<ArticleRepository>;
        databaseService = {
            getUnsyncedCollectionsTotals: vi.fn().mockName("DatabaseService.getUnsyncedCollectionsTotals"),
            getUnsyncedLocalCollectionIds: vi.fn().mockName("DatabaseService.getUnsyncedLocalCollectionIds"),
            saveTontineMembers: vi.fn().mockName("DatabaseService.saveTontineMembers"),
            saveTontineDeliveries: vi.fn().mockName("DatabaseService.saveTontineDeliveries"),
            saveTontineCollections: vi.fn().mockName("DatabaseService.saveTontineCollections"),
            saveTontineStocks: vi.fn().mockName("DatabaseService.saveTontineStocks")
        } as unknown as MockedObject<DatabaseService>;
        databaseService.getUnsyncedCollectionsTotals.mockResolvedValue([]);
        databaseService.getUnsyncedLocalCollectionIds.mockResolvedValue([]);
        databaseService.saveTontineMembers.mockResolvedValue(undefined);
        databaseService.saveTontineDeliveries.mockResolvedValue(undefined);
        articleRepository.findByIds.mockResolvedValue([]);
        articleRepository.saveAll.mockResolvedValue(undefined);
        articleRepository.saveWarehouseStocks.mockResolvedValue(undefined);
        articleRepository.markMissingEnabledAsDisabled.mockResolvedValue(undefined);
        articleRepository.searchCatalogueArticles.mockResolvedValue({
            content: [],
            totalElements: 0,
            totalPages: 0,
            page: 0,
            size: 20
        });

        TestBed.configureTestingModule({
            imports: [],
            providers: [
        provideHttpClient(withInterceptorsFromDi()),
        provideHttpClientTesting(),
                OnlineListRefreshService,
                { provide: ConnectivityService, useValue: connectivityService },
                { provide: HybridSyncPreferenceService, useValue: hybridSyncPreferenceService },
                { provide: ClientRepository, useValue: {} },
                { provide: ClientRepositoryExtensions, useValue: {} },
                { provide: RecoveryRepository, useValue: {} },
                { provide: RecoveryRepositoryExtensions, useValue: {} },
                {
                    provide: DistributionRepository,
                    useValue: {
                        reconcileIncomingServerDistributions: vi.fn().mockResolvedValue(0),
                        healSyncedLocalDuplicates: vi.fn().mockResolvedValue(0)
                    }
                },
                { provide: DistributionRepositoryExtensions, useValue: {} },
                { provide: LocalityRepository, useValue: localityRepository },
                { provide: LocalityRepositoryExtensions, useValue: localityRepositoryExtensions },
                { provide: TontineMemberRepositoryExtensions, useValue: tontineMemberRepositoryExtensions },
                { provide: TontineCollectionRepositoryExtensions, useValue: {} },
                { provide: TontineDeliveryRepositoryExtensions, useValue: {} },
                { provide: TontineStockRepositoryExtensions, useValue: {} },
                { provide: CommercialStockRepository, useValue: commercialStockRepository },
                { provide: StockSnapshotRepository, useValue: stockSnapshotRepository },
                { provide: ArticleRepository, useValue: articleRepository },
                { provide: DatabaseService, useValue: databaseService },
                { provide: LoggerService, useValue: { log: vi.fn() } }
            ]
        });

        service = TestBed.inject(OnlineListRefreshService);
        httpMock = TestBed.inject(HttpTestingController);
    });

    afterEach(() => {
        httpMock.verify();
    });

    it('returns null when hybrid sync is disabled', async () => {
        hybridSyncPreferenceService.isHybridSyncEnabled.mockResolvedValue(false);

        await expect(service.refreshLocalitiesPage(0, 20)).resolves.toEqual(null);
    });

    it('returns null when backend is unreachable', async () => {
        hybridSyncPreferenceService.isHybridSyncEnabled.mockResolvedValue(true);
        connectivityService.checkBackendReachable.mockResolvedValue(false);

        await expect(service.refreshLocalitiesPage(0, 20)).resolves.toEqual(null);
    });

    it('ne recharge plus les listes tenues par le moteur de synchro, même en ligne', async () => {
        const refreshes = [
            service.refreshClientsPage('com1', 0, 20),
            service.refreshRecoveriesPage('com1', 0, 20),
            service.refreshDistributionsPage('com1', 0, 20),
            service.refreshLocalitiesPage(0, 20),
            service.refreshTontineMembersPage('session-1', 'com1', 0, 20),
            service.refreshTontineCollectionsPage('com1', 0, 20),
            service.refreshTontineDeliveriesPage('com1', 0, 20),
            service.refreshCommercialStockPage('com1', 0, 20),
            service.refreshArticlesCataloguePage(0, 20)
        ];

        await expect(Promise.all(refreshes)).resolves.toEqual(refreshes.map(() => null));
        // afterEach vérifie qu’aucun appel serveur n’est parti.
    });
});
