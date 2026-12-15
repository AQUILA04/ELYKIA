package com.optimize.elykia.client.service;

import com.optimize.common.entities.enums.State;
import com.optimize.common.entities.exception.CustomValidationException;
import com.optimize.elykia.client.config.EvictClientListCaches;
import com.optimize.elykia.client.dto.ClientLifecycleDtos;
import com.optimize.elykia.client.entity.Client;
import com.optimize.elykia.client.enumeration.ClientActivationStatus;
import com.optimize.elykia.client.enumeration.ClientChangeSource;
import com.optimize.elykia.client.repository.ClientRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * Archivage des dormants par agence (Lot 2.1, PU-06) : prévisualisation, export de la liste (RG-34, RG-35)
 * puis archivage des seuls dormants sans opération en cours (RG-33, RG-37, CH-08 A).
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class ClientArchiveService {

    private final ClientRepository clientRepository;
    private final ClientOngoingOperationService ongoingOperationService;
    private final ClientHistoryService historyService;
    private final Clock clock;

    public ClientLifecycleDtos.ArchivePreview preview(Long agencyId) {
        requireAgency(agencyId);
        List<ClientLifecycleDtos.ArchivePreviewItem> items = new ArrayList<>();
        long archivable = 0;
        for (Client client : dormantsOf(agencyId)) {
            List<String> blockers = ongoingOperationService.describeAll(client.getId());
            boolean ok = blockers.isEmpty();
            if (ok) {
                archivable++;
            }
            items.add(new ClientLifecycleDtos.ArchivePreviewItem(
                    client.getId(),
                    client.getCode(),
                    client.getFullName(),
                    client.getPhone(),
                    client.getCommercialUsername(),
                    ok,
                    blockers));
        }
        return new ClientLifecycleDtos.ArchivePreview(
                agencyId, items.size(), archivable, items.size() - archivable, items);
    }

    /** Export CSV (séparateur « ; », UTF-8 avec BOM) de la liste des dormants de l'agence. */
    public byte[] exportCsv(Long agencyId) {
        ClientLifecycleDtos.ArchivePreview preview = preview(agencyId);
        StringBuilder sb = new StringBuilder("\uFEFF");
        sb.append("Code;Nom complet;Téléphone;Commercial;Archivable;Opérations en cours\n");
        for (ClientLifecycleDtos.ArchivePreviewItem item : preview.items()) {
            sb.append(csv(item.code())).append(';')
                    .append(csv(item.fullName())).append(';')
                    .append(csv(item.phone())).append(';')
                    .append(csv(item.commercialUsername())).append(';')
                    .append(item.archivable() ? "Oui" : "Non").append(';')
                    .append(csv(String.join(" | ", item.blockers()))).append('\n');
        }
        return sb.toString().getBytes(StandardCharsets.UTF_8);
    }

    @Transactional
    @EvictClientListCaches
    public ClientLifecycleDtos.ArchiveBatchResult archive(Long agencyId, boolean confirm, String reason) {
        requireAgency(agencyId);
        if (!confirm) {
            throw new CustomValidationException("L'archivage doit être confirmé explicitement.");
        }
        LocalDateTime now = LocalDateTime.now(clock);
        String actor = currentActor();
        String effectiveReason = StringUtils.hasText(reason)
                ? reason.trim()
                : "Archivage des dormants de l'agence " + agencyId;
        long archived = 0;
        long skipped = 0;
        for (Client listed : dormantsOf(agencyId)) {
            Client client = clientRepository.findByIdForUpdate(listed.getId()).orElse(null);
            if (client == null
                    || client.isDeleted()
                    || client.getActivationStatus() != ClientActivationStatus.DORMANT) {
                skipped++;
                continue;
            }
            if (!ongoingOperationService.describeAll(client.getId()).isEmpty()) {
                skipped++;
                continue;
            }
            client.setActivationStatus(ClientActivationStatus.ARCHIVED);
            clientRepository.save(client);
            historyService.recordStatusChange(
                    client.getId(),
                    ClientActivationStatus.DORMANT,
                    ClientActivationStatus.ARCHIVED,
                    actor,
                    ClientChangeSource.WEB,
                    effectiveReason,
                    now);
            archived++;
        }
        return new ClientLifecycleDtos.ArchiveBatchResult(archived, skipped, now, actor);
    }

    private List<Client> dormantsOf(Long agencyId) {
        return clientRepository.findByActivationStatusAndAgencyIdAndStateNotOrderByLastnameAscFirstnameAsc(
                ClientActivationStatus.DORMANT, agencyId, State.DELETED);
    }

    private static void requireAgency(Long agencyId) {
        if (agencyId == null || agencyId <= 0) {
            throw new CustomValidationException("L'agence est obligatoire pour l'archivage.");
        }
    }

    private static String csv(String value) {
        if (value == null) {
            return "";
        }
        String v = value.replace("\"", "\"\"");
        int start = 0;
        while (start < v.length() && (v.charAt(start) == ' ' || v.charAt(start) == '\t' || v.charAt(start) == '\r')) {
            start++;
        }
        if (start < v.length()) {
            char first = v.charAt(start);
            if (first == '=' || first == '+' || first == '-' || first == '@' || first == '\t' || first == '\r') {
                v = "'" + v;
            }
        }
        boolean quote = v.indexOf(';') >= 0 || v.indexOf('\n') >= 0 || v.indexOf('\r') >= 0 || v.indexOf('"') >= 0;
        return quote ? "\"" + v + "\"" : v;
    }

    private static String currentActor() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        return auth != null && StringUtils.hasText(auth.getName()) ? auth.getName() : "System";
    }
}
