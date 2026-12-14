package com.optimize.elykia.core.util;

import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

import static org.assertj.core.api.Assertions.assertThat;

class StablePageableTest {

    @Test
    void addsIdWhenUnsorted() {
        Pageable result = StablePageable.withIdTieBreaker(PageRequest.of(2, 20));
        assertThat(result.getPageNumber()).isEqualTo(2);
        assertThat(result.getPageSize()).isEqualTo(20);
        assertThat(result.getSort()).isEqualTo(Sort.by(Sort.Order.asc("id")));
    }

    @Test
    void keepsPrimarySortAndAppendsId() {
        Pageable result = StablePageable.withIdTieBreaker(PageRequest.of(0, 20, Sort.by(Sort.Order.desc("registrationDate"))));
        assertThat(result.getSort()).isEqualTo(Sort.by(Sort.Order.desc("registrationDate"), Sort.Order.asc("id")));
    }

    @Test
    void leavesPageableAlreadySortedById() {
        Pageable input = PageRequest.of(0, 20, Sort.by(Sort.Order.desc("id")));
        assertThat(StablePageable.withIdTieBreaker(input)).isSameAs(input);
    }

    @Test
    void leavesUnpagedAndNullUntouched() {
        assertThat(StablePageable.withIdTieBreaker(Pageable.unpaged())).isEqualTo(Pageable.unpaged());
        assertThat(StablePageable.withIdTieBreaker(null)).isNull();
    }
}
