package com.optimize.elykia.mobilesync.domain;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Locale;
import java.util.UUID;

/**
 * Implémentation Java strictement identique au bit près à la fonction PostgreSQL
 * {@code public.elykia_legacy_sync_uid(p_entity_type TEXT, p_server_id BIGINT)}
 * et au helper TypeScript mobile {@code legacySyncUid(entityType, serverId)}.
 */
public final class SyncUidCodec {

    private static final String PREFIX = "elykia:sync:v2:";

    private SyncUidCodec() {
    }

    public static UUID legacySyncUid(String entityType, long serverId) {
        if (entityType == null || entityType.isBlank()) {
            throw new IllegalArgumentException("entityType is required");
        }
        String input = PREFIX + entityType.trim().toLowerCase(Locale.ROOT) + ":" + serverId;
        String hex = md5Hex(input);
        int variantByte = Integer.parseInt(hex.substring(16, 18), 16);
        int rfcVariant = (variantByte & 0x3F) | 0x80;
        String variantHex = String.format("%02x", rfcVariant);
        String formatted = hex.substring(0, 8) + "-"
                + hex.substring(8, 12) + "-"
                + "5" + hex.substring(13, 16) + "-"
                + variantHex + hex.substring(18, 20) + "-"
                + hex.substring(20, 32);
        return UUID.fromString(formatted);
    }

    public static UUID legacySyncUid(SyncEntityType entityType, long serverId) {
        return legacySyncUid(entityType.name(), serverId);
    }

    private static String md5Hex(String value) {
        try {
            MessageDigest md = MessageDigest.getInstance("MD5");
            byte[] digest = md.digest(value.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("MD5 algorithm unavailable", e);
        }
    }
}
