package com.optimize.elykia.customer.web.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class CustomerOrderItemRequest {
    @NotBlank
    private String articleId;

    @NotNull
    @Positive
    private Integer quantity;

    private Long substitutedFromArticleId;
}
