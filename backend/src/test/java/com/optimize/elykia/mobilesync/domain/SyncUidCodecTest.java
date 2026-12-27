package com.optimize.elykia.mobilesync.domain;

import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class SyncUidCodecTest {

    @Test
    void legacySyncUidIsDeterministicAndRfc4122Compliant() {
        UUID u1 = SyncUidCodec.legacySyncUid(SyncEntityType.CLIENT, 42L);
        UUID u2 = SyncUidCodec.legacySyncUid("client", 42L);
        UUID u3 = SyncUidCodec.legacySyncUid(SyncEntityType.CLIENT, 43L);

        assertThat(u1).isEqualTo(u2);
        assertThat(u1).isNotEqualTo(u3);
        assertThat(u1.version()).isEqualTo(5);
        assertThat(u1.variant()).isEqualTo(2);
        // Parité exacte au bit près avec PostgreSQL V134 et mobile/uid.util.ts
        assertThat(u1.toString()).isEqualTo("e8aa2aa9-ad86-5036-98bc-7aed60221183");
        assertThat(SyncUidCodec.legacySyncUid(SyncEntityType.DISTRIBUTION, 999L).toString())
                .isEqualTo("22c28d66-2b00-5186-857e-530233eb3ac2");
    }
}
