package io.github.ismetdyn.agentkb.client.tui;

import static dev.tamboui.toolkit.Toolkit.column;
import static dev.tamboui.toolkit.Toolkit.row;
import static dev.tamboui.toolkit.Toolkit.text;

import dev.tamboui.layout.Rect;
import dev.tamboui.terminal.Frame;
import dev.tamboui.toolkit.element.Element;
import dev.tamboui.toolkit.element.RenderContext;
import dev.tamboui.toolkit.elements.TextElement;
import io.github.ismetdyn.agentkb.client.tui.Mode.Focus;
import io.github.ismetdyn.agentkb.client.tui.Mode.Screen;
import org.jspecify.annotations.Nullable;

/**
 * Draws a TuiState (noteapp layout, docs/CLIENTS.md §3): a status line, the list on the left and
 * the record on the right (Panels; ReviewPanels on a review screen), a message line and the key
 * hints of the focus; a form, a question, the help and the palette as a dialog over it (Dialogs).
 * It decides nothing.
 */
final class TuiView {

    static final String CURSOR = "▏";
    static final String GAP = "  ";
    // Status line, message line, hint line and the list panel's two borders.
    private static final int CHROME = 5;
    private static final int LIST_SHARE = 40;

    private TuiView() {}

    static void render(TuiState state, Frame frame) {
        Rect area = frame.area();
        int height = area.height() - CHROME;
        boolean records = state.mode.screen() == Screen.RECORDS;
        column(
                        status(state).length(1),
                        row(
                                        (records
                                                        ? Panels.list(state, height)
                                                        : ReviewPanels.list(state, height))
                                                .percent(LIST_SHARE),
                                        (records
                                                        ? Panels.detail(state)
                                                        : ReviewPanels.detail(state, height))
                                                .fill())
                                .fill(),
                        message(state).length(1),
                        text(hints(state)).dim().ellipsis().length(1))
                .render(frame, area, RenderContext.empty());
        Element dialog = Dialogs.over(state, area.width(), area.height());
        if (dialog != null) {
            dialog.render(frame, area, RenderContext.empty());
        }
    }

    private static TextElement status(TuiState state) {
        String server = "agentkb " + (state.mode.isServerUp() ? "● " : "○ unreachable ") + GAP;
        Screen screen = state.mode.screen();
        if (screen != Screen.RECORDS) {
            Activity activity = state.review.activity;
            String filter =
                    screen == Screen.ACTIVITY
                            ? GAP
                                    + "[source: "
                                    + shown(activity.source())
                                    + "]  [since: "
                                    + shown(activity.since())
                                    + "]"
                            : "";
            String query =
                    screen == Screen.CYPHER
                            ? GAP + "query: " + Keys.flat(state.review.lastQuery())
                            : "";
            return text(server + "[" + screen.label() + "]" + filter + query).bold().ellipsis();
        }
        String query = state.listing.query();
        boolean searching = state.mode.focus() == Focus.SEARCH;
        String search =
                searching || !query.isEmpty() ? "/ " + query + (searching ? CURSOR : "") : "";
        String type = state.listing.type();
        return text(server
                        + "[type: "
                        + (type == null ? "all" : Keys.flat(type))
                        + "]"
                        + GAP
                        + search)
                .bold()
                .ellipsis();
    }

    private static TextElement message(TuiState state) {
        String message = state.mode.message();
        TextElement line = text(message == null ? "" : Keys.flat(message)).ellipsis();
        return state.mode.isError() ? line.red() : line.green();
    }

    /** The keys of the focus; in the list and the detail, the screen's from the command table. */
    private static String hints(TuiState state) {
        return switch (state.mode.focus()) {
            case LIST, DETAIL -> browseHints(state.mode.screen(), state.mode.focus());
            case SEARCH -> "type to search  ↑↓ move  ↵ to the list  Esc clear/back  Ctrl+C quit";
            case FORM -> "Tab next field  ↑↓ pick from the schema  ↵ save  Esc cancel";
            case CONFIRM ->
                    (state.forms.question().note() == null ? "" : "type the note  ")
                            + "←→ choose  ↵ confirm  Esc cancel";
            case HELP -> "Esc close";
            case PALETTE -> "type to filter  ↑↓ choose  ↵ run  Esc close";
        };
    }

    private static String browseHints(Screen screen, Focus focus) {
        String move;
        if (focus == Focus.LIST) {
            move = screen == Screen.RECORDS ? "↑↓ move  " : "↑↓ move  Esc records  ";
        } else {
            move =
                    screen == Screen.STALE
                            ? "↑↓ choose the fact  Esc back  "
                            : "↑↓ scroll  Esc back  ";
        }
        return move + commandHints(screen);
    }

    /** The keyed commands of {@code screen} and of every screen. */
    private static String commandHints(Screen screen) {
        StringBuilder hints = new StringBuilder();
        for (Command command : Commands.ALL) {
            if (!command.key().isEmpty() && (command.on() == null || command.on() == screen)) {
                hints.append(command.key()).append(' ').append(command.id()).append(GAP);
            }
        }
        return hints.toString().strip();
    }

    private static String shown(@Nullable String filter) {
        return filter == null ? "all" : Keys.flat(filter);
    }
}
