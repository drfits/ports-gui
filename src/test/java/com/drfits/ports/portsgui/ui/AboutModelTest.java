package com.drfits.ports.portsgui.ui;

import com.drfits.ports.portsgui.config.Theme;
import com.drfits.ports.portsgui.core.LocaleCatalog;
import com.drfits.ports.portsgui.core.MacPortsStatus;
import com.drfits.ports.portsgui.core.Messages;
import com.drfits.ports.portsgui.core.OsPlatform;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.Properties;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Pure About projection: statuses, prefix derivation, host rows and version fallback. No toolkit. */
class AboutModelTest {

    private static final Path PREFIX_PORT = Path.of("/opt/local/bin/port");

    @Test
    void availableReportsVersionAndDetectedPrefix() {
        MacPortsStatus status = new MacPortsStatus.Available("2.12.7", PREFIX_PORT);

        assertEquals("2.12.7 at /opt/local", AboutModel.macPortsText(status));
        assertEquals("2.12.7 at /usr/local", AboutModel.macPortsText(
                new MacPortsStatus.Available("2.12.7", Path.of("/usr/local/bin/port"))));
    }

    @Test
    void blankVersionAndUnderivableExecutableStayHonest() {
        assertEquals("unknown at unknown",
                AboutModel.macPortsText(new MacPortsStatus.Available("  ", null)));
        assertEquals("unknown at unknown",
                AboutModel.macPortsText(new MacPortsStatus.Available(null,
                        Path.of("relative/port"))));
        assertEquals("2.12.7 at unknown",
                AboutModel.macPortsText(new MacPortsStatus.Available("2.12.7",
                        Path.of("/opt/local/bin/other"))));
    }

    @Test
    void aBrokenOrIncompleteTemplateHeadNeverThrows() {
        assertEquals("2.12.7 at {2}", Messages.english().format("{0} at {2}", "2.12.7"),
                "a missing argument stays literal, exactly like Messages.t");
        assertEquals("", Messages.english().format("{0,date,invalid}", "2.12.7"),
                "a broken pattern degrades to empty text, never an exception");
    }

    @Test
    void everyUnavailableStatusHasItsOwnText() {
        assertEquals("checking…", AboutModel.macPortsText(new MacPortsStatus.Checking()));
        assertEquals("not installed", AboutModel.macPortsText(new MacPortsStatus.NotFound()));
        assertEquals("error: boom", AboutModel.macPortsText(new MacPortsStatus.Failed("boom")));
    }

    @Test
    void aFailureIsFlattenedAndBoundedToOneLine() {
        String collapsed = AboutModel.macPortsText(
                new MacPortsStatus.Failed("first line\nsecond line"));
        assertFalse(collapsed.contains("\n"));

        String longMessage = "x".repeat(500);
        String bounded = AboutModel.macPortsText(new MacPortsStatus.Failed(longMessage));
        assertFalse(bounded.contains("\n"));
        assertTrue(bounded.length() <= "error: ".length() + 161, "error text must be bounded");
        assertTrue(bounded.endsWith("…"));
    }

    @Test
    void versionPrefersTheManifestThenPomThenDev() {
        Properties pom = new Properties();
        pom.setProperty("version", "0.1.0-SNAPSHOT");

        assertEquals("9.9.9", AboutModel.resolveVersion(" 9.9.9 ", pom));
        assertEquals("0.1.0-SNAPSHOT", AboutModel.resolveVersion(null, pom));
        assertEquals("0.1.0-SNAPSHOT", AboutModel.resolveVersion("  ", pom));
        assertEquals("dev", AboutModel.resolveVersion(null, new Properties()));
        assertEquals("dev", AboutModel.resolveVersion(null, null));
    }

    @Test
    void systemRowMapsTheHostArchitectureAndTrimsThePatchZero() {
        Properties apple = new Properties();
        apple.setProperty("os.version", "15.2.0");
        apple.setProperty("os.arch", "aarch64");
        assertEquals("macOS 15.2 · Apple silicon",
                AboutModel.systemText(OsPlatform.MAC, apple));

        Properties intel = new Properties();
        intel.setProperty("os.version", "14.5");
        intel.setProperty("os.arch", "x86_64");
        assertEquals("macOS 14.5 · Intel", AboutModel.systemText(OsPlatform.MAC, intel));

        Properties exotic = new Properties();
        exotic.setProperty("os.arch", "riscv64");
        assertEquals("macOS unknown · riscv64", AboutModel.systemText(OsPlatform.MAC, exotic));
    }

    @Test
    void missingSystemPropertiesRenderUnknown() {
        assertEquals("macOS unknown · unknown",
                AboutModel.systemText(OsPlatform.MAC, new Properties()));
        assertEquals("Linux unknown · unknown",
                AboutModel.systemText(OsPlatform.LINUX, new Properties()));
    }

    @Test
    void systemRowsFollowTheMessagesInstance() {
        Messages german = new Messages(Locale.GERMAN);

        assertEquals("macOS unbekannt · unbekannt",
                AboutModel.systemText(german, OsPlatform.MAC, new Properties()));
    }

    @Test
    void themeRowResolvesTheLocalizedLightOrDarkLabel() {
        Messages english = Messages.english();
        assertEquals("Light", AboutModel.themeText(english, Theme.LIGHT));
        assertEquals("Dark", AboutModel.themeText(english, Theme.DARK));
        assertEquals("Light", AboutModel.themeText(english, Theme.SYSTEM));
        assertEquals("Light", AboutModel.themeText(english, null));

        Messages german = new Messages(Locale.GERMAN);
        assertEquals("Hell", AboutModel.themeText(german, Theme.LIGHT));
        assertEquals("Dunkel", AboutModel.themeText(german, Theme.DARK));

        Messages russian = new Messages(Locale.forLanguageTag("ru"));
        assertEquals("Светлая", AboutModel.themeText(russian, Theme.SYSTEM));
        assertEquals("Тёмная", AboutModel.themeText(russian, Theme.DARK));
    }

    @Test
    void macPortsRowSplitsVersionAndPrefixForTheMonoSegment() {
        AboutModel.Row english = AboutModel.macPortsRow(Messages.english(),
                new MacPortsStatus.Available("2.12.7", PREFIX_PORT));

        assertEquals(new AboutModel.Row("MacPorts", "2.12.7 at ", "/opt/local", ""), english);
        assertEquals("2.12.7 at /opt/local", english.text());
        assertEquals("unknown at /opt/local", AboutModel.macPortsRow(Messages.english(),
                new MacPortsStatus.Available("  ", PREFIX_PORT)).text());

        AboutModel.Row japanese = AboutModel.macPortsRow(
                new Messages(Locale.JAPANESE),
                new MacPortsStatus.Available("2.12.7", PREFIX_PORT));
        assertEquals("）", japanese.tail());
        assertEquals("2.12.7（/opt/local）", japanese.text());

        AboutModel.Row noPrefix = AboutModel.macPortsRow(Messages.english(),
                new MacPortsStatus.Available("2.12.7", Path.of("relative/port")));
        assertEquals("", noPrefix.mono());
        assertEquals("2.12.7 at unknown", noPrefix.text());
    }

    @Test
    void captureBuildsEveryRowFromTheSnapshot() {
        Properties props = new Properties();
        props.setProperty("os.version", "14.5");
        props.setProperty("os.arch", "aarch64");

        AboutModel.Info info = AboutModel.capture(
                new MacPortsStatus.Available("2.12.7", PREFIX_PORT), OsPlatform.MAC, props,
                Theme.DARK);

        assertEquals("About Ports GUI", info.title());
        assertEquals("Ports GUI", info.name());
        assertFalse(info.version().isBlank());
        assertTrue(info.versionLine().startsWith("Version "));
        assertEquals(List.of(
                new AboutModel.Row("MacPorts", "2.12.7 at ", "/opt/local", ""),
                new AboutModel.Row("System", "macOS 14.5 · Apple silicon"),
                new AboutModel.Row("Theme", "Dark")), info.rows());
        assertTrue(info.note().startsWith("Ports GUI reads MacPorts read-only"));
        assertTrue(info.copyright().contains("© 2026 Evgeniy Fitsner"));
        assertEquals("Source code and releases on GitHub", info.repositoryLabel());
    }

    @Test
    void copyrightIsLocalizedInAllEightLocales() {
        String english = new Messages(Locale.ENGLISH).t("about.copyright");

        for (Locale locale : LocaleCatalog.SUPPORTED) {
            String text = new Messages(locale).t("about.copyright");
            assertFalse(text.isBlank(), locale.toString());
            assertTrue(text.contains("© 2026 Evgeniy Fitsner"), locale.toString());
            assertFalse(text.contains("{0}"), locale.toString());
        }
        assertNotEquals(english, new Messages(Locale.GERMAN).t("about.copyright"));
        assertNotEquals(english, new Messages(Locale.forLanguageTag("ru")).t("about.copyright"));
        assertNotEquals(english, new Messages(Locale.SIMPLIFIED_CHINESE).t("about.copyright"));
        assertNotEquals(english, new Messages(Locale.JAPANESE).t("about.copyright"));
    }
}
