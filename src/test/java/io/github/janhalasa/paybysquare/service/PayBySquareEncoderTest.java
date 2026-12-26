package io.github.janhalasa.paybysquare.service;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;

public class PayBySquareEncoderTest {

    @Test
    void givenDataOverSizeLimit_whenEncoded_thenRejected() {
        PayBySquareEncoder encoder = new PayBySquareEncoder();
        int maxDataBytes = 65535 - 4; // 4 bytes are used by the checksum

        assertDoesNotThrow(() -> encoder.encode("x".repeat(maxDataBytes)));
        assertThrows(IllegalArgumentException.class, () -> encoder.encode("x".repeat(maxDataBytes + 1)));
        // The limit is in bytes, not characters
        assertThrows(IllegalArgumentException.class, () -> encoder.encode("á".repeat(maxDataBytes / 2 + 1)));
    }
}
