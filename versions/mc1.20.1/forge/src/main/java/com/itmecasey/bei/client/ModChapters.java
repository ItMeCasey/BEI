package com.itmecasey.bei.client;

import java.util.ArrayList;
import java.util.List;
import java.util.function.ToIntFunction;

/**
 * Pure geometry helper for the vertical mod chapter rail on the left edge of the ingredient list.
 * Groups consecutive rows sharing the same mod id into bands and positions sticky rotated labels.
 */
public final class ModChapters {
    /** A contiguous range of rows belonging to the same mod (inclusive start and end). */
    public record Band(String mod, int startRow, int endRow) {
        public int rowCount() {
            return endRow - startRow + 1;
        }
    }

    /** Where one band's rail segment and rotated label sit in screen coordinates. */
    public record LabelPlacement(Band band, int bandTop, int bandBottom, int textAnchorY, boolean drawText) {
    }

    private ModChapters() {
    }

    /** Merges consecutive equal non-empty mod ids into contiguous bands. */
    public static List<Band> bands(List<String> rowMods) {
        List<Band> out = new ArrayList<>();
        if (rowMods == null || rowMods.isEmpty()) {
            return out;
        }
        String current = null;
        int start = 0;
        for (int i = 0; i < rowMods.size(); i++) {
            String mod = rowMods.get(i);
            if (mod == null || mod.isEmpty()) {
                if (current != null) {
                    out.add(new Band(current, start, i - 1));
                    current = null;
                }
                continue;
            }
            if (!mod.equals(current)) {
                if (current != null) {
                    out.add(new Band(current, start, i - 1));
                }
                current = mod;
                start = i;
            }
        }
        if (current != null) {
            out.add(new Band(current, start, rowMods.size() - 1));
        }
        return out;
    }

    /**
     * Computes visible band spans and sticky bottom-to-top anchor Y coordinates for {@code -90°} rotated text.
     * When a list is heavily interleaved (for example sorted by name) and no visible band is tall enough for a label,
     * the first visible band is pinned so the top mod remains readable.
     */
    public static List<LabelPlacement> layout(List<Band> bands, int viewStartRow, int visibleRows, int gridY, int cellH,
                                              ToIntFunction<String> textWidth) {
        List<LabelPlacement> out = new ArrayList<>();
        if (bands == null || bands.isEmpty() || visibleRows <= 0 || cellH <= 0) {
            return out;
        }
        int viewEndRow = viewStartRow + visibleRows - 1;
        boolean anyText = false;
        for (Band band : bands) {
            if (band.endRow() < viewStartRow) {
                continue;
            }
            if (band.startRow() > viewEndRow) {
                break;
            }
            int bandTop = gridY + (Math.max(band.startRow(), viewStartRow) - viewStartRow) * cellH;
            int bandBottom = gridY + (Math.min(band.endRow(), viewEndRow) + 1 - viewStartRow) * cellH;
            int spanH = bandBottom - bandTop;
            int tw = Math.max(0, textWidth.applyAsInt(band.mod()));
            int anchorY = stickyAnchor(bandTop, bandBottom, tw);
            boolean drawText = spanH >= 14 && (band.endRow() > band.startRow() || tw + 6 <= spanH);
            if (drawText) {
                anyText = true;
            }
            out.add(new LabelPlacement(band, bandTop, bandBottom, anchorY, drawText));
        }
        if (!anyText && !out.isEmpty()) {
            LabelPlacement first = out.get(0);
            int tw = Math.max(0, textWidth.applyAsInt(first.band().mod()));
            int fullBottom = gridY + visibleRows * cellH;
            out.set(0, new LabelPlacement(first.band(), gridY, fullBottom, stickyAnchor(gridY, fullBottom, tw), true));
        }
        return out;
    }

    /** Bottom Y anchor for {@code -90°} rotated text reading bottom-to-top, sticky to {@code bandTop + 4}. */
    public static int stickyAnchor(int bandTop, int bandBottom, int textWidth) {
        return Math.min(bandTop + 4 + textWidth, bandBottom - 3);
    }

    /** Truncates {@code text} with an ellipsis if it exceeds {@code maxWidth}. */
    public static String truncate(String text, int maxWidth, ToIntFunction<String> width) {
        if (text == null || text.isEmpty() || width.applyAsInt(text) <= maxWidth) {
            return text == null ? "" : text;
        }
        String ellipsis = "…";
        int ellW = width.applyAsInt(ellipsis);
        if (maxWidth <= ellW) {
            return ellipsis;
        }
        int end = text.length();
        while (end > 1 && width.applyAsInt(text.substring(0, end)) + ellW > maxWidth) {
            end--;
        }
        return text.substring(0, end) + ellipsis;
    }

    /** The dominant mod id for each row (the first non-fluid item, or the first cell in the row). */
    public static String rowMod(List<Groups.Cell> list, int rowStart, int rowEnd) {
        if (rowStart >= list.size()) {
            return "";
        }
        int limit = Math.min(list.size(), rowEnd);
        String fallback = "";
        for (int i = rowStart; i < limit; i++) {
            Groups.Cell cell = list.get(i);
            String mod = cell.isGroup() ? (cell.group().members.isEmpty() ? "" : cell.group().members.get(0).mod) : cell.item().mod;
            if (mod != null && !mod.isEmpty()) {
                return mod;
            }
        }
        return fallback;
    }
}
