package io.github.ismetdyn.agentkb.client.tui;

import io.github.ismetdyn.agentkb.api.ActivityAnswer;
import io.github.ismetdyn.agentkb.api.BatchAnswer;
import io.github.ismetdyn.agentkb.client.tui.EntityLines.Line;
import java.util.ArrayList;
import java.util.List;
import java.util.StringJoiner;
import org.jspecify.annotations.Nullable;

/**
 * The activity screen as lines: a batch per row (time, sources, opened/closed/revised counts, the
 * records it touched) and one batch's changes with whether it can be reverted now, as the server
 * said. A secret value is never in a change (the server leaves it out).
 */
final class BatchLines {

    private static final String GAP = "  ";
    // "2026-11-10T08:00" of an ISO-8601 time: day, hour and minute.
    private static final int MINUTE = "2026-01-01T00:00".length();

    private BatchLines() {}

    static Line row(ActivityAnswer.Batch batch) {
        return Line.plain(
                time(batch.at())
                        + GAP
                        + String.join(", ", batch.sources())
                        + GAP
                        + "+"
                        + batch.opened()
                        + " −"
                        + batch.closed()
                        + " ~"
                        + batch.revised()
                        + GAP
                        + String.join(", ", batch.entities()));
    }

    /** The batch, whether z reverts it or what blocks it, then its changes. */
    static List<Line> batch(BatchAnswer batch) {
        List<Line> lines = new ArrayList<>();
        lines.add(
                Line.plain(
                        batch.batch()
                                + GAP
                                + time(batch.at())
                                + GAP
                                + String.join(", ", batch.sources())));
        String blocked = Activity.blockedBy(batch);
        lines.add(
                blocked == null
                        ? Line.plain("revertible: z reverts it")
                        : new Line("blocked: " + blocked, false, true));
        lines.add(Line.plain(batch.changes().isEmpty() ? "Changes: none" : "Changes"));
        batch.changes().forEach(change -> lines.add(Line.plain(GAP + change(change))));
        if (batch.more() > 0) {
            lines.add(new Line(batch.more() + " more not shown", true, false));
        }
        return lines;
    }

    private static String change(BatchAnswer.Change change) {
        StringJoiner line = new StringJoiner(" ");
        line.add(change.change()).add(change.kind());
        add(line, change.entity());
        add(line, change.key());
        add(line, change.env() == null ? null : "@" + change.env());
        add(line, change.value());
        return line + " · " + change.source();
    }

    private static void add(StringJoiner line, @Nullable String part) {
        if (part != null) {
            line.add(part);
        }
    }

    /** {@code 2026-11-10 08:00} of an ISO-8601 time; a shorter text as it is. */
    private static String time(String at) {
        return at.length() > MINUTE ? at.substring(0, MINUTE).replace('T', ' ') : at;
    }
}
