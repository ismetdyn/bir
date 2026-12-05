package io.github.ismetdyn.agentkb.client.tui;

import io.github.ismetdyn.agentkb.api.ConflictsAnswer.Conflict;
import io.github.ismetdyn.agentkb.api.EntityAnswer;
import io.github.ismetdyn.agentkb.api.ProposalsAnswer.Proposal;
import io.github.ismetdyn.agentkb.client.tui.EntityLines.Line;
import io.github.ismetdyn.agentkb.client.tui.Mode.Screen;
import java.util.ArrayList;
import java.util.List;
import java.util.function.ToIntFunction;
import org.jspecify.annotations.Nullable;

/**
 * The conflicts, proposals and stale screens as lines (the activity's are BatchLines'). Nothing is
 * left out for its status (invariant 12): a reviewed proposal is faded and marked, a closed fact
 * too. Every server text is one line (Line runs Keys.flat); a multi-line text is a line each.
 */
final class ReviewLines {

    private static final String OPEN = "open";
    private static final String INDENT = "  ";

    private ReviewLines() {}

    static Line row(Conflict conflict) {
        return Line.plain(
                head(conflict)
                        + INDENT
                        + conflict.value()
                        + " ⇄ "
                        + String.join(", ", conflict.current()));
    }

    /** A reviewed proposal faded, its status in brackets. */
    static Line row(Proposal proposal) {
        boolean open = OPEN.equals(proposal.status());
        String target = proposal.target() == null ? "" : INDENT + "→ " + proposal.target();
        return new Line(
                proposal.id()
                        + INDENT
                        + proposal.kind()
                        + INDENT
                        + (open ? OPEN : "[" + proposal.status() + "]")
                        + INDENT
                        + "by "
                        + proposal.by()
                        + target,
                !open,
                false);
    }

    /**
     * The left column: the current values the server named, each with the source and day of its
     * fact once the record is loaded ({@code current} carries the value only).
     */
    static List<Line> current(Conflict conflict, @Nullable EntityAnswer entity) {
        List<Line> lines = new ArrayList<>(List.of(Line.plain(head(conflict))));
        for (String value : conflict.current()) {
            lines.add(Line.plain(value));
            if (entity != null && entity.id().equals(conflict.entity())) {
                entity.facts().stream()
                        .filter(fact -> fact.validTo() == null)
                        .filter(fact -> fact.key().equals(conflict.key()))
                        .filter(fact -> fact.env().equals(conflict.env()))
                        .filter(fact -> fact.value().equals(value))
                        .findFirst()
                        .ifPresent(
                                fact ->
                                        lines.add(
                                                Line.plain(
                                                        INDENT
                                                                + fact.source()
                                                                + " "
                                                                + EntityLines.date(
                                                                        fact.validFrom()))));
            }
        }
        return lines;
    }

    /** The right column: the waiting value, marked, with its source and day. */
    static List<Line> pending(Conflict conflict) {
        return List.of(
                Line.plain(head(conflict)),
                new Line(conflict.value(), false, true),
                Line.plain(
                        INDENT + conflict.source() + " " + EntityLines.date(conflict.validFrom())));
    }

    /** The proposal's head, then its content, evidence and review note, a line each, indented. */
    static List<Line> proposal(Proposal proposal) {
        List<Line> lines = new ArrayList<>(List.of(row(proposal)));
        indented(lines, "content", proposal.content());
        indented(lines, "evidence", proposal.evidence());
        indented(lines, "note", proposal.reviewNote());
        return lines;
    }

    /** Every fact of the stale record with the day it was last seen; the cursor picks one. */
    static List<Line> facts(EntityAnswer entity) {
        return entity.facts().stream()
                .map(
                        fact -> {
                            Line line = EntityLines.fact(fact);
                            return new Line(
                                    line.text() + "  seen " + EntityLines.date(fact.observedAt()),
                                    line.faded(),
                                    line.alert());
                        })
                .toList();
    }

    /** How many detail lines the screen has, the most the detail line can move to. */
    static int count(Review review, @Nullable EntityAnswer entity, Screen screen) {
        return switch (screen) {
            case CONFLICTS ->
                    lines(
                            review.conflicts.selected(),
                            c -> Math.max(current(c, entity).size(), pending(c).size()));
            case PROPOSALS -> lines(review.proposals.selected(), p -> proposal(p).size());
            case ACTIVITY -> lines(review.activity.batch(), b -> BatchLines.batch(b).size());
            case STALE -> lines(entity, e -> e.facts().size());
            case SECRETS -> lines(review.secrets.selected(), s -> ToolLines.secret(s).size());
            case CYPHER -> lines(review.cypher.selected(), r -> r.cells().size());
            case DOCUMENTS -> lines(review.document(), d -> ToolLines.document(d).size());
            case MAINTENANCE ->
                    lines(review.jobs.selected(), j -> ToolLines.output(review.runs, j).size());
            case RECORDS -> 0;
        };
    }

    private static <T> int lines(@Nullable T shown, ToIntFunction<T> count) {
        return shown == null ? 0 : count.applyAsInt(shown);
    }

    private static String head(Conflict conflict) {
        return conflict.entity() + INDENT + conflict.key() + " @" + conflict.env();
    }

    /** {@code title} and {@code text} a line each under it; nothing for no text. */
    private static void indented(List<Line> lines, String title, @Nullable String text) {
        if (text == null) {
            return;
        }
        lines.add(Line.plain(title));
        text.lines().forEach(line -> lines.add(Line.plain(INDENT + line)));
    }
}
