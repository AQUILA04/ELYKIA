package com.optimize.elykia.client.application;

import com.optimize.common.entities.enums.State;
import com.optimize.elykia.client.enumeration.ClientActivationStatus;
import com.optimize.elykia.client.repository.ClientRenewalAnomalyRepository;
import com.optimize.elykia.client.repository.ClientRepository;
import com.optimize.elykia.shared.navigation.NavigationContracts;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ClientsNavigationProviderTest {

    @Mock private ClientRepository clientRepository;
    @Mock private ClientRenewalAnomalyRepository renewalAnomalyRepository;

    @InjectMocks
    private ClientsNavigationProvider provider;

    @Test
    void providesAttentionPointsAndArchiveBadgeForAdmin() {
        when(clientRepository.countByActivationStatusAndStateNot(ClientActivationStatus.DORMANT, State.DELETED))
                .thenReturn(12L);
        when(renewalAnomalyRepository.count()).thenReturn(2L);

        NavigationContracts.NavigationUserContext ctx =
                new NavigationContracts.NavigationUserContext("admin", null, Set.of("ROLE_ADMIN"));

        List<NavigationContracts.AttentionPointDto> points = provider.provideAttentionPoints(ctx);
        assertEquals(2, points.size());
        assertEquals("clients-dormant", points.get(0).id());
        assertEquals("/client/archive", points.get(0).route());
        assertEquals("clients-renewal-anomalies", points.get(1).id());

        Map<String, Long> badges = provider.provideBadges(ctx);
        assertEquals(12L, badges.get("clients.archive"));
    }

    @Test
    void archiveRoleSeesOnlyDormantPoint() {
        when(clientRepository.countByActivationStatusAndStateNot(ClientActivationStatus.DORMANT, State.DELETED))
                .thenReturn(3L);
        NavigationContracts.NavigationUserContext ctx = new NavigationContracts.NavigationUserContext(
                "archivist", null, Set.of("ROLE_CLIENT_ARCHIVE_DORMANT"));
        List<NavigationContracts.AttentionPointDto> points = provider.provideAttentionPoints(ctx);
        assertEquals(1, points.size());
        assertEquals("clients-dormant", points.get(0).id());
    }

    @Test
    void settingsRoleSeesOnlyAnomalyPoint() {
        when(renewalAnomalyRepository.count()).thenReturn(1L);
        NavigationContracts.NavigationUserContext ctx = new NavigationContracts.NavigationUserContext(
                "settings", null, Set.of("ROLE_CLIENT_VALIDATION_SETTINGS"));
        List<NavigationContracts.AttentionPointDto> points = provider.provideAttentionPoints(ctx);
        assertEquals(1, points.size());
        assertEquals("clients-renewal-anomalies", points.get(0).id());
    }

    @Test
    void zeroCountsProduceNoAttentionPoint() {
        when(clientRepository.countByActivationStatusAndStateNot(ClientActivationStatus.DORMANT, State.DELETED))
                .thenReturn(0L);
        when(renewalAnomalyRepository.count()).thenReturn(0L);
        NavigationContracts.NavigationUserContext ctx =
                new NavigationContracts.NavigationUserContext("admin", null, Set.of("ROLE_ADMIN"));
        assertTrue(provider.provideAttentionPoints(ctx).isEmpty());
        assertTrue(provider.provideBadges(ctx).isEmpty());
    }

    @Test
    void returnsEmptyWhenNoPermissions() {
        NavigationContracts.NavigationUserContext ctx =
                new NavigationContracts.NavigationUserContext("user", null, Set.of("ROLE_CONSULT_CLIENT"));
        assertTrue(provider.provideAttentionPoints(ctx).isEmpty());
        assertTrue(provider.provideBadges(ctx).isEmpty());
    }
}
