package io.github.ismetdyn.agentkb.client.tui;

import dev.tamboui.tui.event.KeyCode;
import dev.tamboui.tui.event.KeyEvent;
import io.github.ismetdyn.agentkb.api.SchemaAnswer;
import java.util.List;
import java.util.function.LongFunction;
import org.jspecify.annotations.Nullable;

/**
 * The schema the server gave ({@code GET /schema}; the client never copies it) and what is open on
 * top of the screen: a form, each with its own id, or a question.
 */
final class Forms {

    /**
     * A question before a write (Questions makes them): {@code action} names its record when it was
     * asked and is what Enter sends with the {@code yes} button chosen; Cancel is chosen first
     * (tui-gui-references §1.5). {@code note} is the text typed into it, null if it takes none.
     */
    record Question(
            String title,
            List<String> lines,
            String yes,
            Intent action,
            boolean chosen,
            @Nullable String note) {

        Question {
            lines = List.copyOf(lines);
        }

        /** The action, with the note a reject carries; a blank note is none. */
        Intent send() {
            if (note == null || !(action instanceof Intent.Reject reject)) {
                return action;
            }
            return new Intent.Reject(reject.proposal(), note.isBlank() ? null : note);
        }
    }

    private @Nullable SchemaAnswer schema;
    private @Nullable Form form;
    private @Nullable Question question;
    private long opened;

    @Nullable SchemaAnswer schema() {
        return schema;
    }

    @Nullable Form form() {
        return form;
    }

    @Nullable Question question() {
        return question;
    }

    /** Whether form {@code id} is the one open; an answer for another one is not its own. */
    boolean isOpen(long id) {
        return form != null && form.id() == id;
    }

    void learn(SchemaAnswer answer) {
        schema = answer;
    }

    /** Opens the form {@code template} makes with a new id. */
    void open(LongFunction<Form> template) {
        opened++;
        form = template.apply(opened);
    }

    void ask(Question asked) {
        question = asked;
    }

    /**
     * Left or n choose Cancel, right or y the write; in a question with a note y and n are text.
     *
     * @return whether {@code key} chose
     */
    boolean choose(KeyEvent key) {
        Question q = question;
        boolean letter = q.note() == null && (key.isChar('y') || key.isChar('n'));
        if (!key.isLeft() && !key.isRight() && !letter) {
            return false;
        }
        boolean yes = key.isRight() || key.isChar('y');
        question = new Question(q.title(), q.lines(), q.yes(), q.action(), yes, q.note());
        return true;
    }

    /** A key in a question with a note: Backspace and text edit it; elsewhere nothing. */
    void type(KeyEvent key) {
        String note = question.note();
        if (note != null) {
            note(key.isKey(KeyCode.BACKSPACE) ? Keys.dropLast(note) : note + Keys.text(key));
        }
    }

    void note(String text) {
        Question q = question;
        question = new Question(q.title(), q.lines(), q.yes(), q.action(), q.chosen(), text);
    }

    void close() {
        form = null;
        question = null;
    }
}
