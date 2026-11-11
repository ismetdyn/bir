package io.github.ismetdyn.agentkb.client.tui;

import io.github.ismetdyn.agentkb.api.ActivityAnswer;
import io.github.ismetdyn.agentkb.api.ConflictsAnswer.Conflict;
import io.github.ismetdyn.agentkb.api.EntityAnswer;
import io.github.ismetdyn.agentkb.api.ProposalsAnswer.Proposal;
import io.github.ismetdyn.agentkb.api.SearchAnswer;
import io.github.ismetdyn.agentkb.client.tui.Forms.Question;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * The question before each write of kb tui, Cancel chosen first: what the write does in a line or
 * two and the record it is about, fixed when it is asked (CWE-367); and why a review write cannot
 * be asked now.
 */
final class Questions {

    static final String ACCEPT_NEW = "accept-new";
    static final String KEEP_OLD = "keep-old";

    private Questions() {}

    static Question archive(String id) {
        return new Question(
                "Archive",
                List.of("Archive " + id + "?", "Nothing is deleted; u unarchives it."),
                "Archive",
                new Intent.Archive(id),
                false,
                null);
    }

    /** ADR-0025 decision 11: accept-new writes the waiting value as user, keep-old closes it. */
    static Question resolve(Conflict conflict, boolean acceptNew) {
        String what = conflict.key() + " @" + conflict.env() + " of " + conflict.entity();
        String current = String.join(", ", conflict.current());
        List<String> lines =
                acceptNew
                        ? List.of(
                                "Make " + conflict.value() + " the current " + what + "?",
                                "It is written as user; " + current + " closes.")
                        : List.of(
                                "Keep " + current + " as " + what + "?",
                                "The waiting " + conflict.value() + " closes.");
        return new Question(
                "Conflict",
                lines,
                acceptNew ? "Accept new" : "Keep old",
                new Intent.Resolve(conflict.id(), acceptNew ? ACCEPT_NEW : KEEP_OLD),
                false,
                null);
    }

    /** ADR-0025 decisions 12 and 17: the server applies it; a schema accept is never reverted. */
    static Question accept(Proposal proposal) {
        return new Question(
                "Proposal",
                List.of(
                        "Accept " + proposal.kind() + " proposal " + proposal.id() + "?",
                        "schema".equals(proposal.kind())
                                ? "The schema changes; this is never reverted."
                                : "The server applies it; kb revert --batch undoes it."),
                "Accept",
                new Intent.Accept(proposal.id()),
                false,
                null);
    }

    /** ADR-0025 decision 18: the note is kept with the proposal; letters typed are the note's. */
    static Question reject(Proposal proposal) {
        return new Question(
                "Proposal",
                List.of(
                        "Reject " + proposal.kind() + " proposal " + proposal.id() + "?",
                        "Type why (optional); it is kept with the proposal."),
                "Reject",
                new Intent.Reject(proposal.id(), null),
                false,
                "");
    }

    /** The counts of the batch row, so what goes is known before (tui-gui-references §2). */
    static Question revert(ActivityAnswer.Batch batch) {
        return new Question(
                "Revert",
                List.of(
                        "Revert batch " + batch.batch() + "?",
                        batch.opened()
                                + " opened records are deleted, "
                                + batch.closed()
                                + " closed ones reopen, "
                                + batch.revised()
                                + " edits go back.",
                        "A secret it opened loses its value for good."),
                "Revert",
                new Intent.Revert(batch.batch()),
                false,
                null);
    }

    /** ADR-0022 #22: the same value from user; a lower source's fact is replaced, user's seen. */
    static Question verify(String entity, EntityAnswer.Fact fact) {
        return new Question(
                "Verified",
                List.of(
                        "Verified "
                                + fact.key()
                                + " @"
                                + fact.env()
                                + " = "
                                + fact.value()
                                + " on "
                                + entity
                                + "?",
                        "The server writes its stored value again as user; nothing else"
                                + " changes."),
                "Verified",
                new Intent.Verify(fact.id(), entity, fact.key()),
                false,
                null);
    }

    /** Only an open proposal is accepted or rejected; a reviewed one says how it went. */
    static @Nullable String reviewed(@Nullable Proposal proposal) {
        if (proposal == null) {
            return "no proposal selected";
        }
        return "open".equals(proposal.status()) ? null : proposal.status() + " already";
    }

    /** The fact the stale detail's line is at, once the selected record came. */
    static EntityAnswer.@Nullable Fact fact(TuiState s) {
        EntityAnswer entity = s.detail.entity();
        SearchAnswer.Hit hit = s.review.stale.selected();
        int line = s.review.stale.line();
        boolean shown = entity != null && hit != null && entity.id().equals(hit.id());
        return shown && line < entity.facts().size() ? entity.facts().get(line) : null;
    }

    /**
     * A closed fact is history, and one waiting as a conflict is the conflicts screen's: writing it
     * again as user would resolve it (ADR-0022 #23).
     */
    static @Nullable String unverifiable(TuiState s) {
        if (s.review.stale.selected() == null) {
            return Detail.NO_RECORD;
        }
        EntityAnswer.Fact fact = fact(s);
        if (fact == null) {
            return "the record is still loading";
        }
        if (fact.validTo() != null) {
            return "a closed fact is history";
        }
        return "conflict".equals(fact.status()) ? "it waits as a conflict; c resolves it" : null;
    }
}
