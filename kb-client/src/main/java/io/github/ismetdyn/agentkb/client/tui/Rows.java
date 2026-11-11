package io.github.ismetdyn.agentkb.client.tui;

import java.util.List;
import java.util.function.Function;
import org.jspecify.annotations.Nullable;

/**
 * The list of a review screen: the rows of the latest answer, how many more the server left out,
 * the selection and the detail line the keys are at (the first one shown, or on the stale screen
 * the chosen fact). Only the answer of the request asked for last is shown.
 */
final class Rows<T> {

    private final Function<T, String> id;
    private long latest;
    private List<T> items = List.of();
    private int more;
    private int at;
    private int line;

    /** {@code id} keeps the selection on its row when the list comes again. */
    Rows(Function<T, String> id) {
        this.id = id;
    }

    List<T> items() {
        return items;
    }

    int more() {
        return more;
    }

    int at() {
        return at;
    }

    int line() {
        return line;
    }

    @Nullable T selected() {
        return items.isEmpty() ? null : items.get(at);
    }

    /** Request {@code seq} is the one whose answer is shown. */
    void ask(long seq) {
        latest = seq;
    }

    boolean isLatest(long seq) {
        return seq == latest;
    }

    /**
     * Shows the answer to {@code seq} if it is the latest; the selection stays on its row if that
     * is still there, else goes to the first.
     *
     * @return whether it was shown
     */
    boolean show(long seq, List<T> rows, int left) {
        if (!isLatest(seq)) {
            return false;
        }
        T kept = selected();
        int selected = -1;
        for (int i = 0; kept != null && selected < 0 && i < rows.size(); i++) {
            if (id.apply(rows.get(i)).equals(id.apply(kept))) {
                selected = i;
            }
        }
        items = List.copyOf(rows);
        more = left;
        if (selected < 0) {
            selected = 0;
            line = 0;
        }
        at = selected;
        return true;
    }

    /** Moves the selection; the detail of another row starts at its top. */
    void move(int step) {
        if (items.isEmpty()) {
            return;
        }
        int next = Math.clamp((long) at + step, 0, items.size() - 1);
        if (next != at) {
            at = next;
            line = 0;
        }
    }

    /** Moves the detail line within {@code lines}. */
    void scroll(int step, int lines) {
        line = Math.clamp((long) line + step, 0, Math.max(0, lines - 1));
    }
}
