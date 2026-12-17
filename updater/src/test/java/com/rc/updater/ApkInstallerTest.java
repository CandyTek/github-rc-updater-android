package com.rc.updater;

import org.junit.Test;

import static org.junit.Assert.*;

public class ApkInstallerTest {
    @Test public void readsLiteralDebugFlags() throws Exception {
        assertTrue(ApkInstaller.debugValue("true"));
        assertFalse(ApkInstaller.debugValue("false"));
    }

    @Test public void refusesAmbiguousDebugFlags() {
        for (String value : new String[] {null, "", "@bool/debug", "unknown"})
            assertThrows(ApkInstaller.Rejected.class, () -> ApkInstaller.debugValue(value));
    }
}
