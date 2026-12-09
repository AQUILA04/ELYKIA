package com.optimize.elykia.tontine.application;

import com.optimize.common.securities.security.agency.AgencyContext;
import com.optimize.elykia.tontine.domain.TontineSyncItemType;
import com.optimize.elykia.tontine.domain.TontineSyncRejection;
import com.optimize.elykia.tontine.infrastructure.persistence.TontineSyncRejectionRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;

/**
 * Lot 5 (§5.8) : journal en lecture seule des synchronisations rejetées (400 / 409 / 500).
 * Aucune file de litige : le commercial corrige selon l'erreur et renvoie ; la ligne est
 * automatiquement marquée résolue dès que la même référence passe.
 */
@Service
public class TontineSyncRejectionService {

    private final TontineSyncRejectionRepository repository;
    private Clock clock = Clock.systemDefaultZone();

    @Autowired
    public TontineSyncRejectionService(TontineSyncRejectionRepository repository) {
        this.repository = repository;
    }

    @Autowired(required = false)
    public void setClock(Clock clock) {
        if (clock != null) {
            this.clock = clock;
        }
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public TontineSyncRejection recordRejection(
            Long agencyId,
            String commercialUsername,
            TontineSyncItemType itemType,
            String mobileReference,
            Long memberId,
            Long sessionId,
            int httpStatus,
            String errorCode,
            String errorMessage,
            String payloadSummary) {
        TontineSyncRejection rejection = new TontineSyncRejection();
        rejection.setAgencyId(agencyId != null ? agencyId : AgencyContext.getCurrentAgencyId());
        rejection.setCommercialUsername(StringUtils.hasText(commercialUsername) ? commercialUsername.trim() : "inconnu");
        rejection.setItemType(itemType != null ? itemType : TontineSyncItemType.COLLECTION);
        rejection.setMobileReference(StringUtils.hasText(mobileReference) ? mobileReference.trim() : null);
        rejection.setTontineMemberId(memberId);
        rejection.setTontineSessionId(sessionId);
        rejection.setHttpStatus(httpStatus);
        rejection.setErrorCode(errorCode);
        rejection.setErrorMessage(StringUtils.hasText(errorMessage) ? errorMessage : "Erreur de synchronisation");
        rejection.setPayloadSummary(payloadSummary);
        rejection.setRejectedAt(LocalDateTime.now(clock));
        return repository.save(rejection);
    }

    @Transactional
    public int markResolved(String mobileReference, TontineSyncItemType itemType, Long resolvedEntityId) {
        if (!StringUtils.hasText(mobileReference) || itemType == null) {
            return 0;
        }
        List<TontineSyncRejection> open = repository.findByMobileReferenceAndItemTypeAndResolvedAtIsNull(
                mobileReference.trim(), itemType);
        if (open.isEmpty()) {
            return 0;
        }
        LocalDateTime now = LocalDateTime.now(clock);
        for (TontineSyncRejection row : open) {
            row.setResolvedAt(now);
            row.setResolvedEntityId(resolvedEntityId);
        }
        repository.saveAll(open);
        return open.size();
    }

    @Transactional(readOnly = true)
    public Page<TontineSyncRejection> search(
            Long agencyId,
            String commercial,
            TontineSyncItemType itemType,
            boolean unresolvedOnly,
            LocalDateTime from,
            LocalDateTime to,
            Pageable pageable) {
        Long effectiveAgency = agencyId != null ? agencyId : AgencyContext.getCurrentAgencyId();
        String commercialFilter = StringUtils.hasText(commercial) ? commercial.trim() : null;
        return repository.search(effectiveAgency, commercialFilter, itemType, unresolvedOnly, from, to, pageable);
    }
}
