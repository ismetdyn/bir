package io.github.ismetdyn.agentkb.client.tui;

import io.github.ismetdyn.agentkb.api.CheckAnswer;
import io.github.ismetdyn.agentkb.api.CypherAnswer;
import io.github.ismetdyn.agentkb.api.DoctorAnswer;
import io.github.ismetdyn.agentkb.api.DocumentAnswer;
import io.github.ismetdyn.agentkb.api.ScanAnswer;
import io.github.ismetdyn.agentkb.api.SecretsAnswer;
import io.github.ismetdyn.agentkb.api.SyncAnswer;
import io.github.ismetdyn.agentkb.client.tui.EntityLines.Line;
import java.util.ArrayList;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * The secrets, cypher, documents and maintenance screens as lines; a job's output reads as its kb
 * command prints it. A secret is its id, name, env and placeholder and whether this machine holds
 * its value; the value itself is never asked for (invariant 2). A Cypher cell is one line (Line
 * runs Keys.flat).
 */
final class ToolLines {

    private static final String INDENT = "  ";
    private static final String CELLS = " │ ";

    private ToolLines() {}

    static Line row(SecretsAnswer.Secret secret) {
        return new Line(
                secret.id() + INDENT + secret.placeholder() + INDENT + held(secret),
                !secret.hasValue(),
                false);
    }

    static List<Line> secret(SecretsAnswer.Secret secret) {
        return List.of(
                Line.plain(secret.id()),
                Line.plain("name: " + secret.name()),
                Line.plain("env: " + secret.env()),
                Line.plain("placeholder: " + secret.placeholder()),
                Line.plain(held(secret)),
                new Line("kb run puts the value in; kb tui never shows it", true, false));
    }

    /** The column names as the table's head. */
    static Line head(List<String> columns) {
        return new Line(String.join(CELLS, columns), true, false);
    }

    static Line row(CypherAnswer.Row row) {
        return Line.plain(String.join(CELLS, row.cells()));
    }

    /** The selected row a cell a line, under its column's name. */
    static List<Line> cells(List<String> columns, CypherAnswer.Row row) {
        List<Line> lines = new ArrayList<>();
        for (int i = 0; i < row.cells().size(); i++) {
            String column = i < columns.size() ? columns.get(i) : "#" + (i + 1);
            lines.add(Line.plain(column + ": " + row.cells().get(i)));
        }
        return lines;
    }

    static Line row(DocumentAnswer document) {
        return Line.plain(
                document.id()
                        + INDENT
                        + orDash(document.name())
                        + INDENT
                        + EntityLines.date(document.addedAt()));
    }

    /** kb doc show's fields, a line each; a field the server left out is a dash. */
    static List<Line> document(DocumentAnswer document) {
        return List.of(
                Line.plain(document.id()),
                Line.plain("name: " + orDash(document.name())),
                Line.plain("mime: " + orDash(document.mime())),
                Line.plain("size: " + (document.size() == null ? "-" : document.size() + " bytes")),
                Line.plain("sha256: " + orDash(document.sha256())),
                Line.plain("origin: " + orDash(document.origin())),
                Line.plain("added: " + orDash(document.addedAt())),
                Line.plain("path: " + orDash(document.path())),
                Line.plain(
                        "about: "
                                + (document.about().isEmpty()
                                        ? "-"
                                        : String.join(", ", document.about()))));
    }

    /** A job's row: its key, its name and how its last run went. */
    static Line row(Jobs.Job job, Jobs jobs) {
        String state;
        if (jobs.isRunning(job)) {
            state = "running…";
        } else if (jobs.isWaiting(job)) {
            state = "waiting…";
        } else if (!jobs.hasRun(job)) {
            state = "not run";
        } else {
            state = jobs.hasFailed(job) ? "failed" : "done";
        }
        return new Line(job.key() + " " + job.id() + INDENT + state, false, jobs.hasFailed(job));
    }

    /** The job's last output; while it runs, or before it ran, a word on that. */
    static List<Line> output(Jobs jobs, Jobs.Job job) {
        if (jobs.isRunning(job)) {
            return List.of(new Line("running… the other screens keep working", true, false));
        }
        if (jobs.isWaiting(job)) {
            return List.of(new Line("waiting… it starts when the job before it ends", true, false));
        }
        return jobs.hasRun(job)
                ? jobs.output(job)
                : List.of(new Line("not run yet; " + job.key() + " starts it", true, false));
    }

    /** As kb scan prints it. */
    static List<Line> scan(ScanAnswer answer) {
        List<Line> lines = new ArrayList<>();
        lines.add(
                Line.plain(
                        "scanned "
                                + answer.project()
                                + " ("
                                + answer.repo()
                                + "): "
                                + answer.files()
                                + " files; batch "
                                + answer.batch()));
        items(lines, "new entities", answer.newEntities());
        lines.add(
                Line.plain(
                        "facts: "
                                + answer.added()
                                + " added, "
                                + answer.refreshed()
                                + " refreshed, "
                                + answer.closed()
                                + " closed, "
                                + answer.conflicts()
                                + " conflicts"));
        items(lines, "secrets (values stay on this machine)", answer.secrets());
        items(lines, "findings", answer.findings());
        items(lines, "skipped", answer.skipped());
        return lines;
    }

    /** As kb sync prints it. */
    static List<Line> sync(SyncAnswer answer) {
        return List.of(
                Line.plain(
                        (answer.commit() == null
                                        ? "no new commit (nothing changed)"
                                        : "commit " + answer.commit())
                                + (answer.pushed()
                                        ? ", pushed to the remote"
                                        : ", kept in the local repository only (no remote)")),
                Line.plain(
                        answer.nodes()
                                + " nodes and "
                                + answer.edges()
                                + " edges written, "
                                + answer.conflicts()
                                + " conflicts found (each has a conflict signal)"));
    }

    /** As kb check prints it: a problem a line, then clean or how many. */
    static List<Line> check(CheckAnswer answer) {
        List<Line> lines = new ArrayList<>();
        for (CheckAnswer.Problem problem : answer.problems()) {
            lines.add(
                    new Line(
                            problem.kind() + " " + problem.id() + ": " + problem.detail(),
                            false,
                            true));
        }
        lines.add(Line.plain(answer.clean() ? "clean" : answer.problems().size() + " problems"));
        return lines;
    }

    /** As kb doctor prints it: a check a line, a failed one in red with its hint. */
    static List<Line> doctor(DoctorAnswer answer) {
        return answer.checks().stream()
                .map(
                        check ->
                                new Line(
                                        check.name()
                                                + INDENT
                                                + (check.ok() ? "ok" : "fail")
                                                + (check.hint() == null
                                                        ? ""
                                                        : INDENT + check.hint()),
                                        false,
                                        !check.ok()))
                .toList();
    }

    /** {@code title: a, b} for a non-empty list, as AnswerText.items. */
    private static void items(List<Line> lines, String title, List<String> items) {
        if (!items.isEmpty()) {
            lines.add(Line.plain(title + ": " + String.join(", ", items)));
        }
    }

    private static String orDash(@Nullable String text) {
        return text == null ? "-" : text;
    }

    private static String held(SecretsAnswer.Secret secret) {
        return secret.hasValue() ? "value on this machine" : "no value on this machine";
    }
}
