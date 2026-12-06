package com.drfits.ports.portsgui.ui.ports;

import com.drfits.ports.portsgui.ui.I18n;
import com.drfits.ports.portsgui.ui.toast.ToastKind;
import org.junit.jupiter.api.Test;

import java.util.Locale;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** #117: the named Check for Updates result and the one-prefix helper. */
class UpdateCheckResultTextTest {

    private final I18n i18n = new I18n(Locale.ENGLISH);

    @Test
    void threeNamesAreListedAlphabetically() {
        UpdateCheckResultText.Result result = UpdateCheckResultText.message(i18n, Map.of(
                "openssl3@3.5.0_0", "3.5.1_0",
                "nodejs22@22.11.0_0", "22.12.0_0",
                "docker@28.0.0_0", "28.0.1_0"));

        assertEquals("3 updates available: docker, nodejs22, openssl3", result.text());
        assertEquals(ToastKind.WARNING, result.kind());
    }

    @Test
    void moreThanThreeNamesAddsTheRemainderCount() {
        UpdateCheckResultText.Result result = UpdateCheckResultText.message(i18n, Map.of(
                "openssl3@3.5.0_0", "3.5.1_0",
                "nodejs22@22.11.0_0", "22.12.0_0",
                "docker@28.0.0_0", "28.0.1_0",
                "wget@1.24.5_0", "1.25.0_0",
                "ripgrep@14.1.0_0", "14.1.1_0"));

        assertEquals("5 updates available: docker, nodejs22, openssl3, and 2 more",
                result.text());
        assertEquals(ToastKind.WARNING, result.kind());
    }

    @Test
    void zeroUpdatesReadsAsSuccess() {
        UpdateCheckResultText.Result result = UpdateCheckResultText.message(i18n, Map.of());

        assertEquals("All ports are up to date", result.text());
        assertEquals(ToastKind.SUCCESS, result.kind());
    }

    @Test
    void duplicateVersionsCollapseToOneName() {
        UpdateCheckResultText.Result result = UpdateCheckResultText.message(i18n, Map.of(
                "zlib@1.3.1_0", "1.3.2_0",
                "zlib@1.3.0_0", "1.3.2_0"));

        assertEquals("1 updates available: zlib", result.text());
    }

    @Test
    void messageFollowsTheActiveLocale() {
        i18n.setLocale(Locale.GERMAN);

        UpdateCheckResultText.Result result = UpdateCheckResultText.message(i18n, Map.of());

        assertEquals("Alle Ports sind aktuell", result.text());
    }

    @Test
    void prefixIsTheParentOfTheBinDirectory() {
        assertEquals("/usr/local", SyncConsentDialog.prefixOf("/usr/local/bin/port"));
        assertEquals("/opt/local", SyncConsentDialog.prefixOf("/opt/local/bin/port"));
        assertEquals("", SyncConsentDialog.prefixOf("port"));
        assertEquals("", SyncConsentDialog.prefixOf(""));
        assertEquals("", SyncConsentDialog.prefixOf(null));
    }
}
