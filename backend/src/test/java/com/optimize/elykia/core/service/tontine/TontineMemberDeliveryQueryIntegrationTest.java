package com.optimize.elykia.core.service.tontine;

import com.optimize.common.entities.enums.State;
import com.optimize.elykia.core.enumaration.TontineMemberDeliveryStatus;
import com.optimize.elykia.core.repository.TontineMemberRepository;
import com.optimize.elykia.core.support.IntegrationTestSupport;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.JpaSort;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * Hibernate valide les requêtes qui joignent {@code TontineMember.delivery}
 * (collection, commandes non annulées). L'ancien tri {@code delivery.deliveryDate}
 * produisait un 500 : chemin pluriel.
 */
@SpringBootTest
@ActiveProfiles("test")
@Transactional
class TontineMemberDeliveryQueryIntegrationTest extends IntegrationTestSupport {

    @Autowired
    private TontineMemberRepository memberRepository;

    @Test
    void memberListSortedByTheOpenDeliveryDateIsAcceptedByHibernate() {
        var page = memberRepository.findMembersDto(
                2026, "COM011", TontineMemberDeliveryStatus.DELIVERED, null, null, false,
                PageRequest.of(0, 5, JpaSort.unsafe(
                        org.springframework.data.domain.Sort.Direction.DESC, "d.deliveryDate")));
        assertNotNull(page);
    }

    @Test
    void memberSearchAndDeliveryBoardQueriesAreAcceptedByHibernate() {
        assertNotNull(memberRepository.findMembersDtoWithSearch(
                2026, "COM011", "a", null, null, null, false, PageRequest.of(0, 5)));
        assertNotNull(memberRepository.findBoardMemberRows(2026, State.ENABLED));
        assertNotNull(memberRepository.findBoardItemRows(2026, State.ENABLED));
    }

    @Test
    void sortingThePluralDeliveryPathIsRejectedByHibernate() {
        var pageable = PageRequest.of(0, 5, Sort.by(Sort.Direction.DESC, "delivery.deliveryDate"));
        assertThrows(RuntimeException.class, () -> memberRepository.findMembersDto(
                2026, "COM011", TontineMemberDeliveryStatus.DELIVERED, null, null, false, pageable));
    }
}
