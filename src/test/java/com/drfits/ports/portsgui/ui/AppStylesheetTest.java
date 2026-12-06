package com.drfits.ports.portsgui.ui;

import com.drfits.ports.portsgui.core.FontStack;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The stylesheet names tokens, never families; the seam substitutes them once. */
class AppStylesheetTest {

    private static final FontStack.Families FAMILIES =
            new FontStack.Families("Helvetica Neue", "Menlo");

    @Test
    void appCssDeclaresNoLiteralFamily() {
        String css = AppStylesheet.source();
        int declarations = count(css, "-fx-font-family:");

        assertFalse(css.contains("SF Mono"), "dead mono literal left in app.css");
        assertFalse(css.contains("Menlo"), "hard-coded Menlo left in app.css");
        assertFalse(css.contains("Helvetica"), "hard-coded UI face left in app.css");
        assertFalse(css.contains("\"System\""), "hard-coded System left in app.css");
        assertEquals(1, count(css, "-fx-font-family: " + AppStylesheet.UI_TOKEN + ";"),
                "exactly one UI family declaration");
        assertEquals(declarations, count(css, AppStylesheet.UI_TOKEN)
                + count(css, AppStylesheet.MONO_TOKEN), "every family declaration is a token");
        assertTrue(declarations >= 21, "UI root plus the mono rules");
        assertEquals(1, count(css, "-fx-font-smoothing-type"), "smoothing is requested exactly once");
        assertTrue(css.contains("-fx-font-smoothing-type: gray;"), "gray smoothing requested");
    }

    @Test
    void monoClassUsesTheMonoToken() {
        String css = AppStylesheet.source();
        int start = css.indexOf(".mono {");
        assertTrue(start >= 0, "the mono class rule exists for technical values");
        int end = css.indexOf('}', start);
        assertTrue(end > start, "mono rule is closed");
        String rule = css.substring(start, end);
        assertTrue(rule.contains("-fx-font-family: " + AppStylesheet.MONO_TOKEN + ";"),
                "the mono class resolves through the mono token: " + rule);
    }

    @Test
    void renderSubstitutesBothTokensWithQuotedFamilies() {
        String rendered = AppStylesheet.render(AppStylesheet.source(), FAMILIES);

        assertFalse(rendered.contains(AppStylesheet.UI_TOKEN), "UI token left unresolved");
        assertFalse(rendered.contains(AppStylesheet.MONO_TOKEN), "mono token left unresolved");
        assertTrue(rendered.contains("-fx-font-family: \"Helvetica Neue\";"));
        assertTrue(rendered.contains("-fx-font-family: \"Menlo\";"));
    }

    @Test
    void renderEscapesQuotesAndShipsADataUri() {
        String rendered = AppStylesheet.render("a{ -fx-font-family: __ui_font__; }",
                new FontStack.Families("Odd\"Family", "Mono"));

        assertTrue(rendered.contains("\"Odd\\\"Family\""), rendered);
        assertTrue(AppStylesheet.dataUri(rendered).startsWith("data:text/css;base64,"));
    }

    @Test
    void stylesheetCarriesNoCornerCloseRule() {
        assertFalse(AppStylesheet.source().contains(".modal-close"),
                "the retired header close rule is gone (#114)");
    }

    private static int count(String text, String needle) {
        int total = 0;
        for (int index = text.indexOf(needle); index >= 0; index = text.indexOf(needle, index + 1)) {
            total++;
        }
        return total;
    }
}
