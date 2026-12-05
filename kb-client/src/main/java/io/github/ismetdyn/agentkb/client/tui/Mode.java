package io.github.ismetdyn.agentkb.client.tui;

import org.jspecify.annotations.Nullable;

/**
 * Which screen is shown, what has the keys, what an overlay returns to, the message line and
 * whether the server answered last time.
 */
final class Mode {

    /**
     * The records (search, detail, edit), the review screens, the secrets, the Cypher console's
     * table, the documents and the maintenance jobs; each has a list on the left and its detail on
     * the right, so LIST and DETAIL are the focus on every one.
     */
    enum Screen {
        RECORDS("records"),
        CONFLICTS("conflicts"),
        PROPOSALS("proposals"),
        ACTIVITY("activity"),
        STALE("stale"),
        SECRETS("secrets"),
        CYPHER("cypher"),
        DOCUMENTS("documents"),
        MAINTENANCE("maintenance");

        private final String label;

        Screen(String label) {
            this.label = label;
        }

        /** The name the status line and a blocked command use. */
        String label() {
            return label;
        }
    }

    /**
     * Letters are commands only in LIST and DETAIL; in SEARCH, FORM and PALETTE they are text; a
     * dialog (FORM, CONFIRM, HELP, PALETTE) takes every key.
     */
    enum Focus {
        LIST,
        SEARCH,
        DETAIL,
        FORM,
        CONFIRM,
        HELP,
        PALETTE
    }

    private Screen screen = Screen.RECORDS;
    private Focus focus = Focus.LIST;
    private Focus back = Focus.LIST;
    private @Nullable String message;
    private boolean error;
    private boolean serverUp = true;
    private int helpTop;

    Screen screen() {
        return screen;
    }

    Focus focus() {
        return focus;
    }

    /** The list or the detail, where an overlay returns to and which it is drawn over. */
    Focus back() {
        return back;
    }

    /** The focus under an open dialog, else the focus. */
    Focus under() {
        return isOverlay() ? back : focus;
    }

    @Nullable String message() {
        return message;
    }

    boolean isError() {
        return error;
    }

    boolean isServerUp() {
        return serverUp;
    }

    boolean isOverlay() {
        return focus == Focus.FORM
                || focus == Focus.CONFIRM
                || focus == Focus.HELP
                || focus == Focus.PALETTE;
    }

    /** Shows {@code next} with the keys on its list. */
    void show(Screen next) {
        screen = next;
        focus = Focus.LIST;
    }

    /** Moves the keys between the list, the search and the detail. */
    void go(Focus next) {
        focus = next;
    }

    /** Opens a dialog over the list or the detail; the help from its first key. */
    void overlay(Focus dialog) {
        back = focus;
        focus = dialog;
        if (dialog == Focus.HELP) {
            helpTop = 0;
        }
    }

    /** The first command the help shows: it may be taller than the terminal. */
    int helpTop() {
        return helpTop;
    }

    void scrollHelp(int step) {
        helpTop = Math.clamp((long) helpTop + step, 0, Commands.ALL.size() - 1);
    }

    /** Closes a dialog. */
    void close() {
        focus = back;
    }

    void say(String text, boolean isError) {
        message = text;
        error = isError;
    }

    void reach(boolean answered) {
        serverUp = answered;
    }
}
