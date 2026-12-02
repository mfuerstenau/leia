package io.github.mfuerstenau.leia.tui.search;

import dev.tamboui.layout.Rect;
import dev.tamboui.terminal.Frame;
import dev.tamboui.widgets.table.Table;
import dev.tamboui.widgets.table.TableState;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * The scroll of each list the search screen's views showed, as the first row shown among all of the
 * list's rows, by the list's kind and id (ADR 0141): a list the session replaces starts at the top,
 * and one a mark brings back is where it was.
 */
final class Scrolls {

    /** How many lists' scrolls are kept. */
    private static final int SCROLLS = 64;

    private final Map<String, Integer> scrolls = new LinkedHashMap<>(16, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, Integer> eldest) {
            return size() > SCROLLS;
        }
    };

    /**
     * Draws {@code table}, a window of a list's rows from {@code offset} on, with row {@code selected}
     * of the window selected, where the list {@code key} was scrolled to last.
     */
    void render(Frame frame, Rect area, Table table, String key, int offset, int selected) {
        TableState state = new TableState();
        state.setOffset(Math.max(0, scrolls.getOrDefault(key, 0) - offset));
        state.select(selected);
        frame.renderStatefulWidget(table, area, state);
        scrolls.put(key, state.offset() + offset);
    }
}
