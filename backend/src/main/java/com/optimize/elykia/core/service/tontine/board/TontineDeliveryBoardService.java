package com.optimize.elykia.core.service.tontine.board;

import com.optimize.common.entities.enums.State;
import com.optimize.common.entities.exception.ResourceNotFoundException;
import com.optimize.common.securities.models.User;
import com.optimize.common.securities.security.services.UserService;
import com.optimize.elykia.core.dto.tontine.board.TontineDeliveryBoardMemberDto;
import com.optimize.elykia.core.dto.tontine.board.TontineDeliveryBoardSummaryDto;
import com.optimize.elykia.core.entity.tontine.TontineSession;
import com.optimize.elykia.core.repository.StockTontineRequestDeliveryLinkRepository;
import com.optimize.elykia.core.repository.TontineMemberRepository;
import com.optimize.elykia.core.repository.TontineSessionRepository;
import com.optimize.elykia.core.service.tontine.board.TontineDeliveryBoardCalculator.Classified;
import com.optimize.elykia.core.util.UserProfilConstant;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.LocalDate;
import java.util.List;
import java.util.function.Predicate;

/**
 * Board de pilotage des livraisons tontine de fin d'année (gestionnaire, administrateurs).
 * Charge les membres de la session et leurs demandes de sortie, puis délègue le calcul
 * à {@link TontineDeliveryBoardCalculator}. Les chiffres sont toujours agrégés côté serveur ;
 * seules les cartes de membres sont paginées.
 */
@Service
@RequiredArgsConstructor
public class TontineDeliveryBoardService {

    private static final int MAX_PAGE_SIZE = 100;

    private final TontineSessionRepository sessionRepository;
    private final TontineMemberRepository memberRepository;
    private final StockTontineRequestDeliveryLinkRepository linkRepository;
    private final UserService userService;

    @Transactional(readOnly = true)
    public TontineDeliveryBoardSummaryDto summary(Integer year, String commercial, String locality) {
        return summary(year, commercial, locality, false);
    }

    /** Résumé avec toutes les demandes de sortie et tous les articles, pour les exports. */
    @Transactional(readOnly = true)
    public TontineDeliveryBoardSummaryDto fullSummary(Integer year, String commercial, String locality) {
        return summary(year, commercial, locality, true);
    }

    private TontineDeliveryBoardSummaryDto summary(Integer year, String commercial, String locality, boolean full) {
        int resolvedYear = resolveYear(year);
        TontineSession session = findSession(resolvedYear);
        String commercialFilter = resolveCommercial(commercial);

        List<Classified> byCommercial = load(resolvedYear, commercialFilter);
        List<String> localities = localitiesOf(byCommercial);
        List<Classified> scoped = byCommercial.stream().filter(localityFilter(locality)).toList();
        var items = memberRepository.findBoardItemRows(resolvedYear, State.ENABLED);
        return TontineDeliveryBoardCalculator.summarize(resolvedYear, session.getStatus().name(),
                commercialFilter, localities, scoped, items, LocalDate.now(),
                full ? Integer.MAX_VALUE : TontineDeliveryBoardCalculator.TOP_REQUESTS,
                full ? Integer.MAX_VALUE : TontineDeliveryBoardCalculator.TOP_ARTICLES);
    }

    @Transactional(readOnly = true)
    public Page<TontineDeliveryBoardMemberDto> members(Integer year, String stage, String commercial,
                                                       String locality, String search,
                                                       LocalDate plannedFrom, LocalDate plannedTo,
                                                       Pageable pageable) {
        LocalDate today = LocalDate.now();
        List<Classified> matching = matching(year, stage, commercial, locality, search, plannedFrom, plannedTo, today);

        int size = Math.min(Math.max(pageable.getPageSize(), 1), MAX_PAGE_SIZE);
        int from = (int) Math.min((long) Math.max(pageable.getPageNumber(), 0) * size, matching.size());
        int to = Math.min(from + size, matching.size());
        List<TontineDeliveryBoardMemberDto> content = matching.subList(from, to).stream()
                .map(m -> TontineDeliveryBoardCalculator.toDto(m, today))
                .toList();
        return new PageImpl<>(content, org.springframework.data.domain.PageRequest.of(
                Math.max(pageable.getPageNumber(), 0), size), matching.size());
    }

    /** Tous les membres correspondant aux filtres, sans pagination (exports PDF). */
    @Transactional(readOnly = true)
    public List<TontineDeliveryBoardMemberDto> exportMembers(Integer year, String stage, String commercial,
                                                             String locality, String search,
                                                             LocalDate plannedFrom, LocalDate plannedTo) {
        LocalDate today = LocalDate.now();
        return matching(year, stage, commercial, locality, search, plannedFrom, plannedTo, today).stream()
                .map(m -> TontineDeliveryBoardCalculator.toDto(m, today))
                .toList();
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
        var rows = memberRepository.findBoardMemberRows(year, State.ENABLED).stream()
                .filter(r -> commercial == null || commercial.equalsIgnoreCase(trim(r.commercial())))
                .toList();
        var links = linkRepository.findBoardLinkRows(year);
        return TontineDeliveryBoardCalculator.classify(rows, links);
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
        return year != null ? year : LocalDate.now().getYear();
    }

    /** Un commercial ne voit que ses membres, même si le droit du board lui était accordé. */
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

    private static String trim(String text) {
        return text == null || text.isBlank() ? null : text.trim();
    }
}
