package com.optimize.elykia.shared.storage;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/** Fichier en attente de dépôt dans MinIO, lisible par toutes les instances. */
@Entity
@Table(name = "file_spool")
@Getter
@NoArgsConstructor
@AllArgsConstructor
public class SpooledFile {

    @Id
    @Column(length = 64)
    private String ref;

    @Column(nullable = false, columnDefinition = "bytea")
    private byte[] content;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;
}
