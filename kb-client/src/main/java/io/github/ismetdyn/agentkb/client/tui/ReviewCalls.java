package io.github.ismetdyn.agentkb.client.tui;

import io.github.ismetdyn.agentkb.api.ActivityAnswer;
import io.github.ismetdyn.agentkb.api.BatchAnswer;
import io.github.ismetdyn.agentkb.api.ConflictsAnswer;
import io.github.ismetdyn.agentkb.api.DocumentAnswer;
import io.github.ismetdyn.agentkb.api.DocumentListAnswer;
import io.github.ismetdyn.agentkb.api.EditAnswer;
import io.github.ismetdyn.agentkb.api.ProposalsAnswer;
import io.github.ismetdyn.agentkb.api.RevertAnswer;
import io.github.ismetdyn.agentkb.api.SearchAnswer;
import io.github.ismetdyn.agentkb.api.SecretsAnswer;
import io.github.ismetdyn.agentkb.client.KbApi;
import io.github.ismetdyn.agentkb.client.ReviewApi;
import java.util.List;
import java.util.function.Supplier;

/**
 * The REST call of a review Intent, made on TuiLoop's background thread; it returns what to tell
 * TuiState on the render thread. Lists ask for as many rows as the server gives (500).
 */
final class ReviewCalls {

    private static final int LIMIT = TuiState.BROWSE_LIMIT;

    private ReviewCalls() {}

    /**
     * @throws io.github.ismetdyn.agentkb.client.KbException if the server refuses or cannot be
     *     reached; TuiLoop hands it to TuiState
     */
    static Supplier<List<Intent>> request(
            ReviewApi api, KbApi kb, TuiState state, Intent.Review intent) {
        Review review = state.review;
        return switch (intent) {
            case Intent.LoadReview load when load.screen() == Mode.Screen.SECRETS -> {
                SecretsAnswer answer = kb.secrets(LIMIT);
                yield () ->
                        review.loaded(review.secrets, load.seq(), answer.secrets(), answer.more());
            }
            case Intent.LoadReview load when load.screen() == Mode.Screen.DOCUMENTS -> {
                DocumentListAnswer answer = kb.documents(LIMIT);
                // The server says only whether more are left, not how many: one stands for them.
                yield () ->
                        review.loaded(
                                review.documents,
                                load.seq(),
                                answer.documents(),
                                answer.more() ? 1 : 0);
            }
            case Intent.LoadReview load -> list(api, review, load);
            case Intent.OpenDocument open -> {
                DocumentAnswer answer = kb.document(open.id());
                yield () -> {
                    review.documentLoaded(open.id(), answer);
                    return List.of();
                };
            }
            case Intent.OpenBatch open -> {
                BatchAnswer answer = api.batch(open.batch(), LIMIT);
                yield () -> {
                    review.batchLoaded(open.batch(), answer);
                    return List.of();
                };
            }
            case Intent.Resolve resolve -> {
                EditAnswer answer = api.resolve(resolve.conflict(), resolve.resolution());
                yield () -> state.written(intent, answer.batch(), 0);
            }
            case Intent.Accept accept -> {
                EditAnswer answer = api.accept(accept.proposal());
                yield () -> state.written(intent, answer.batch(), 0);
            }
            case Intent.Reject reject -> {
                EditAnswer answer = api.reject(reject.proposal(), reject.note());
                yield () -> state.written(intent, answer.batch(), 0);
            }
            case Intent.Verify verify -> {
                EditAnswer answer = api.verify(verify.fact());
                yield () -> state.written(intent, answer.batch(), 0);
            }
            case Intent.Revert revert -> {
                RevertAnswer answer = api.revert(revert.batch());
                yield () -> review.reverted(answer);
            }
        };
    }

    private static Supplier<List<Intent>> list(
            ReviewApi api, Review review, Intent.LoadReview load) {
        long seq = load.seq();
        return switch (load.screen()) {
            case CONFLICTS -> {
                ConflictsAnswer answer = api.conflicts(LIMIT);
                yield () -> review.loaded(review.conflicts, seq, answer.conflicts(), answer.more());
            }
            case PROPOSALS -> {
                ProposalsAnswer answer = api.proposals(LIMIT);
                yield () -> review.loaded(review.proposals, seq, answer.proposals(), answer.more());
            }
            case ACTIVITY -> {
                ActivityAnswer answer = api.activity(load.source(), load.since(), LIMIT);
                yield () -> review.loaded(review.batches, seq, answer.batches(), answer.more());
            }
            case STALE -> {
                SearchAnswer answer = api.stale(LIMIT);
                yield () -> review.loaded(review.stale, seq, answer.hits(), answer.more());
            }
            case RECORDS, SECRETS, CYPHER, DOCUMENTS, MAINTENANCE ->
                    throw new IllegalArgumentException(
                            "the " + load.screen().label() + " screen has no review list");
        };
    }
}
