package io.github.ismetdyn.agentkb.client.tui;

import io.github.ismetdyn.agentkb.api.BatchAnswer;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * The activity screen's filter (source, since; null is all) and the batch on the right: which one
 * was asked for last and its answer once it came. An answer for another batch is dropped.
 */
final class Activity {

    private @Nullable String source;
    private @Nullable String since;
    private @Nullable String wanted;
    private @Nullable BatchAnswer batch;

    @Nullable String source() {
        return source;
    }

    @Nullable String since() {
        return since;
    }

    /** The batch asked for, once its answer came. */
    @Nullable BatchAnswer batch() {
        return batch;
    }

    /** What the filter form sent; an empty field filters nothing. */
    void filter(String newSource, String newSince) {
        source = newSource.isBlank() ? null : newSource;
        since = newSince.isBlank() ? null : newSince;
    }

    boolean isWanted(@Nullable String id) {
        return id != null && id.equals(wanted);
    }

    /** Asks for batch {@code id} unless it is asked for already (or none is selected). */
    List<Intent> want(@Nullable String id) {
        if (id == null || isWanted(id)) {
            return List.of();
        }
        wanted = id;
        batch = null;
        return List.of(new Intent.OpenBatch(id));
    }

    void loaded(String id, BatchAnswer answer) {
        if (isWanted(id)) {
            batch = answer;
        }
    }

    /** The list comes again: the selected batch is asked for again, it may have changed. */
    void forget() {
        wanted = null;
        batch = null;
    }

    /**
     * Why {@code selected} cannot be reverted now, null if it can: the server's {@code revertible}
     * and {@code blockedBy} decide, the client checks nothing of its own.
     */
    @Nullable String revertBlocked(@Nullable String selected) {
        if (selected == null) {
            return "no batch selected";
        }
        if (batch == null || !isWanted(selected)) {
            return "the batch is still loading";
        }
        return blockedBy(batch);
    }

    /**
     * Why the server will not revert the batch, null if it will: its {@code revertible} and, when
     * it names them, the later batches to revert first. The client infers no cause of its own.
     */
    static @Nullable String blockedBy(BatchAnswer answer) {
        if (answer.revertible()) {
            return null;
        }
        String blocked = "the server says this batch cannot be reverted";
        return answer.blockedBy().isEmpty()
                ? blocked
                : blocked
                        + "; revert these later batches first: "
                        + String.join(", ", answer.blockedBy());
    }
}
