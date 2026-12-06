package com.drfits.ports.portsgui;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** The template-image property must be true before AWT starts, and repeating is harmless. */
class LauncherTest {

    private final String previous = System.getProperty(Launcher.TEMPLATE_IMAGES_PROPERTY);
    private final String previousLcdText = System.getProperty(Launcher.LCD_TEXT_PROPERTY);

    @AfterEach
    void restore() {
        if (previous == null) {
            System.clearProperty(Launcher.TEMPLATE_IMAGES_PROPERTY);
        } else {
            System.setProperty(Launcher.TEMPLATE_IMAGES_PROPERTY, previous);
        }
        if (previousLcdText == null) {
            System.clearProperty(Launcher.LCD_TEXT_PROPERTY);
        } else {
            System.setProperty(Launcher.LCD_TEXT_PROPERTY, previousLcdText);
        }
    }

    @Test
    void grayTextIsRequestedWhenTheUserChoseNothing() {
        System.clearProperty(Launcher.LCD_TEXT_PROPERTY);

        Launcher.preferGrayText();
        Launcher.preferGrayText();

        assertEquals("false", System.getProperty(Launcher.LCD_TEXT_PROPERTY));
    }

    @Test
    void aUserProvidedLcdSettingIsNotOverridden() {
        System.setProperty(Launcher.LCD_TEXT_PROPERTY, "true");

        Launcher.preferGrayText();

        assertEquals("true", System.getProperty(Launcher.LCD_TEXT_PROPERTY));
    }

    @Test
    void enablingTwiceLeavesThePropertyTrue() {
        Launcher.enableTemplateImages();
        Launcher.enableTemplateImages();

        assertEquals("true", System.getProperty(Launcher.TEMPLATE_IMAGES_PROPERTY));
    }

    @Test
    void anExistingSettingIsRaisedToTrue() {
        System.setProperty(Launcher.TEMPLATE_IMAGES_PROPERTY, "false");

        Launcher.enableTemplateImages();

        assertEquals("true", System.getProperty(Launcher.TEMPLATE_IMAGES_PROPERTY));
    }
}
