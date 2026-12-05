package io.github.ismetdyn.agentkb.client.tui;

import io.github.ismetdyn.agentkb.api.ActivityAnswer;
import io.github.ismetdyn.agentkb.api.BatchAnswer;
import io.github.ismetdyn.agentkb.api.ConflictsAnswer;
import io.github.ismetdyn.agentkb.api.CypherAnswer;
import io.github.ismetdyn.agentkb.api.DocumentAnswer;
import io.github.ismetdyn.agentkb.api.ProposalsAnswer;
import io.github.ismetdyn.agentkb.api.RevertAnswer;
import io.github.ismetdyn.agentkb.api.SearchAnswer;
import io.github.ismetdyn.agentkb.api.SecretsAnswer;
import io.github.ismetdyn.agentkb.client.tui.Mode.Screen;
import java.util.List;
import java.util.function.Function;
import org.jspecify.annotations.Nullable;

/**
 * The review screens (docs/CLIENTS.md §3, plan.md H8b): conflicts, proposals, activity and stale,
 * each a list in the server's order (nothing left out, invariant 12) with the selection's detail
 * next to it. A conflict's and a stale fact's record come into the shared Detail, a batch into
 * Activity; entering a screen asks for its list again. The secrets screen (plan.md H8c) lists names
 * and placeholders only; the cypher screen is the table of the console's latest query. The
 * documents screen (H8d) reads the selected document by id; the maintenance screen lists its jobs,
 * whose runs Jobs keeps.
 */
final class Review {

    final Rows<ConflictsAnswer.Conflict> conflicts = new Rows<>(ConflictsAnswer.Conflict::id);
    final Rows<ProposalsAnswer.Proposal> proposals = new Rows<>(ProposalsAnswer.Proposal::id);
    final Rows<ActivityAnswer.Batch> batches = new Rows<>(ActivityAnswer.Batch::batch);
    final Rows<SearchAnswer.Hit> stale = new Rows<>(Review::hitId);
    final Rows<SecretsAnswer.Secret> secrets = new Rows<>(SecretsAnswer.Secret::id);
    final Rows<CypherAnswer.Row> cypher = new Rows<>(row -> String.join("\t", row.cells()));
    final Rows<DocumentAnswer> documents = new Rows<>(DocumentAnswer::id);
    final Rows<Jobs.Job> jobs = new Rows<>(Jobs.Job::id);
    final Activity activity = new Activity();
    final Jobs runs;

    private final Mode mode;
    private final Detail detail;
    private long seq;
    private String query = "";
    private List<String> columns = List.of();
    private boolean truncated;
    private @Nullable String wantedDocument;
    private @Nullable DocumentAnswer document;

    Review(Mode mode, Detail detail, Jobs runs) {
        this.mode = mode;
        this.detail = detail;
        this.runs = runs;
        jobs.show(0, List.of(Jobs.Job.values()), 0);
    }

    /** The document asked for last, once its answer came. */
    @Nullable DocumentAnswer document() {
        return document;
    }

    void documentLoaded(String id, DocumentAnswer answer) {
        mode.reach(true);
        if (id.equals(wantedDocument)) {
            document = answer;
        }
    }

    /** The maintenance screen with the keys on {@code job}'s row. */
    void select(Jobs.Job job) {
        mode.show(Screen.MAINTENANCE);
        jobs.move(job.ordinal() - jobs.at());
    }

    /** The query the Cypher form sends; its answer is shown only if it is still the latest. */
    Intent.Query query(String text, long form) {
        seq++;
        cypher.ask(seq);
        query = text;
        return new Intent.Query(seq, text, form);
    }

    /** The query last sent, for the next form to start with. */
    String lastQuery() {
        return query;
    }

    /** The columns of the table shown. */
    List<String> columns() {
        return columns;
    }

    /** Whether the server left rows or characters out past its limit. */
    boolean isTruncated() {
        return truncated;
    }

    /** The answer to {@code sent}: the cypher screen shows its table. */
    void queried(Intent.Query sent, CypherAnswer answer) {
        mode.reach(true);
        if (!cypher.isLatest(sent.seq())) {
            return;
        }
        columns = answer.columns();
        truncated = answer.truncated();
        mode.show(Screen.CYPHER);
        cypher.show(sent.seq(), answer.rows(), 0);
    }

    /**
     * The list of {@code screen}, as the activity filter stands; the cypher screen's query again.
     */
    Intent load(Screen screen) {
        if (screen == Screen.CYPHER) {
            return query(query, 0);
        }
        seq++;
        rows(screen).ask(seq);
        activity.forget();
        wantedDocument = null;
        document = null;
        boolean filtered = screen == Screen.ACTIVITY;
        return new Intent.LoadReview(
                screen,
                seq,
                filtered ? activity.source() : null,
                filtered ? activity.since() : null);
    }

    boolean isLatest(Intent.LoadReview load) {
        return rows(load.screen()).isLatest(load.seq());
    }

    /** The answer to request {@code answer} for {@code rows}; the detail follows the selection. */
    <T> List<Intent> loaded(Rows<T> rows, long answer, List<T> items, int more) {
        mode.reach(true);
        boolean shown = rows.show(answer, items, more);
        return shown && mode.screen() != Screen.RECORDS && rows == rows(mode.screen())
                ? follow()
                : List.of();
    }

    void batchLoaded(String batch, BatchAnswer answer) {
        mode.reach(true);
        activity.loaded(batch, answer);
    }

    /** A batch was reverted: what went, and the batches again. */
    List<Intent> reverted(RevertAnswer answer) {
        mode.reach(true);
        mode.say(
                "reverted batch "
                        + answer.batch()
                        + ": "
                        + answer.deleted()
                        + " deleted, "
                        + answer.reopened()
                        + " reopened"
                        + (answer.deletedSecretValues() > 0
                                ? "; secret values deleted for good: "
                                        + answer.deletedSecretValues()
                                : ""),
                false);
        detail.forget();
        return List.of(load(Screen.ACTIVITY));
    }

    /** The rows of a review screen; the records screen has the Listing instead. */
    Rows<?> rows(Screen screen) {
        return switch (screen) {
            case CONFLICTS -> conflicts;
            case PROPOSALS -> proposals;
            case ACTIVITY -> batches;
            case STALE -> stale;
            case SECRETS -> secrets;
            case CYPHER -> cypher;
            case DOCUMENTS -> documents;
            case MAINTENANCE -> jobs;
            case RECORDS -> throw new IllegalArgumentException("the records screen has no rows");
        };
    }

    /** ↑↓ on a review screen: the list moves the selection, the detail its line. */
    List<Intent> step(int step) {
        Rows<?> rows = rows(mode.screen());
        if (mode.focus() == Mode.Focus.DETAIL) {
            rows.scroll(step, ReviewLines.count(this, detail.entity(), mode.screen()));
            return List.of();
        }
        rows.move(step);
        return follow();
    }

    /** The detail of the selection: a conflict's or a stale fact's record, a batch. */
    private List<Intent> follow() {
        return switch (mode.screen()) {
            case CONFLICTS -> record(id(conflicts.selected(), ConflictsAnswer.Conflict::entity));
            case STALE -> record(id(stale.selected(), SearchAnswer.Hit::id));
            case ACTIVITY -> activity.want(id(batches.selected(), ActivityAnswer.Batch::batch));
            case DOCUMENTS -> document(id(documents.selected(), DocumentAnswer::id));
            case PROPOSALS, SECRETS, CYPHER, MAINTENANCE, RECORDS -> List.of();
        };
    }

    private List<Intent> document(@Nullable String id) {
        if (id == null || id.equals(wantedDocument)) {
            return List.of();
        }
        wantedDocument = id;
        document = null;
        return List.of(new Intent.OpenDocument(id));
    }

    private List<Intent> record(@Nullable String id) {
        return id == null || detail.isWanted(id) ? List.of() : detail.want(id);
    }

    private static <T> @Nullable String id(@Nullable T row, Function<T, String> id) {
        return row == null ? null : id.apply(row);
    }

    /** A record may have several stale facts, a hit each; the snippet tells them apart. */
    private static String hitId(SearchAnswer.Hit hit) {
        return hit.id() + "\n" + hit.snippet();
    }
}
