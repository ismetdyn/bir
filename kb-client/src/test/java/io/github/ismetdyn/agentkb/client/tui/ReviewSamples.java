package io.github.ismetdyn.agentkb.client.tui;

import static io.github.ismetdyn.agentkb.client.tui.TuiSamples.APP;
import static io.github.ismetdyn.agentkb.client.tui.TuiSamples.key;
import static org.assertj.core.api.Assertions.assertThat;

import dev.tamboui.tui.event.KeyCode;
import io.github.ismetdyn.agentkb.api.ActivityAnswer;
import io.github.ismetdyn.agentkb.api.BatchAnswer;
import io.github.ismetdyn.agentkb.api.ConflictsAnswer;
import io.github.ismetdyn.agentkb.api.CypherAnswer;
import io.github.ismetdyn.agentkb.api.DocumentAnswer;
import io.github.ismetdyn.agentkb.api.EntityAnswer;
import io.github.ismetdyn.agentkb.api.ProposalsAnswer;
import io.github.ismetdyn.agentkb.api.SearchAnswer;
import io.github.ismetdyn.agentkb.api.SecretsAnswer;
import java.util.List;

/**
 * The answers of the review screens (conflicts, proposals, activity, stale) and of the secrets and
 * cypher screens the tests share.
 */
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
            case SECRETS -> secrets();
            case CYPHER -> cypher();
            case DOCUMENTS -> documents();
            case MAINTENANCE -> {
                TuiState state = TuiSamples.ready();
                state.onKey(key('m'));
                yield state;
            }
        };
    }

    static final String DOC = "doc:ded48257b6f3";

    static final List<DocumentAnswer> DOCUMENTS =
            List.of(
                    new DocumentAnswer(
                            DOC,
                            "ornek-proje-çalıştırma İ.md",
                            "ded48257b6f34156d85bfd03c6aa6c4d3724d713d417771e1ccf7c68d398dbf4",
                            "text/markdown",
                            263L,
                            "wiki.ornek.example/ornek-proje/calistirma",
                            "2026-10-30T14:00:00Z",
                            "/home/kbtest/kb/blobs/de/ded48257b6f3",
                            List.of("ornek-proje", "ornek-app-01")));

    /** A ready state on the documents screen with DOCUMENTS shown and the first one read. */
    static TuiState documents() {
        TuiState state = TuiSamples.ready();
        long seq = load(state.onKey(key('D'))).seq();
        state.review.loaded(state.review.documents, seq, DOCUMENTS, 0);
        state.review.documentLoaded(DOC, DOCUMENTS.get(0));
        return state;
    }

    static final SecretsAnswer SECRETS =
            new SecretsAnswer(
                    List.of(
                            new SecretsAnswer.Secret(
                                    "ornek-lb/prod/panel-admin",
                                    "panel-admin",
                                    "prod",
                                    "kb:secret/ornek-lb/prod/panel-admin",
                                    true),
                            new SecretsAnswer.Secret(
                                    "ornek-proje/local/ORACLE_PASSWORD",
                                    "ORACLE_PASSWORD",
                                    "local",
                                    "kb:secret/ornek-proje/local/ORACLE_PASSWORD",
                                    false)),
                    0);

    /** A ready state on the secrets screen with SECRETS shown. */
    static TuiState secrets() {
        TuiState state = TuiSamples.ready();
        long seq = load(state.onKey(key('S'))).seq();
        state.review.loaded(state.review.secrets, seq, SECRETS.secrets(), SECRETS.more());
        return state;
    }

    static final String QUERY = "MATCH (e:Entity) RETURN e.id AS id";

    /** A ready state on the cypher screen with the answer to QUERY shown. */
    static TuiState cypher() {
        TuiState state = TuiSamples.ready();
        state.onKey(key('Q'));
        TuiSamples.type(state, QUERY);
        Intent.Query query = (Intent.Query) state.onKey(TuiSamples.key(KeyCode.ENTER)).get(0);
        state.queried(
                query,
                new CypherAnswer(
                        List.of("id"), List.of(new CypherAnswer.Row(List.of(APP))), false));
        return state;
    }

    static Intent.LoadReview load(List<Intent> intents) {
        assertThat(intents).hasSize(1).first().isInstanceOf(Intent.LoadReview.class);
        return (Intent.LoadReview) intents.get(0);
    }
}
