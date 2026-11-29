package com.optimize.elykia.shared.web;

import org.springframework.data.domain.Page;

import java.util.List;

/**
 * Enveloppe de pagination explicite alignée sur le format {@code VIA_DTO} de Spring Data :
 * {@code { content, page: { size, number, totalElements, totalPages } }}.
 */
public record PageResponse<T>(List<T> content, PageMetadata page) {

    public record PageMetadata(int size, int number, long totalElements, int totalPages) {
    }

    public static <T> PageResponse<T> of(Page<T> page) {
        return new PageResponse<>(
                page.getContent(),
                new PageMetadata(
                        page.getSize(),
                        page.getNumber(),
                        page.getTotalElements(),
                        page.getTotalPages()));
    }

    public static <T> PageResponse<T> empty(int size) {
        return new PageResponse<>(List.of(), new PageMetadata(size, 0, 0, 0));
    }
}
