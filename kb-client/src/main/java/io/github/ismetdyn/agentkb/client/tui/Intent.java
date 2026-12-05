package io.github.ismetdyn.agentkb.client.tui;

import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * What TuiState asks of the world after a key or an answer: leave, or one REST call (TuiLoop makes
 * it off the render thread). TuiState itself never calls the server, so it is tested without one.
 */
sealed interface Intent {

    /**
     * A call a form sent and waits for (a write, or the Cypher query); {@code form} is that form's
     * id, so only it hears the answer and shows a refusal.
     */
    sealed interface FormWrite extends Intent {
        long form();
    }

    /**
     * A call of a review screen (ReviewCalls makes it): its list, a batch's changes and the writes
     * its questions send.
     */
    sealed interface Review extends Intent {}

    /**
     * A call that may take long (JobCalls makes it): TuiLoop runs it on a thread of its own, so the
     * lists keep loading meanwhile.
     */
    sealed interface Slow extends Intent {}

    /** A call of the data writes and the Cypher console (DataCalls makes it). */
    sealed interface Data extends Intent {}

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

    /** {@code POST /entities}; a blank field is not sent, so the server names it. */
    record AddEntity(String type, String id, long form) implements FormWrite, Data {}

    /** As kb fact close; {@code entity} and {@code key} name it in the message. */
    record CloseFact(String fact, String entity, String key) implements Data {}

    /** As kb rel close; {@code entity} and {@code type} name it in the message. */
    record CloseRelation(String relation, String entity, String type) implements Data {}

    /**
     * The read-only Cypher console's query; only the answer of the latest {@code seq} is shown.
     * {@code form} is 0 when the cypher screen runs it again (reload).
     */
    record Query(long seq, String query, long form) implements FormWrite, Data {}

    /** {@code GET /documents/{id}}: the selected document's detail. */
    record OpenDocument(String id) implements Review {}

    /** kb doc add through its upload; a blank name or about is left out. */
    record AddDocument(String file, String name, String about, long form)
            implements Slow, FormWrite {}

    /** kb scan {@code path}, made absolute against the directory kb runs in. */
    record Scan(String path) implements Slow {}

    record Sync() implements Slow {}

    record Check() implements Slow {}

    record Doctor() implements Slow {}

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
