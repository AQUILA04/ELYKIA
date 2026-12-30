package com.optimize.elykia.mobilesync.application;

import java.time.LocalDate;
import com.optimize.common.entities.exception.CustomValidationException;
import com.optimize.elykia.inventory.domain.SalePackMode;
import com.optimize.elykia.tontine.web.dto.CreateDeliveryDto;
import com.optimize.elykia.tontine.web.dto.TontineCollectionDto;
import com.optimize.elykia.client.dto.ClientInfoUpdateDto;
import com.optimize.elykia.client.dto.ClientRespDto;
import com.optimize.elykia.client.entity.Client;
import com.optimize.elykia.client.repository.ClientRepository;
import com.optimize.elykia.client.service.AccountService;
import com.optimize.elykia.client.service.ClientRenewalService;
import com.optimize.elykia.client.service.ClientService;
import com.optimize.elykia.mobilesync.domain.SyncEntityType;
import com.optimize.elykia.mobilesync.infrastructure.MobileSyncEventRepository;
import com.optimize.elykia.mobilesync.infrastructure.MobileSyncEventRepository.MutationReceiptRow;
import com.optimize.elykia.mobilesync.infrastructure.SyncUidResolver;
import com.optimize.elykia.mobilesync.web.dto.MobileSyncDtos.MutationItem;
import com.optimize.elykia.mobilesync.web.dto.MobileSyncDtos.PushRequest;
import com.optimize.elykia.mobilesync.web.dto.MobileSyncDtos.PushResponse;
import com.optimize.elykia.mobilesync.web.dto.MobileSyncDtos.SyncRecord;
import com.optimize.elykia.organization.application.LocalityService;
import com.optimize.elykia.organization.domain.Locality;
import com.optimize.elykia.sale.api.CreditRecoveryUseCase;
import com.optimize.elykia.sale.api.RecordRecoveryCommand;
import com.optimize.elykia.sale.api.SaleSyncFailureRecorder;
import com.optimize.elykia.sale.application.ClientReliquatService;
import com.optimize.elykia.sale.application.CreditSaleService;
import com.optimize.elykia.sale.application.OrderService;
import com.optimize.elykia.sale.domain.ClientReliquat;
import com.optimize.elykia.sale.domain.CreditTimeline;
import com.optimize.elykia.sale.web.dto.CreditRespDto;
import com.optimize.elykia.sale.web.dto.DistributeArticleDto;
import com.optimize.elykia.tontine.application.TontineDeliveryService;
import com.optimize.elykia.tontine.application.TontineService;
import com.optimize.elykia.tontine.application.TontineSocietyShareAdjustmentService;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.SimpleTransactionStatus;
import tools.jackson.databind.ObjectMapper;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class MobileSyncPushServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-27T08:00:00Z");
    private static final Clock FIXED_CLOCK = Clock.fixed(NOW, ZoneOffset.UTC);

    @Mock private PlatformTransactionManager txManager;
    @Mock private EntityManager entityManager;
    @Mock private JdbcClient jdbc;
    @Mock private SyncUidResolver uidResolver;
    @Mock private MobileSyncEventRepository eventRepository;
    @Mock private MobileSyncHydratorService hydratorService;

    @Mock private LocalityService localityService;
    @Mock private ClientService clientService;
    @Mock private ClientRenewalService clientRenewalService;
    @Mock private ClientRepository clientRepository;
    @Mock private AccountService accountService;
    @Mock private CreditSaleService creditSaleService;
    @Mock private CreditRecoveryUseCase creditRecoveryUseCase;
    @Mock private OrderService orderService;
    @Mock private ClientReliquatService clientReliquatService;
    @Mock private TontineService tontineService;
    @Mock private TontineDeliveryService tontineDeliveryService;
    @Mock private TontineSocietyShareAdjustmentService societyShareAdjustmentService;

    @Mock private SaleSyncFailureRecorder saleSyncFailures;

    private MobileSyncPushService pushService;

    @BeforeEach
    void setUp() {
        when(txManager.getTransaction(any())).thenAnswer(inv -> new SimpleTransactionStatus());
        when(eventRepository.getSafeLatestCursor()).thenReturn(99L);

        pushService = new MobileSyncPushService(
                txManager,
                entityManager,
                jdbc,
                new ObjectMapper(),
                FIXED_CLOCK,
                uidResolver,
                eventRepository,
                hydratorService,
                localityService,
                clientService,
                clientRenewalService,
                clientRepository,
                accountService,
                creditSaleService,
                creditRecoveryUseCase,
                orderService,
                clientReliquatService,
                tontineService,
                tontineDeliveryService,
                societyShareAdjustmentService,
                null,
                null,
                saleSyncFailures
        );
    }

    @Test
    void replayOfSameMutationIdReturnsExistingReceiptWithoutCallingDomainService() {
        UUID mutationId = UUID.randomUUID();
        UUID clientUid = UUID.randomUUID();
        SyncRecord canonical = new SyncRecord("CLIENT", clientUid, 501L, 42L, Map.of("id", clientUid.toString()));

        when(eventRepository.findReceipt(mutationId)).thenReturn(Optional.of(
                new MutationReceiptRow(
                        mutationId, "comm1", "CLIENT", clientUid, "501",
                        "APPLIED", null, null, null, 42L
                )
        ));
        when(hydratorService.hydrateSingle(SyncEntityType.CLIENT, clientUid, 42L, "comm1", 1L))
                .thenReturn(canonical);

        MutationItem item = new MutationItem(
                mutationId, "CLIENT", clientUid, "CREATE",
                Map.of("firstname", "Kofi", "lastname", "Mensah"),
                List.of(), null, null
        );
        PushResponse response = pushService.push(new PushRequest(null, "dev-1", List.of(item)), "comm1", 1L);

        assertThat(response.results()).hasSize(1);
        assertThat(response.results().getFirst().status()).isEqualTo("APPLIED");
        assertThat(response.results().getFirst().uid()).isEqualTo(clientUid);
        assertThat(response.results().getFirst().serverId()).isEqualTo(501L);
        verify(clientService, never()).addClient(any());
        verify(eventRepository, never()).saveReceipt(any(), any(), any(), any(), any(), any(), any(), any(), any(), any(), any());
    }

    @Test
    void fourLevelCascadeResolvesParentsStrictlyBySyncUidWithoutIdMappings() {
        UUID locUid = UUID.randomUUID();
        UUID clientUid = UUID.randomUUID();
        UUID distUid = UUID.randomUUID();
        UUID recUid = UUID.randomUUID();
        UUID articleUid = UUID.randomUUID();

        when(eventRepository.findReceipt(any())).thenReturn(Optional.empty());

        // 1. Locality lookup finds no existing duplicate by name
        JdbcClient.StatementSpec locLookupSpec = mock(JdbcClient.StatementSpec.class);
        JdbcClient.MappedQuerySpec<Map<String, Object>> locMapped = mock(JdbcClient.MappedQuerySpec.class);
        when(jdbc.sql(anyString())).thenReturn(locLookupSpec);
        when(locLookupSpec.param(anyString(), any())).thenReturn(locLookupSpec);
        when(locLookupSpec.query(any(RowMapper.class))).thenReturn(locMapped);
        when(locMapped.optional()).thenReturn(Optional.empty());

        Locality savedLoc = new Locality();
        savedLoc.setId(10L);
        when(localityService.createLocality(any())).thenReturn(savedLoc);
        when(uidResolver.bindSyncUid(SyncEntityType.LOCALITY, 10L, locUid)).thenReturn(11L);

        // 2. Client CREATE -> serverId 20L bound to clientUid
        ClientRespDto savedClient = mock(ClientRespDto.class);
        when(savedClient.id()).thenReturn(20L);
        when(uidResolver.resolveServerId(SyncEntityType.CLIENT, clientUid))
                .thenReturn(Optional.empty())      // during Client CREATE check
                .thenReturn(Optional.of(20L));     // during Distribution parent resolution
        when(clientService.addClient(any())).thenReturn(savedClient);
        when(uidResolver.bindSyncUid(SyncEntityType.CLIENT, 20L, clientUid)).thenReturn(12L);

        // 3. Distribution CREATE -> resolves clientUid -> 20L and articleUid -> 77L, binds distUid -> 30L
        CreditRespDto savedCredit = mock(CreditRespDto.class);
        when(savedCredit.id()).thenReturn(30L);
        when(uidResolver.resolveServerId(SyncEntityType.DISTRIBUTION, distUid))
                .thenReturn(Optional.empty())      // during Distribution CREATE check
                .thenReturn(Optional.of(30L));     // during Recovery parent resolution
        when(uidResolver.resolveServerId(SyncEntityType.ARTICLE, articleUid)).thenReturn(Optional.of(77L));
        when(creditSaleService.distributeArticlesV2(any())).thenReturn(savedCredit);
        when(uidResolver.bindSyncUid(SyncEntityType.DISTRIBUTION, 30L, distUid)).thenReturn(13L);

        // 4. Recovery CREATE -> resolves distributionUid -> 30L, binds recUid -> 40L
        CreditTimeline savedTimeline = new CreditTimeline();
        savedTimeline.setId(40L);
        when(uidResolver.resolveServerId(SyncEntityType.RECOVERY, recUid)).thenReturn(Optional.empty());
        when(creditRecoveryUseCase.recordRecoveryInCurrentTransaction(any())).thenReturn(savedTimeline);
        when(uidResolver.bindSyncUid(SyncEntityType.RECOVERY, 40L, recUid)).thenReturn(14L);

        when(hydratorService.hydrateSingle(any(), any(), anyLong(), eq("comm1"), eq(1L)))
                .thenAnswer(inv -> new SyncRecord(
                        ((SyncEntityType) inv.getArgument(0)).name(),
                        inv.getArgument(1),
                        1L,
                        inv.getArgument(2),
                        Map.of()
                ));

        List<MutationItem> batch = List.of(
                new MutationItem(UUID.randomUUID(), "LOCALITY", locUid, "CREATE", Map.of("name", "Lomé Nord"), List.of(), null, null),
                new MutationItem(UUID.randomUUID(), "CLIENT", clientUid, "CREATE", Map.of("firstname", "Ama", "lastname", "Koffi", "quarter", "Lomé Nord"), List.of(), null, null),
                new MutationItem(UUID.randomUUID(), "DISTRIBUTION", distUid, "CREATE", Map.of(
                        "clientUid", clientUid.toString(),
                        "totalAmount", 15000.0,
                        "dailyPayment", 500.0,
                        "items", List.of(Map.of("articleUid", articleUid.toString(), "quantity", 2, "unitPrice", 7500.0))
                ), List.of(), null, null),
                new MutationItem(UUID.randomUUID(), "RECOVERY", recUid, "CREATE", Map.of(
                        "distributionUid", distUid.toString(),
                        "amount", 1000.0
                ), List.of(), null, null)
        );

        PushResponse response = pushService.push(new PushRequest(null, "dev-1", batch), "comm1", 1L);

        assertThat(response.results()).hasSize(4);
        assertThat(response.results()).allMatch(r -> "APPLIED".equals(r.status()));
        assertThat(response.results().get(0).uid()).isEqualTo(locUid);
        assertThat(response.results().get(1).uid()).isEqualTo(clientUid);
        assertThat(response.results().get(2).uid()).isEqualTo(distUid);
        assertThat(response.results().get(3).uid()).isEqualTo(recUid);

        ArgumentCaptor<DistributeArticleDto> distCaptor = ArgumentCaptor.forClass(DistributeArticleDto.class);
        verify(creditSaleService).distributeArticlesV2(distCaptor.capture());
        assertThat(distCaptor.getValue().getClientId()).isEqualTo(20L);
        assertThat(distCaptor.getValue().getArticles().getArticleEntries())
                .singleElement()
                .satisfies(se -> assertThat(se.getArticleId()).isEqualTo(77L));

        ArgumentCaptor<RecordRecoveryCommand> recCaptor = ArgumentCaptor.forClass(RecordRecoveryCommand.class);
        verify(creditRecoveryUseCase).recordRecoveryInCurrentTransaction(recCaptor.capture());
        assertThat(recCaptor.getValue().creditId()).isEqualTo(30L);
        assertThat(recCaptor.getValue().amount()).isEqualTo(1000.0);
    }

    @Test
    @SuppressWarnings("unchecked")
    void clientUpdateInfoFieldLevelMergePreservesNonOverlappingLocalEditsAndAppliesServerWinsOnCollision() {
        UUID clientUid = UUID.randomUUID();
        when(eventRepository.findReceipt(any())).thenReturn(Optional.empty());
        when(uidResolver.resolveServerId(SyncEntityType.CLIENT, clientUid)).thenReturn(Optional.of(50L));
        when(uidResolver.latestSeqForEntity(SyncEntityType.CLIENT, 50L)).thenReturn(88L);

        Client serverClient = new Client();
        serverClient.setId(50L);
        serverClient.setFirstname("Kofi");
        serverClient.setLastname("Mensah");
        serverClient.setPhone("90999999"); // modifié sur le serveur entre baseServerSeq=10 et maintenant
        serverClient.setAddress("Ancienne Adresse");
        serverClient.setCardID("ID-1");
        serverClient.setCardType("CNI");
        serverClient.setQuarter("Tokoin");
        serverClient.setOccupation("Commerçant");
        when(clientRepository.findById(50L)).thenReturn(Optional.of(serverClient));

        // 3 requêtes JDBC dans findServerTouchedClientFieldsSince :
        // 1) baseEventTime -> Optional.of(Instant)
        // 2) movedOnServer -> Boolean.TRUE
        // 3) client_field_change_history -> List.of("phone")
        JdbcClient.StatementSpec spec1 = mock(JdbcClient.StatementSpec.class);
        JdbcClient.MappedQuerySpec<Instant> mapped1 = mock(JdbcClient.MappedQuerySpec.class);
        when(spec1.param(anyString(), any())).thenReturn(spec1);
        when(spec1.query(any(RowMapper.class))).thenReturn(mapped1);
        when(mapped1.optional()).thenReturn(Optional.of(NOW.minusSeconds(3600)));

        JdbcClient.StatementSpec spec2 = mock(JdbcClient.StatementSpec.class);
        JdbcClient.MappedQuerySpec<Boolean> mapped2 = mock(JdbcClient.MappedQuerySpec.class);
        when(spec2.param(anyString(), any())).thenReturn(spec2);
        when(spec2.query(Boolean.class)).thenReturn(mapped2);
        when(mapped2.single()).thenReturn(Boolean.TRUE);

        JdbcClient.StatementSpec spec3 = mock(JdbcClient.StatementSpec.class);
        JdbcClient.MappedQuerySpec<String> mapped3 = mock(JdbcClient.MappedQuerySpec.class);
        when(spec3.param(anyString(), any())).thenReturn(spec3);
        when(spec3.query(String.class)).thenReturn(mapped3);
        when(mapped3.list()).thenReturn(List.of("phone"));

        when(jdbc.sql(anyString())).thenReturn(spec1, spec2, spec3);

        when(hydratorService.hydrateSingle(SyncEntityType.CLIENT, clientUid, 88L, "comm1", 1L))
                .thenReturn(new SyncRecord("CLIENT", clientUid, 50L, 88L, Map.of("phone", "90999999", "address", "Nouvelle Adresse Mobile")));

        MutationItem item = new MutationItem(
                UUID.randomUUID(), "CLIENT", clientUid, "UPDATE_INFO",
                Map.of("phone", "91000000", "address", "Nouvelle Adresse Mobile"),
                List.of("phone", "address"),
                10L,
                null
        );

        PushResponse response = pushService.push(new PushRequest(null, "dev-1", List.of(item)), "comm1", 1L);

        assertThat(response.results()).hasSize(1);
        var res = response.results().getFirst();
        assertThat(res.status()).isEqualTo("APPLIED");
        assertThat(res.mergedFields()).containsExactly("address");
        assertThat(res.serverOverriddenFields()).containsExactly("phone");

        ArgumentCaptor<ClientInfoUpdateDto> dtoCaptor = ArgumentCaptor.forClass(ClientInfoUpdateDto.class);
        verify(clientService).updateClientInfo(dtoCaptor.capture());
        assertThat(dtoCaptor.getValue().phone()).isEqualTo("90999999"); // Server Wins sur collision
        assertThat(dtoCaptor.getValue().address()).isEqualTo("Nouvelle Adresse Mobile"); // Edit local préservé !
    }

    @Test
    void reliquatAddAndConsumeDeltaAreCommutativeAndAliasResolved() {
        UUID clientUid = UUID.randomUUID();
        UUID localReliquatUid = UUID.randomUUID();
        UUID canonicalReliquatUid = UUID.randomUUID();

        when(eventRepository.findReceipt(any())).thenReturn(Optional.empty());
        when(uidResolver.resolveServerId(SyncEntityType.CLIENT, clientUid)).thenReturn(Optional.of(50L));

        ClientReliquat saved = new ClientReliquat();
        saved.setId(700L);
        when(clientReliquatService.addReliquat(eq(50L), eq(1500.0), eq("rec-1"), any())).thenReturn(saved);
        when(clientReliquatService.consumeReliquat(eq(50L), eq(500.0), eq("rec-2"), any())).thenReturn(saved);
        when(uidResolver.resolveSyncUid(SyncEntityType.RELIQUAT, 700L)).thenReturn(Optional.of(canonicalReliquatUid));
        when(uidResolver.latestSeqForEntity(SyncEntityType.RELIQUAT, 700L)).thenReturn(91L);
        when(hydratorService.hydrateSingle(eq(SyncEntityType.RELIQUAT), eq(canonicalReliquatUid), eq(91L), eq("comm1"), eq(1L)))
                .thenReturn(new SyncRecord("RELIQUAT", canonicalReliquatUid, 700L, 91L, Map.of("amount", 1000.0)));

        MutationItem addItem = new MutationItem(
                UUID.randomUUID(), "RELIQUAT", localReliquatUid, "ADD_DELTA",
                Map.of("clientUid", clientUid.toString(), "deltaAmount", 1500.0, "lastRecoveryId", "rec-1"),
                List.of(), null, null
        );
        MutationItem consumeItem = new MutationItem(
                UUID.randomUUID(), "RELIQUAT", localReliquatUid, "CONSUME_DELTA",
                Map.of("clientUid", clientUid.toString(), "deltaAmount", 500.0, "lastRecoveryId", "rec-2"),
                List.of(), null, null
        );

        PushResponse response = pushService.push(new PushRequest(null, "dev-1", List.of(addItem, consumeItem)), "comm1", 1L);

        assertThat(response.results()).hasSize(2);
        assertThat(response.results()).allMatch(r -> "APPLIED".equals(r.status()) && canonicalReliquatUid.equals(r.uid()));
        verify(uidResolver, org.mockito.Mockito.times(2)).registerAlias(localReliquatUid, SyncEntityType.RELIQUAT, canonicalReliquatUid);
    }

    @Test
    void renouvellementRefusePuisVenteAvecMarqueurLocalPoseLeContextePourAnomalieV112() {
        UUID clientUid = UUID.randomUUID();
        UUID distUid = UUID.randomUUID();
        UUID articleUid = UUID.randomUUID();
        UUID renewMutationId = UUID.randomUUID();
        UUID saleMutationId = UUID.randomUUID();

        when(eventRepository.findReceipt(any())).thenReturn(Optional.empty());
        when(uidResolver.resolveServerId(SyncEntityType.CLIENT, clientUid)).thenReturn(Optional.of(20L));
        when(clientRenewalService.renew(eq(20L), any()))
                .thenThrow(new com.optimize.common.entities.exception.CustomValidationException("Renouvellement refusé"));

        when(uidResolver.resolveServerId(SyncEntityType.DISTRIBUTION, distUid)).thenReturn(Optional.empty());
        when(uidResolver.resolveServerId(SyncEntityType.ARTICLE, articleUid)).thenReturn(Optional.of(77L));
        CreditRespDto savedCredit = mock(CreditRespDto.class);
        when(savedCredit.id()).thenReturn(30L);
        when(creditSaleService.distributeArticlesV2(any())).thenAnswer(inv -> {
            assertThat(com.optimize.elykia.client.service.LocalRenewalAttemptContext.get())
                    .isEqualTo("attempt-local-e32");
            return savedCredit;
        });
        when(uidResolver.bindSyncUid(SyncEntityType.DISTRIBUTION, 30L, distUid)).thenReturn(13L);
        when(hydratorService.hydrateSingle(eq(SyncEntityType.DISTRIBUTION), eq(distUid), eq(13L), eq("comm1"), eq(1L)))
                .thenReturn(new SyncRecord("DISTRIBUTION", distUid, 30L, 13L, Map.of()));

        MutationItem renew = new MutationItem(
                renewMutationId, "CLIENT", clientUid, "RENEW",
                Map.of("firstname", "Afi", "lastname", "Koffi"),
                List.of(), null, null
        );
        MutationItem sale = new MutationItem(
                saleMutationId, "DISTRIBUTION", distUid, "CREATE",
                Map.of(
                        "clientUid", clientUid.toString(),
                        "totalAmount", 12000.0,
                        "dailyPayment", 400.0,
                        "localRenewalAttemptId", "attempt-local-e32",
                        "items", List.of(Map.of("articleUid", articleUid.toString(), "quantity", 1, "unitPrice", 12000.0))
                ),
                List.of(), null, null
        );

        PushResponse response = pushService.push(new PushRequest(null, "dev-1", List.of(renew, sale)), "comm1", 1L);

        assertThat(response.results()).hasSize(2);
        assertThat(response.results().get(0).status()).isEqualTo("REJECTED");
        assertThat(response.results().get(1).status()).isEqualTo("APPLIED");
        verify(creditSaleService).distributeArticlesV2(any());
        assertThat(com.optimize.elykia.client.service.LocalRenewalAttemptContext.get()).isNull();
    }

    @Test
    void tontineCollectionFromAnOlderPhoneKeepsItsEntryDayAsCotisationAndReceptionDay() {
        UUID memberUid = UUID.randomUUID();
        UUID collectionUid = UUID.randomUUID();
        when(eventRepository.findReceipt(any())).thenReturn(Optional.empty());
        when(uidResolver.resolveServerId(SyncEntityType.TONTINE_COLLECTION, collectionUid)).thenReturn(Optional.empty());
        when(uidResolver.resolveServerId(SyncEntityType.TONTINE_MEMBER, memberUid)).thenReturn(Optional.of(50L));

        pushService.push(new PushRequest(null, "dev-1", List.of(new MutationItem(
                UUID.randomUUID(), "TONTINE_COLLECTION", collectionUid, "CREATE",
                Map.of("tontineMemberUid", memberUid.toString(), "amount", 500.0,
                        "collectionDate", "2026-11-12T17:30:00.000Z"),
                List.of(), null, null))), "comm1", 1L);

        ArgumentCaptor<TontineCollectionDto> captor = ArgumentCaptor.forClass(TontineCollectionDto.class);
        verify(tontineService).recordCollection(captor.capture());
        assertThat(captor.getValue().getCotisationDate()).isEqualTo(LocalDate.of(2026, 11, 12));
        assertThat(captor.getValue().getReceivedOn()).isEqualTo(LocalDate.of(2026, 11, 12));
    }

    @Test
    void tontineDeliveryLinesKeepTheirPackaging() {
        UUID memberUid = UUID.randomUUID();
        UUID deliveryUid = UUID.randomUUID();
        UUID articleUid = UUID.randomUUID();
        when(eventRepository.findReceipt(any())).thenReturn(Optional.empty());
        when(uidResolver.resolveServerId(SyncEntityType.TONTINE_DELIVERY, deliveryUid)).thenReturn(Optional.empty());
        when(uidResolver.resolveServerId(SyncEntityType.TONTINE_MEMBER, memberUid)).thenReturn(Optional.of(50L));
        when(uidResolver.resolveServerId(SyncEntityType.ARTICLE, articleUid)).thenReturn(Optional.of(77L));

        pushService.push(new PushRequest(null, "dev-1", List.of(new MutationItem(
                UUID.randomUUID(), "TONTINE_DELIVERY", deliveryUid, "CREATE",
                Map.of("tontineMemberUid", memberUid.toString(),
                        "items", List.of(Map.of("articleUid", articleUid.toString(), "quantity", 36,
                                "unitPrice", 3300.0, "salePackMode", "WHOLESALE", "packCount", 2,
                                "unitsPerPack", 18))),
                List.of(), null, null))), "comm1", 1L);

        ArgumentCaptor<CreateDeliveryDto> captor = ArgumentCaptor.forClass(CreateDeliveryDto.class);
        verify(tontineDeliveryService).createDelivery(captor.capture());
        assertThat(captor.getValue().getItems()).singleElement().satisfies(line -> {
            assertThat(line.getSalePackMode()).isEqualTo(SalePackMode.WHOLESALE);
            assertThat(line.getPackCount()).isEqualTo(2);
            assertThat(line.getUnitsPerPack()).isEqualTo(18);
        });
    }

    @Test
    void refusedSaleIsRecordedInTheSyncFailureHistory() {
        UUID distUid = UUID.randomUUID();
        UUID clientUid = UUID.randomUUID();
        when(eventRepository.findReceipt(any())).thenReturn(Optional.empty());
        when(uidResolver.resolveServerId(SyncEntityType.DISTRIBUTION, distUid)).thenReturn(Optional.empty());
        when(uidResolver.resolveServerId(SyncEntityType.CLIENT, clientUid)).thenReturn(Optional.of(20L));
        when(creditSaleService.distributeArticlesV2(any()))
                .thenThrow(new CustomValidationException("Stock manquant"));

        PushResponse response = pushService.push(new PushRequest(null, "dev-1", List.of(new MutationItem(
                UUID.randomUUID(), "DISTRIBUTION", distUid, "CREATE",
                Map.of("clientUid", clientUid.toString(), "reference", "DIST-9"),
                List.of(), null, null))), "comm1", 1L);

        assertThat(response.results().getFirst().status()).isEqualTo("REJECTED");
        verify(saleSyncFailures).record(1L, "comm1", "DIST-9", "Stock manquant", "/api/v2/mobile/sync/push");
    }

    @Test
    void orderSaleUsesTheWebTransformationAndBindsTheSaleToThePhoneUid() throws Exception {
        UUID distUid = UUID.randomUUID();
        PushResponse response = pushOrderSale(distUid, 12000.0, 12000.0);

        assertThat(response.results().get(0).status()).isEqualTo("APPLIED");
        ArgumentCaptor<com.optimize.elykia.sale.application.OrderSaleTrace> trace =
                ArgumentCaptor.forClass(com.optimize.elykia.sale.application.OrderSaleTrace.class);
        verify(orderService).soldOrder(eq(55L), trace.capture());
        assertThat(trace.getValue().reference()).isEqualTo("DIST-001-AAAAAA");
        verify(creditSaleService, never()).distributeArticlesV2(any());
        verify(uidResolver).bindSyncUid(SyncEntityType.DISTRIBUTION, 30L, distUid);
    }

    @Test
    void orderSaleIsRefusedWhenThePrintedTotalDiffersFromTheStockPrice() throws Exception {
        PushResponse response = pushOrderSale(UUID.randomUUID(), 12000.0, 15000.0);

        assertThat(response.results().get(0).status()).isEqualTo("REJECTED");
        verify(uidResolver, never()).bindSyncUid(eq(SyncEntityType.DISTRIBUTION), anyLong(), any());
    }

    private PushResponse pushOrderSale(UUID distUid, double printed, double serverTotal) throws Exception {
        UUID clientUid = UUID.randomUUID();
        UUID orderUid = UUID.randomUUID();
        when(uidResolver.resolveServerId(SyncEntityType.DISTRIBUTION, distUid)).thenReturn(Optional.empty());
        when(uidResolver.resolveServerId(SyncEntityType.CLIENT, clientUid)).thenReturn(Optional.of(9L));
        when(uidResolver.resolveServerId(SyncEntityType.ORDER, orderUid)).thenReturn(Optional.of(55L));
        com.optimize.elykia.sale.domain.Order order = mock(com.optimize.elykia.sale.domain.Order.class);
        com.optimize.elykia.client.entity.Client client = mock(com.optimize.elykia.client.entity.Client.class);
        when(client.getId()).thenReturn(9L);
        when(order.getClient()).thenReturn(client);
        when(orderService.getById(55L)).thenReturn(order);
        com.optimize.elykia.sale.domain.Credit credit = mock(com.optimize.elykia.sale.domain.Credit.class);
        when(credit.getTotalAmount()).thenReturn(serverTotal);
        if (Math.abs(printed - serverTotal) < 0.5) {
            when(credit.getId()).thenReturn(30L);
            when(uidResolver.bindSyncUid(SyncEntityType.DISTRIBUTION, 30L, distUid)).thenReturn(13L);
            when(hydratorService.hydrateSingle(eq(SyncEntityType.DISTRIBUTION), eq(distUid), eq(13L), eq("comm1"), eq(1L)))
                    .thenReturn(new SyncRecord("DISTRIBUTION", distUid, 30L, 13L, Map.of()));
        }
        when(orderService.soldOrder(eq(55L), any())).thenReturn(credit);

        MutationItem sale = new MutationItem(
                UUID.randomUUID(), "DISTRIBUTION", distUid, "CREATE",
                Map.of("clientUid", clientUid.toString(), "orderUid", orderUid.toString(),
                        "reference", "DIST-001-AAAAAA", "totalAmount", printed),
                List.of(), null, null
        );
        return pushService.push(new PushRequest(null, "dev-1", List.of(sale)), "comm1", 1L);
    }

    @Test
    void refusedMutationOtherThanASaleIsNotRecorded() {
        when(eventRepository.findReceipt(any())).thenReturn(Optional.empty());

        PushResponse response = pushService.push(new PushRequest(null, "dev-1", List.of(new MutationItem(
                UUID.randomUUID(), "DISTRIBUTION_INCONNUE", UUID.randomUUID(), "CREATE",
                Map.of(), List.of(), null, null))), "comm1", 1L);

        assertThat(response.results().getFirst().status()).isEqualTo("REJECTED");
        verify(saleSyncFailures, never()).record(any(), any(), any(), any(), any());
    }
}
