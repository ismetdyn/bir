package io.github.ismetdyn.agentkb.client.tui;

import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * What TuiState asks of the world after a key or an answer: leave, or one REST call (TuiLoop makes
 * it off the render thread). TuiState itself never calls the server, so it is tested without one.
 */
sealed interface Intent {

    /** A write a form sent; {@code form} is that form's id, so only it hears the answer. */
    sealed interface FormWrite extends Intent {
        long form();
    }

    /**
     * A call of a review screen (ReviewCalls makes it): its list, a batch's changes and the writes
     * its questions send.
     */
    sealed interface Review extends Intent {}

    record Quit() implements Intent {}

    record LoadSchema() implements Intent {}

    /**
     * {@code GET /entities} for an empty query, else {@code GET /search}; only the answer of the
     * latest {@code seq} is shown. A debounced one waits for the typing to pause.
     */
    record LoadList(long seq, String query, @Nullable String type, boolean debounced)
            implements Intent {}

    /** The JSON view of the entity, for the preview and the detail. */
    record Open(String id) implements Intent {}

    record Edit(String id, List<String> aliases, String summary, long form) implements FormWrite {
        public Edit {
            aliases = List.copyOf(aliases);
        }
    }

    record SetFact(String id, String key, String value, @Nullable String env, long form)
            implements FormWrite {}

    record AddRelation(String id, String type, String target, long form) implements FormWrite {}

    record Archive(String id) implements Intent {}

    record Unarchive(String id) implements Intent {}

    /**
     * The list of {@code screen}; only the answer of its latest {@code seq} is shown. {@code
     * source} and {@code since} filter the activity and are null for the other screens.
     */
    record LoadReview(Mode.Screen screen, long seq, @Nullable String source, @Nullable String since)
            implements Review {}

    /** {@code GET /activity/{batch}}: the batch's changes and whether it can be reverted now. */
    record OpenBatch(String batch) implements Review {}

    /** {@code resolution} is accept-new or keep-old. */
    record Resolve(String conflict, String resolution) implements Review {}

    record Accept(String proposal) implements Review {}

    record Reject(String proposal, @Nullable String note) implements Review {}

    record Revert(String batch) implements Review {}

    /**
     * "doğruladım" (ADR-0022 #22): the server writes fact {@code fact}'s stored value again as
     * user; only the id goes, {@code entity} and {@code key} name it in the message.
     */
    record Verify(String fact, String entity, String key) implements Review {}
}
