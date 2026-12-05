package io.github.ismetdyn.agentkb.client.tui;

import dev.tamboui.tui.event.KeyEvent;
import io.github.ismetdyn.agentkb.api.CypherAnswer;
import io.github.ismetdyn.agentkb.api.EntityAnswer;
import io.github.ismetdyn.agentkb.api.EntityListAnswer;
import io.github.ismetdyn.agentkb.api.SchemaAnswer;
import io.github.ismetdyn.agentkb.api.SearchAnswer;
import io.github.ismetdyn.agentkb.client.MaintenanceApi;
import java.util.List;

/**
 * The whole state of {@code kb tui} (tui-gui-references §1.4): keys and server answers in, Intents
 * out; it never calls the server and never draws, so it is tested without either (TuiStateTest).
 * TuiLoop carries the Intents out, TuiView draws the parts. Each part keeps its own state; the
 * fields are final so the view and the key handling reach the same parts.
 *
 * <p>Nothing is checked here that the server checks: a form sends what was typed and shows the
 * server's refusal as it came.
 */
final class TuiState {

    static final int SEARCH_LIMIT = 20;
    static final int BROWSE_LIMIT = 500;

    final Mode mode = new Mode();
    final Listing listing = new Listing();
    final Detail detail = new Detail();
    final Forms forms = new Forms();
    final Palette palette = new Palette();
    final Jobs jobs = new Jobs();
    final Review review = new Review(mode, detail, jobs);

    /** The first requests: the schema and every entity. */
    List<Intent> start() {
        return List.of(new Intent.LoadSchema(), listing.load(false));
    }

    /**
     * Ctrl+C quits from anywhere; any other key is the focus's (FocusKeys). A job a key sends,
     * straight, from a form or after its question, is marked waiting here, in one place.
     */
    List<Intent> onKey(KeyEvent key) {
        if (key.isCtrlC()) {
            return List.of(new Intent.Quit());
        }
        List<Intent> sent =
                switch (mode.focus()) {
                    case LIST, DETAIL -> FocusKeys.browse(this, key);
                    case SEARCH -> FocusKeys.search(this, key);
                    case FORM -> FocusKeys.form(this, key);
                    case CONFIRM -> FocusKeys.confirm(this, key);
                    case HELP -> FocusKeys.help(this, key);
                    case PALETTE -> FocusKeys.palette(this, key);
                };
        for (Intent intent : sent) {
            Jobs.Job job = Jobs.Job.of(intent);
            if (job != null) {
                jobs.send(job);
                review.select(job);
                mode.say(job.id() + " waiting…", false);
            }
        }
        return sent;
    }

    /** TuiLoop's thread for slow calls took {@code job} up: its call is out now. */
    List<Intent> jobStarted(Jobs.Job job) {
        jobs.start(job);
        mode.say(job.id() + " running…", false);
        return List.of();
    }

    /** A job's answer as lines: its output, and {@code summary} in the message line. */
    void jobDone(Jobs.Job job, List<EntityLines.Line> lines, String summary) {
        mode.reach(true);
        jobs.done(job, lines);
        mode.say(summary, false);
    }

    /**
     * kb doc add's answer: the form closes, the message names the document and warns of a packed
     * one, the documents are asked for again.
     */
    List<Intent> documentAdded(Intent.AddDocument sent, MaintenanceApi.AddedDocument added) {
        mode.reach(true);
        if (forms.isOpen(sent.form())) {
            forms.close();
            mode.close();
        }
        mode.say(
                (added.created() ? "added " : "already stored ")
                        + added.id()
                        + " ("
                        + added.path()
                        + ")"
                        + (added.compressed()
                                ? "; compressed or a container: content inside it was not"
                                        + " scanned for secrets"
                                : ""),
                false);
        return mode.screen() == Mode.Screen.DOCUMENTS
                ? List.of(review.load(Mode.Screen.DOCUMENTS))
                : List.of();
    }

    /** Pasted text goes into the field being typed, on one line; elsewhere it is ignored. */
    List<Intent> onPaste(String text) {
        String line = Keys.printable(text.replaceAll("\\R", " "));
        switch (mode.focus()) {
            case SEARCH -> {
                return List.of(listing.setQuery(listing.query() + line));
            }
            case FORM -> forms.form().paste(line);
            case CONFIRM -> {
                if (forms.question().note() != null) {
                    forms.note(forms.question().note() + line);
                }
            }
            case PALETTE -> palette.type(line);
            default -> {
                // Nothing to type into.
            }
        }
        return List.of();
    }

    void schemaLoaded(SchemaAnswer answer) {
        mode.reach(true);
        forms.learn(answer);
    }

    List<Intent> listLoaded(long seq, EntityListAnswer answer) {
        mode.reach(true);
        return listing.show(
                seq,
                answer.entities().stream().map(Listing.Row::of).toList(),
                answer.more(),
                detail);
    }

    List<Intent> listLoaded(long seq, SearchAnswer answer) {
        mode.reach(true);
        return listing.show(
                seq, answer.hits().stream().map(Listing.Row::of).toList(), answer.more(), detail);
    }

    void entityLoaded(String id, EntityAnswer answer) {
        mode.reach(true);
        detail.loaded(id, answer);
    }

    /**
     * A write was saved: the form closes, the batch is named, the screen's list and the detail
     * reload.
     */
    List<Intent> written(Intent cause, String batch, int conflicts) {
        mode.reach(true);
        if (cause instanceof Intent.FormWrite write && forms.isOpen(write.form())) {
            forms.close();
            mode.close();
        }
        mode.say(
                done(cause)
                        + "; batch "
                        + batch
                        + " (kb revert --batch "
                        + batch
                        + " undoes it)"
                        + (conflicts > 0 ? "; " + conflicts + " waiting as a conflict" : ""),
                false);
        detail.forget();
        Mode.Screen screen = mode.screen();
        return List.of(screen == Mode.Screen.RECORDS ? listing.load(false) : review.load(screen));
    }

    /** The Cypher console's answer: its form closes, the cypher screen shows the table. */
    void queried(Intent.Query sent, CypherAnswer answer) {
        if (forms.isOpen(sent.form())) {
            forms.close();
            mode.close();
        }
        review.queried(sent, answer);
    }

    /**
     * {@code failure} is a KbException's message: the server's error and hint, or why it cannot be
     * reached. The form that sent a write shows it; an answer nobody waits for is dropped.
     */
    void failed(Intent cause, String failure, boolean unreachable) {
        mode.reach(!unreachable);
        switch (cause) {
            case Intent.LoadList load when !listing.isLatest(load.seq()) -> {
                // A newer list was asked for.
            }
            case Intent.Open open when !detail.isWanted(open.id()) -> {
                // The selection moved on.
            }
            case Intent.LoadReview load when !review.isLatest(load) -> {
                // A newer list was asked for.
            }
            case Intent.OpenBatch open when !review.activity.isWanted(open.batch()) -> {
                // The selection moved on.
            }
            case Intent.Query query when !review.cypher.isLatest(query.seq()) -> {
                // A newer query was sent.
            }
            case Intent.Scan scan -> jobFailed(Jobs.Job.SCAN, failure);
            case Intent.Sync sync -> jobFailed(Jobs.Job.SYNC, failure);
            case Intent.Check check -> jobFailed(Jobs.Job.CHECK, failure);
            case Intent.Doctor doctor -> jobFailed(Jobs.Job.DOCTOR, failure);
            case Intent.FormWrite write when forms.isOpen(write.form()) ->
                    forms.form().refuse(failure);
            default -> mode.say(failure, true);
        }
    }

    private void jobFailed(Jobs.Job job, String failure) {
        jobs.fail(job, failure);
        mode.say(job.id() + ": " + failure, true);
    }

    private static String done(Intent cause) {
        return switch (cause) {
            case Intent.Edit e -> "edited " + e.id();
            case Intent.SetFact f -> "fact " + f.key() + " set on " + f.id();
            case Intent.AddRelation r -> "relation added to " + r.id();
            case Intent.Archive a -> "archived " + a.id();
            case Intent.Unarchive u -> "unarchived " + u.id();
            case Intent.AddEntity a -> "added entity " + a.id();
            case Intent.CloseFact c -> "closed fact " + c.key() + " of " + c.entity();
            case Intent.CloseRelation c -> "closed relation " + c.type() + " of " + c.entity();
            case Intent.Resolve r ->
                    "resolved conflict " + r.conflict() + " (" + r.resolution() + ")";
            case Intent.Accept a -> "accepted proposal " + a.proposal();
            case Intent.Reject r -> "rejected proposal " + r.proposal();
            case Intent.Verify v -> "verified " + v.key() + " on " + v.entity();
            default -> "saved";
        };
    }
}
