package com.optimize.elykia.tontine.application.board;

import com.optimize.common.entities.exception.ResourceNotFoundException;
import com.optimize.common.securities.models.User;
import com.optimize.common.securities.security.services.UserService;
import com.optimize.elykia.shared.security.UserProfilConstant;
import com.optimize.elykia.tontine.application.board.TontineDeliveryBoardCalculator.Classified;
import com.optimize.elykia.tontine.domain.TontineSession;
import com.optimize.elykia.tontine.infrastructure.persistence.TontineSessionRepository;
import com.optimize.elykia.tontine.web.dto.board.TontineDeliveryBoardMemberDto;
import com.optimize.elykia.tontine.web.dto.board.TontineDeliveryBoardSummaryDto;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.function.Predicate;

@Service
@RequiredArgsConstructor
public class TontineDeliveryBoardService {

    private static final int MAX_PAGE_SIZE = 100;
    private static final ZoneId BUSINESS_ZONE = ZoneId.of("Africa/Lome");

    private final TontineSessionRepository sessionRepository;
    private final TontineDeliveryBoardQuery query;
    private final UserService userService;
    private final Clock clock;

    @Transactional(readOnly = true)
    public TontineDeliveryBoardSummaryDto summary(Integer year, String commercial, String locality) {
        int resolvedYear = resolveYear(year);
        TontineSession session = findSession(resolvedYear);
        String commercialFilter = resolveCommercial(commercial);
        List<Classified> byCommercial = load(resolvedYear, commercialFilter);
        List<String> localities = localitiesOf(byCommercial);
        List<Classified> scoped = byCommercial.stream().filter(localityFilter(locality)).toList();
        return TontineDeliveryBoardCalculator.summarize(resolvedYear, session.getStatus().name(),
                commercialFilter, localities, scoped, query.items(resolvedYear), today(),
                TontineDeliveryBoardCalculator.TOP_REQUESTS,
                TontineDeliveryBoardCalculator.TOP_ARTICLES);
    }

    @Transactional(readOnly = true)
    public Page<TontineDeliveryBoardMemberDto> members(Integer year, String stage, String commercial,
                                                       String locality, String search,
                                                       LocalDate plannedFrom, LocalDate plannedTo,
                                                       Pageable pageable) {
        LocalDate today = today();
        List<Classified> matching = matching(year, stage, commercial, locality, search, plannedFrom, plannedTo, today);
        int size = Math.min(Math.max(pageable.getPageSize(), 1), MAX_PAGE_SIZE);
        int from = (int) Math.min((long) Math.max(pageable.getPageNumber(), 0) * size, matching.size());
        int to = Math.min(from + size, matching.size());
        List<TontineDeliveryBoardMemberDto> content = matching.subList(from, to).stream()
                .map(m -> TontineDeliveryBoardCalculator.toDto(m, today))
                .toList();
        return new PageImpl<>(content, PageRequest.of(Math.max(pageable.getPageNumber(), 0), size), matching.size());
    }

    private List<Classified> matching(Integer year, String stage, String commercial, String locality,
                                      String search, LocalDate plannedFrom, LocalDate plannedTo, LocalDate today) {
        int resolvedYear = resolveYear(year);
        findSession(resolvedYear);
        Predicate<Classified> filter = TontineDeliveryBoardCalculator.stageFilter(stage)
                .and(localityFilter(locality))
                .and(TontineDeliveryBoardCalculator.searchFilter(search))
                .and(TontineDeliveryBoardCalculator.plannedDateFilter(plannedFrom, plannedTo));
        boolean byPlannedDate = plannedFrom != null || plannedTo != null;
        return load(resolvedYear, resolveCommercial(commercial)).stream()
                .filter(filter)
                .sorted(byPlannedDate
                        ? TontineDeliveryBoardCalculator.plannedDateOrder(today)
                        : TontineDeliveryBoardCalculator.memberOrder(today))
                .toList();
    }

    private List<Classified> load(int year, String commercial) {
        var rows = query.members(year).stream()
                .filter(r -> commercial == null || commercial.equalsIgnoreCase(trim(r.commercial())))
                .toList();
        return TontineDeliveryBoardCalculator.classify(rows, query.links(year));
    }

    private List<String> localitiesOf(List<Classified> members) {
        return members.stream()
                .map(m -> trim(m.row().quarter()))
                .filter(StringUtils::hasText)
                .distinct()
                .sorted(String.CASE_INSENSITIVE_ORDER)
                .toList();
    }

    private Predicate<Classified> localityFilter(String locality) {
        if (!StringUtils.hasText(locality) || "all".equalsIgnoreCase(locality.trim())) {
            return m -> true;
        }
        String wanted = locality.trim();
        return m -> wanted.equalsIgnoreCase(trim(m.row().quarter()));
    }

    private TontineSession findSession(int year) {
        return sessionRepository.findByYear(year)
                .orElseThrow(() -> new ResourceNotFoundException("Aucune session de tontine pour l'année " + year));
    }

    private int resolveYear(Integer year) {
        return year != null ? year : today().getYear();
    }

    private String resolveCommercial(String commercial) {
        User currentUser = userService.getCurrentUser();
        if (currentUser != null && currentUser.is(UserProfilConstant.PROMOTER)) {
            return currentUser.getUsername();
        }
        if (!StringUtils.hasText(commercial) || "all".equalsIgnoreCase(commercial.trim())) {
            return null;
        }
        return commercial.trim();
    }

    private LocalDate today() {
        return LocalDate.now(clock.withZone(BUSINESS_ZONE));
    }

    private static String trim(String text) {
        return text == null || text.isBlank() ? null : text.trim();
    }
}
