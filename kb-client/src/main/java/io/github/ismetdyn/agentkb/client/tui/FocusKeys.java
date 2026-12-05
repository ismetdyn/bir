package io.github.ismetdyn.agentkb.client.tui;

import dev.tamboui.tui.event.KeyCode;
import dev.tamboui.tui.event.KeyEvent;
import io.github.ismetdyn.agentkb.client.tui.Mode.Focus;
import io.github.ismetdyn.agentkb.client.tui.Mode.Screen;
import java.util.List;

/**
 * What a key does in each focus (noteapp's rule): the list and the detail run the command table and
 * move; the search, a form, the palette and a question's note take letters as text; a question
 * starts on Cancel; Esc steps back one level.
 */
final class FocusKeys {

    private FocusKeys() {}

    static List<Intent> browse(TuiState s, KeyEvent key) {
        Command command = Commands.find(Keys.token(key));
        if (command != null) {
            return blocked(s, command) ? List.of() : command.run().apply(s);
        }
        int step = Keys.step(key);
        if (step == 0) {
            return back(s, key);
        }
        if (s.mode.screen() != Screen.RECORDS) {
            return s.review.step(step);
        }
        if (s.mode.focus() == Focus.DETAIL) {
            s.detail.scrollBy(step);
            return List.of();
        }
        return s.listing.move(step, s.detail);
    }

    /**
     * Esc (or ← in the detail) steps back: from the detail to the list, from a review screen to the
     * records, then clears the search.
     */
    private static List<Intent> back(TuiState s, KeyEvent key) {
        boolean escape = key.isKey(KeyCode.ESCAPE);
        if (s.mode.focus() == Focus.DETAIL && (escape || key.isLeft())) {
            s.mode.go(Focus.LIST);
        } else if (escape && s.mode.screen() != Screen.RECORDS) {
            return Commands.records(s);
        } else if (escape && !s.listing.query().isEmpty()) {
            return List.of(s.listing.setQuery(""));
        }
        return List.of();
    }

    /** Typing searches; Enter keeps the result and goes to the list; Esc clears, then leaves. */
    static List<Intent> search(TuiState s, KeyEvent key) {
        String query = s.listing.query();
        if (key.isKey(KeyCode.ENTER)) {
            s.mode.go(Focus.LIST);
            return List.of();
        }
        if (key.isKey(KeyCode.ESCAPE)) {
            return clear(s);
        }
        if (key.isUp() || key.isDown()) {
            return s.listing.move(key.isUp() ? -1 : 1, s.detail);
        }
        String typed = key.isKey(KeyCode.BACKSPACE) ? Keys.dropLast(query) : query + Keys.text(key);
        return typed.equals(query) ? List.of() : List.of(s.listing.setQuery(typed));
    }

    /** Esc in the search: the query goes first, at once; an empty search goes to the list. */
    private static List<Intent> clear(TuiState s) {
        if (s.listing.query().isEmpty()) {
            s.mode.go(Focus.LIST);
            return List.of();
        }
        s.listing.setQuery("");
        return List.of(s.listing.load(false));
    }

    /** A write waits for its answer in the form; a filter closes it at once. */
    static List<Intent> form(TuiState s, KeyEvent key) {
        if (key.isKey(KeyCode.ESCAPE)) {
            s.forms.close();
            s.mode.close();
            return List.of();
        }
        Intent submit = s.forms.form().onKey(key);
        if (submit == null) {
            return List.of();
        }
        if (!(submit instanceof Intent.FormWrite)) {
            s.forms.close();
            s.mode.close();
        }
        return List.of(submit);
    }

    /**
     * Left or n choose Cancel, right or y the write (Tab changes nothing: it is too easy to hit);
     * in a question with a note, letters (y and n too) are the note's. Only Enter on the write's
     * button sends it, about the record the question was opened for, whatever the list shows now
     * (CWE-367).
     */
    static List<Intent> confirm(TuiState s, KeyEvent key) {
        if (s.forms.choose(key)) {
            return List.of();
        }
        if (!key.isKey(KeyCode.ESCAPE) && !key.isKey(KeyCode.ENTER)) {
            s.forms.type(key);
            return List.of();
        }
        Forms.Question question = s.forms.question();
        s.forms.close();
        s.mode.close();
        return question.chosen() && key.isKey(KeyCode.ENTER) ? List.of(question.send()) : List.of();
    }

    /** ↑↓, j k and PgUp PgDn scroll the keys; Esc, ? or q close. */
    static List<Intent> help(TuiState s, KeyEvent key) {
        if (key.isKey(KeyCode.ESCAPE) || key.isChar('?') || key.isChar('q')) {
            s.mode.close();
        }
        s.mode.scrollHelp(Keys.step(key));
        return List.of();
    }

    /** A blocked row says why and the palette stays; a runnable one closes it and runs. */
    static List<Intent> palette(TuiState s, KeyEvent key) {
        if (key.isKey(KeyCode.ESCAPE)) {
            s.mode.close();
            return List.of();
        }
        Command chosen = s.palette.onKey(key);
        if (chosen == null || blocked(s, chosen)) {
            return List.of();
        }
        s.mode.close();
        return chosen.run().apply(s);
    }

    private static boolean blocked(TuiState s, Command command) {
        String reason = command.why(s);
        if (reason != null) {
            s.mode.say(command.id() + ": " + reason, true);
        }
        return reason != null;
    }
}
