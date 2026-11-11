package io.github.ismetdyn.agentkb.client.tui;

import static io.github.ismetdyn.agentkb.client.tui.TuiSamples.APP;
import static io.github.ismetdyn.agentkb.client.tui.TuiSamples.key;
import static org.assertj.core.api.Assertions.assertThat;

import io.github.ismetdyn.agentkb.api.ActivityAnswer;
import io.github.ismetdyn.agentkb.api.BatchAnswer;
import io.github.ismetdyn.agentkb.api.ConflictsAnswer;
import io.github.ismetdyn.agentkb.api.EntityAnswer;
import io.github.ismetdyn.agentkb.api.ProposalsAnswer;
import io.github.ismetdyn.agentkb.api.SearchAnswer;
import java.util.List;

/** The answers of the review screens (conflicts, proposals, activity, stale) the tests share. */
final class ReviewSamples {

    private ReviewSamples() {}

    static final String CONFLICT = "C1";
    static final String NEWER = "B2";
    static final String OLDER = "B1";

    static final ConflictsAnswer CONFLICTS =
            new ConflictsAnswer(
                    List.of(
                            new ConflictsAnswer.Conflict(
                                    CONFLICT,
                                    APP,
                                    "ip",
                                    "prod",
                                    "192.0.2.25",
                                    "agent",
                                    "2026-10-28T15:00:00Z",
                                    List.of("192.0.2.21"))),
                    0);

    static final ProposalsAnswer PROPOSALS =
            new ProposalsAnswer(
                    List.of(
                            new ProposalsAnswer.Proposal(
                                    "P1",
                                    "archive",
                                    "open",
                                    "agent",
                                    "ornek-app-00",
                                    "first line\n\tsecond line",
                                    "README.md\nline 2",
                                    null),
                            new ProposalsAnswer.Proposal(
                                    "P0",
                                    "schema",
                                    "rejected",
                                    "curator",
                                    null,
                                    "name: rack",
                                    null,
                                    "not needed")),
                    0);

    static final ActivityAnswer ACTIVITY =
            new ActivityAnswer(
                    List.of(
                            new ActivityAnswer.Batch(
                                    NEWER,
                                    "2026-11-10T08:00:00Z",
                                    List.of("scan"),
                                    12,
                                    0,
                                    0,
                                    List.of("ornek-db")),
                            new ActivityAnswer.Batch(
                                    OLDER,
                                    "2026-11-09T08:00:00Z",
                                    List.of("user"),
                                    0,
                                    1,
                                    1,
                                    List.of(APP))),
                    3);

    static BatchAnswer batch(String id, boolean revertible, List<String> blockedBy) {
        return new BatchAnswer(
                id,
                "2026-11-10T08:00:00Z",
                List.of("scan"),
                revertible,
                blockedBy,
                List.of(
                        new BatchAnswer.Change(
                                "opened", "fact", "F9", APP, "ip", "prod", "192.0.2.30", "scan"),
                        new BatchAnswer.Change(
                                "closed", "fact", "F1", APP, "ip", "prod", "192.0.2.21", "user")),
                0);
    }

    /** A ready state on the conflicts screen with CONFLICTS shown. */
    static TuiState conflicts() {
        TuiState state = TuiSamples.ready();
        long seq = load(state.onKey(key('c'))).seq();
        state.review.loaded(state.review.conflicts, seq, CONFLICTS.conflicts(), 0);
        return state;
    }

    /** A ready state on the proposals screen with PROPOSALS shown. */
    static TuiState proposals() {
        TuiState state = TuiSamples.ready();
        long seq = load(state.onKey(key('p'))).seq();
        state.review.loaded(state.review.proposals, seq, PROPOSALS.proposals(), 0);
        return state;
    }

    /** A ready state on the activity screen with ACTIVITY shown. */
    static TuiState activity() {
        TuiState state = TuiSamples.ready();
        long seq = load(state.onKey(key('l'))).seq();
        state.review.loaded(state.review.batches, seq, ACTIVITY.batches(), ACTIVITY.more());
        return state;
    }

    /** A ready state on the activity screen with the first batch loaded, revertible. */
    static TuiState revertible() {
        TuiState state = activity();
        state.review.batchLoaded(NEWER, batch(NEWER, true, List.of()));
        return state;
    }

    static final SearchAnswer STALE =
            new SearchAnswer(
                    List.of(
                            new SearchAnswer.Hit(
                                    APP, "Server", "current", false, "ip: 192.0.2.21 @prod")),
                    0);

    /** A ready state on the stale screen, its hit's {@code record} loaded on the right. */
    static TuiState stale(EntityAnswer record) {
        TuiState state = TuiSamples.ready();
        Intent.LoadReview load = load(state.onKey(key('s')));
        assertThat(load.screen()).isEqualTo(Mode.Screen.STALE);
        state.detail.forget();
        assertThat(state.review.loaded(state.review.stale, load.seq(), STALE.hits(), 0))
                .containsExactly(new Intent.Open(APP));
        state.entityLoaded(APP, record);
        return state;
    }

    /** A state on {@code screen} where its commands can run. */
    static TuiState on(Mode.Screen screen) {
        return switch (screen) {
            case RECORDS -> TuiSamples.ready();
            case CONFLICTS -> conflicts();
            case PROPOSALS -> proposals();
            case ACTIVITY -> revertible();
            case STALE -> stale(TuiSamples.entity(APP, "current"));
        };
    }

    static Intent.LoadReview load(List<Intent> intents) {
        assertThat(intents).hasSize(1).first().isInstanceOf(Intent.LoadReview.class);
        return (Intent.LoadReview) intents.get(0);
    }
}
