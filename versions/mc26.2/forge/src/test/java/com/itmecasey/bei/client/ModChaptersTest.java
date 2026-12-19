package com.itmecasey.bei.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;

class ModChaptersTest {
    @Test
    void bandsMergeConsecutiveModsAndSkipEmptyRows() {
        List<ModChapters.Band> bands = ModChapters.bands(List.of("minecraft", "minecraft", "bei", "", "create", "create", "create"));
        assertEquals(List.of(
                new ModChapters.Band("minecraft", 0, 1),
                new ModChapters.Band("bei", 2, 2),
                new ModChapters.Band("create", 4, 6)
        ), bands);
    }

    @Test
    void stickyAnchorTracksTopAndClampsAtBandBottom() {
        // Long band with plenty of room: pinned to bandTop + 4 + textWidth.
        assertEquals(10 + 4 + 40, ModChapters.stickyAnchor(10, 120, 40));
        // Band scrolling out of view: clamped so bottom of rotated text stays inside bandBottom - 3.
        assertEquals(40 - 3, ModChapters.stickyAnchor(10, 40, 40));
    }

    @Test
    void layoutShowsStickyBandAndScrollsCorrectly() {
        List<ModChapters.Band> bands = List.of(
                new ModChapters.Band("minecraft", 0, 9),
                new ModChapters.Band("create", 10, 19)
        );
        List<ModChapters.LabelPlacement> visible = ModChapters.layout(bands, 5, 10, 20, 18, s -> s.length() * 6);
        assertEquals(2, visible.size());
        assertEquals("minecraft", visible.get(0).band().mod());
        assertEquals(20, visible.get(0).bandTop());
        assertEquals(20 + 5 * 18, visible.get(0).bandBottom());
        assertTrue(visible.get(0).drawText());
        assertEquals("create", visible.get(1).band().mod());
        assertEquals(20 + 5 * 18, visible.get(1).bandTop());
        assertTrue(visible.get(1).drawText());
    }

    @Test
    void layoutFallsBackToTopBandWhenAllRowsAreInterleaved() {
        List<ModChapters.Band> bands = List.of(
                new ModChapters.Band("alpha_mod", 0, 0),
                new ModChapters.Band("beta_mod", 1, 1),
                new ModChapters.Band("gamma_mod", 2, 2)
        );
        List<ModChapters.LabelPlacement> visible = ModChapters.layout(bands, 0, 3, 10, 18, s -> 60);
        assertEquals(3, visible.size());
        assertTrue(visible.get(0).drawText());
        assertFalse(visible.get(1).drawText());
        assertFalse(visible.get(2).drawText());
    }

    @Test
    void truncateShortensWithEllipsis() {
        String result = ModChapters.truncate("Applied Energistics 2", 60, s -> s.length() * 6);
        assertTrue(result.endsWith("…"));
        assertTrue(result.length() * 6 <= 60);
        assertEquals("Iron", ModChapters.truncate("Iron", 60, s -> s.length() * 6));
    }
}
