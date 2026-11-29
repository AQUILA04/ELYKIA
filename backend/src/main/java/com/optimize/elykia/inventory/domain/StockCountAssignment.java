package com.optimize.elykia.inventory.domain;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "stock_count_assignment")
@Getter
@Setter
@NoArgsConstructor
public class StockCountAssignment {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "count_id", nullable = false)
    private Long countId;

    @Column(name = "username", nullable = false, length = 100)
    private String username;

    @Column(name = "role_type", nullable = false, length = 30)
    private String roleType = "FIRST_COUNTER";
}
