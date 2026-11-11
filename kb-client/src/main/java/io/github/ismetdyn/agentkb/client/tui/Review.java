package io.github.ismetdyn.agentkb.client.tui;

import io.github.ismetdyn.agentkb.api.ActivityAnswer;
import io.github.ismetdyn.agentkb.api.BatchAnswer;
import io.github.ismetdyn.agentkb.api.ConflictsAnswer;
import io.github.ismetdyn.agentkb.api.ProposalsAnswer;
import io.github.ismetdyn.agentkb.api.RevertAnswer;
import io.github.ismetdyn.agentkb.api.SearchAnswer;
import io.github.ismetdyn.agentkb.client.tui.Mode.Screen;
import java.util.List;
import java.util.function.Function;
import org.jspecify.annotations.Nullable;

/**
 * The review screens (docs/CLIENTS.md §3, plan.md H8b): conflicts, proposals, activity and stale,
 * each a list in the server's order (nothing left out, invariant 12) with the selection's detail
 * next to it. A conflict's and a stale fact's record come into the shared Detail, a batch into
 * Activity; entering a screen asks for its list again.
 */
final class Review {

    final Rows<ConflictsAnswer.Conflict> conflicts = new Rows<>(ConflictsAnswer.Conflict::id);
    final Rows<ProposalsAnswer.Proposal> proposals = new Rows<>(ProposalsAnswer.Proposal::id);
    final Rows<ActivityAnswer.Batch> batches = new Rows<>(ActivityAnswer.Batch::batch);
    final Rows<SearchAnswer.Hit> stale = new Rows<>(Review::hitId);
    final Activity activity = new Activity();

    private final Mode mode;
    private final Detail detail;
    private long seq;

    Review(Mode mode, Detail detail) {
        this.mode = mode;
        this.detail = detail;
    }

    /** The list of {@code screen}, as the activity filter stands. */
    Intent.LoadReview load(Screen screen) {
        seq++;
        rows(screen).ask(seq);
        activity.forget();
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
            case PROPOSALS, RECORDS -> List.of();
        };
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
