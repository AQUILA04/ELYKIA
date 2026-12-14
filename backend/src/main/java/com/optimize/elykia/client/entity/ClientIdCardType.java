package com.optimize.elykia.client.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

/**
 * Type de pièce d'identité accepté et format attendu (RG-03, Q-02).
 */
@Entity
@Table(name = "client_id_card_type")
@Getter
@Setter
public class ClientIdCardType {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "code", nullable = false, unique = true, length = 50)
    private String code;

    @Column(name = "label", nullable = false, length = 120)
    private String label;

    @Column(name = "regex_pattern", nullable = false, length = 255)
    private String regexPattern = "^[A-Za-z0-9\\-\\/ ]{6,26}$";

    @Column(name = "min_length", nullable = false)
    private int minLength = 6;

    @Column(name = "max_length", nullable = false)
    private int maxLength = 26;

    @Column(name = "active", nullable = false)
    private boolean active = true;
}
