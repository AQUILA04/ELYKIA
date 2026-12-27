/**
 * Mobile Sync Engine v2 — synchronisation incrémentale (Change Log monotone PostgreSQL),
 * identité universelle immuable {@code sync_uid} (sans {@code id_mappings} ni PK rewriting),
 * push batch idempotent ({@code mobile_mutation_receipt}) et merge automatique par champ.
 */
@org.springframework.modulith.ApplicationModule(
        id = "mobilesync",
        displayName = "Mobile Sync Engine v2",
        type = org.springframework.modulith.ApplicationModule.Type.CLOSED,
        allowedDependencies = {
                "entities",
                "securities",
                "shared",
                "client",
                "organization",
                "inventory",
                "sale",
                "tontine",
                "carnet",
                "commercialstock :: api"
        }
)
package com.optimize.elykia.mobilesync;
