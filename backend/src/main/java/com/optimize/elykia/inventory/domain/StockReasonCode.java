package com.optimize.elykia.inventory.domain;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;
import java.time.ZoneOffset;

@Entity
@Table(name = "stock_reason_code")
@Getter
@Setter
@NoArgsConstructor
public class StockReasonCode {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "code", nullable = false, unique = true, length = 40)
    private String code;

    @Column(name = "label", nullable = false, length = 150)
    private String label;

    @Column(name = "direction", nullable = false, length = 10)
    private String direction = "BOTH";

    @Column(name = "imputable", nullable = false)
    private Boolean imputable = false;

    @Column(name = "approval_threshold")
    private Double approvalThreshold;

    @Column(name = "active", nullable = false)
    private Boolean active = true;

    @Column(name = "system_default", nullable = false)
    private Boolean systemDefault = false;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt = LocalDateTime.now(ZoneOffset.UTC);
}
