package com.drfits.ports.portsgui.ui.toast;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Queue policy (#85): three slots, replace by key, drop the oldest; no JavaFX toolkit needed. */
class ToastQueueTest {

    private static ToastSpec toast(String key, String text) {
        return ToastSpec.toast(ToastKind.INFO, key, text);
    }

    @Test
    void fourthKeyEvictsTheOldestAtCapacity() {
        ToastQueue queue = new ToastQueue();
        queue.push(toast("a", "one"));
        queue.push(toast("b", "two"));
        queue.push(toast("c", "three"));

        ToastQueue.PushResult result = queue.push(toast("d", "four"));

        assertFalse(result.replaced());
        assertEquals("a", result.evicted().key());
        assertEquals(List.of("b", "c", "d"), keys(queue));
    }

    @Test
    void sameKeyReplacesInPlaceAndNeverGrows() {
        ToastQueue queue = new ToastQueue();
        queue.push(toast("a", "one"));
        queue.push(toast("b", "two"));

        ToastQueue.PushResult result = queue.push(toast("a", "one again"));

        assertTrue(result.replaced());
        assertFalse(result.evictedAnything());
        assertEquals(2, queue.size());
        assertEquals(List.of("a", "b"), keys(queue));
        assertEquals("one again", queue.find("a").orElseThrow().text());
    }

    @Test
    void progressIsReplacedByItsCompletionUnderTheSameKey() {
        ToastQueue queue = new ToastQueue();
        queue.push(ToastSpec.progress("update-check", "Checking…"));

        queue.push(ToastSpec.toast(ToastKind.SUCCESS, "update-check", "Up to date"));

        assertEquals(1, queue.size());
        ToastSpec settled = queue.find("update-check").orElseThrow();
        assertEquals(ToastKind.SUCCESS, settled.kind());
        assertFalse(settled.sticky());
    }

    @Test
    void removeAndClearAreBounded() {
        ToastQueue queue = new ToastQueue();
        queue.push(toast("a", "one"));
        queue.push(ToastSpec.progress("spin", "Checking…"));

        assertTrue(queue.remove("a").isPresent());
        assertTrue(queue.find("spin").orElseThrow().sticky());
        assertEquals(1, queue.size());

        queue.clear();
        assertEquals(0, queue.size());
        assertTrue(queue.remove("spin").isEmpty());
    }

    @Test
    void specNormalizesTextAndRejectsBlankKeys() {
        ToastSpec spec = ToastSpec.toast(ToastKind.WARNING, "key", "  a\n b  ");

        assertEquals("a b", spec.text());
        assertFalse(spec.sticky());
        assertThrows(IllegalArgumentException.class,
                () -> ToastSpec.toast(ToastKind.ERROR, " ", "boom"));
        assertTrue(ToastSpec.progress("key", "x").sticky());
    }

    private static List<String> keys(ToastQueue queue) {
        return queue.specs().stream().map(ToastSpec::key).toList();
    }
}
