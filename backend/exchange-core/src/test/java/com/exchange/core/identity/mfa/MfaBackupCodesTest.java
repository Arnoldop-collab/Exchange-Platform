package com.exchange.core.identity.mfa;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashSet;
import java.util.List;
import org.junit.jupiter.api.Test;

class MfaBackupCodesTest {

    @Test
    void generatesUniqueDisplayCodes() {
        List<String> codes = MfaBackupCodes.generate(8);
        assertEquals(8, codes.size());
        assertEquals(8, new HashSet<>(codes).size());
        for (String c : codes) {
            assertTrue(c.matches("[A-Z0-9]{4}-[A-Z0-9]{4}"), c);
        }
    }

    @Test
    void normalizeStripsHyphenAndCase() {
        assertEquals("ABCD1234", MfaBackupCodes.normalize("abcd-1234"));
        assertEquals("ABCD-1234", MfaBackupCodes.display("abcd1234"));
    }
}
