package io.github.ismetdyn.agentkb.client.tui;

import static dev.tamboui.toolkit.Toolkit.panel;
import static dev.tamboui.toolkit.Toolkit.row;
import static dev.tamboui.toolkit.Toolkit.text;

import dev.tamboui.toolkit.element.Element;
import dev.tamboui.toolkit.element.StyledElement;
import dev.tamboui.toolkit.elements.Panel;
import dev.tamboui.toolkit.elements.TextElement;
import io.github.ismetdyn.agentkb.api.BatchAnswer;
import io.github.ismetdyn.agentkb.api.ConflictsAnswer.Conflict;
import io.github.ismetdyn.agentkb.api.CypherAnswer;
import io.github.ismetdyn.agentkb.api.DocumentAnswer;
import io.github.ismetdyn.agentkb.api.EntityAnswer;
import io.github.ismetdyn.agentkb.api.ProposalsAnswer.Proposal;
import io.github.ismetdyn.agentkb.api.SecretsAnswer;
import io.github.ismetdyn.agentkb.client.tui.EntityLines.Line;
import io.github.ismetdyn.agentkb.client.tui.Mode.Focus;
import io.github.ismetdyn.agentkb.client.tui.Mode.Screen;
import java.util.ArrayList;
import java.util.List;

/**
 * The two panels of a review screen: its list (faded rows ○ and dim, the selection reversed, how
 * many more the server left out) and the selection's detail; a conflict's as two columns, current |
 * pending (tui-gui-references §1.6), a stale record's facts with the chosen one reversed.
 */
final class ReviewPanels {

    private static final String LOADING = "loading…";

    private ReviewPanels() {}

    static Panel list(TuiState state, int height) {
        Screen screen = state.mode.screen();
        Review review = state.review;
        Rows<?> rows = review.rows(screen);
        boolean table = screen == Screen.CYPHER;
        int visible = Math.max(1, table ? height - 1 : height);
        int first = Math.max(0, rows.at() - visible + 1);
        List<Element> lines = new ArrayList<>();
        if (table) {
            lines.add(drawn(ToolLines.head(review.columns())).bold());
        }
        for (int i = first; i < rows.items().size() && i < first + visible; i++) {
            lines.add(item(state, screen, i, i == rows.at()));
        }
        if (rows.items().isEmpty()) {
            lines.add(text(empty(screen)).dim());
        }
        if (rows.more() > 0) {
            // The documents' answer says only that more are left.
            String more = screen == Screen.DOCUMENTS ? "" : rows.more() + " ";
            lines.add(text(more + "more not shown").dim().length(1));
        }
        if (table && review.isTruncated()) {
            lines.add(text("truncated: the server left out rows past its limit").dim().length(1));
        }
        return panel(title(screen), lines.toArray(Element[]::new))
                .rounded()
                .borderColor(Panels.border(state, Focus.LIST));
    }

    /** The selection's detail from its line on; nothing selected is an empty panel. */
    static StyledElement<?> detail(TuiState state, int height) {
        Review review = state.review;
        EntityAnswer entity = state.detail.entity();
        return switch (state.mode.screen()) {
            case CONFLICTS -> {
                Conflict conflict = review.conflicts.selected();
                yield conflict == null
                        ? box(state, "Conflict", List.of(), 0)
                        : row(
                                        box(
                                                        state,
                                                        "Current",
                                                        ReviewLines.current(conflict, entity),
                                                        0)
                                                .fill(),
                                        box(state, "Pending", ReviewLines.pending(conflict), 0)
                                                .fill())
                                .fill();
            }
            case PROPOSALS -> {
                Proposal proposal = review.proposals.selected();
                yield box(
                        state,
                        "Proposal",
                        proposal == null ? List.of() : ReviewLines.proposal(proposal),
                        review.proposals.line());
            }
            case ACTIVITY -> {
                BatchAnswer batch = review.activity.batch();
                yield batch == null
                        ? loading(state, "Batch", review.batches.selected() != null)
                        : box(state, "Batch", BatchLines.batch(batch), review.batches.line());
            }
            case STALE -> facts(state, entity, height);
            case SECRETS, CYPHER, DOCUMENTS, MAINTENANCE -> tool(state);
            case RECORDS -> Panels.detail(state);
        };
    }

    /** The detail of the secrets, cypher, documents and maintenance screens. */
    private static Panel tool(TuiState state) {
        Review review = state.review;
        return switch (state.mode.screen()) {
            case SECRETS -> {
                SecretsAnswer.Secret secret = review.secrets.selected();
                yield box(
                        state,
                        "Secret",
                        secret == null ? List.of() : ToolLines.secret(secret),
                        review.secrets.line());
            }
            case CYPHER -> {
                CypherAnswer.Row row = review.cypher.selected();
                yield box(
                        state,
                        "Row",
                        row == null ? List.of() : ToolLines.cells(review.columns(), row),
                        review.cypher.line());
            }
            case DOCUMENTS -> {
                DocumentAnswer document = review.document();
                yield document == null
                        ? loading(state, "Document", review.documents.selected() != null)
                        : box(
                                state,
                                "Document",
                                ToolLines.document(document),
                                review.documents.line());
            }
            case MAINTENANCE -> {
                Jobs.Job job = review.jobs.selected();
                yield box(
                        state,
                        job == null ? "Output" : job.id(),
                        job == null ? List.of() : ToolLines.output(state.jobs, job),
                        review.jobs.line());
            }
            default -> throw new IllegalStateException("not a tool screen: " + state.mode.screen());
        };
    }

    private static String empty(Screen screen) {
        return switch (screen) {
            case STALE -> "nothing stale";
            case CYPHER -> "no rows";
            default -> "no " + screen.label();
        };
    }

    /** Row {@code i} of the screen's list; a stale hit is drawn as a search hit. */
    private static TextElement item(TuiState state, Screen screen, int i, boolean selected) {
        Review review = state.review;
        if (screen == Screen.STALE) {
            return Panels.row(Listing.Row.of(review.stale.items().get(i)), selected);
        }
        Line line =
                switch (screen) {
                    case CONFLICTS -> ReviewLines.row(review.conflicts.items().get(i));
                    case PROPOSALS -> ReviewLines.row(review.proposals.items().get(i));
                    case SECRETS -> ToolLines.row(review.secrets.items().get(i));
                    case CYPHER -> ToolLines.row(review.cypher.items().get(i));
                    case DOCUMENTS -> ToolLines.row(review.documents.items().get(i));
                    case MAINTENANCE -> ToolLines.row(review.jobs.items().get(i), state.jobs);
                    default -> BatchLines.row(review.batches.items().get(i));
                };
        String mark = line.faded() ? "○ " : "● ";
        TextElement drawn = drawn(new Line(mark + line.text(), line.faded(), line.alert()));
        return selected ? drawn.reversed() : drawn;
    }

    /** The stale record's facts; the one the line is at is reversed and kept in view. */
    private static Panel facts(TuiState state, EntityAnswer entity, int height) {
        boolean selected = state.review.stale.selected() != null;
        if (entity == null) {
            return loading(state, "Facts", selected);
        }
        List<Line> facts = ReviewLines.facts(entity);
        int at = state.review.stale.line();
        int first = Math.max(0, at - Math.max(1, height) + 1);
        List<Element> lines = new ArrayList<>();
        for (int i = first; i < facts.size(); i++) {
            TextElement drawn = drawn(facts.get(i));
            lines.add(i == at ? drawn.reversed() : drawn);
        }
        return panel(Keys.flat(entity.id()), lines.toArray(Element[]::new))
                .rounded()
                .borderColor(Panels.border(state, Focus.DETAIL));
    }

    /** {@code all} from line {@code from} on, in a detail panel. */
    private static Panel box(TuiState state, String title, List<Line> all, int from) {
        List<Element> lines = new ArrayList<>();
        all.subList(Math.min(from, all.size()), all.size()).forEach(line -> lines.add(drawn(line)));
        return panel(title, lines.toArray(Element[]::new))
                .rounded()
                .borderColor(Panels.border(state, Focus.DETAIL));
    }

    private static Panel loading(TuiState state, String title, boolean selected) {
        return box(state, title, selected ? List.of(new Line(LOADING, true, false)) : List.of(), 0);
    }

    private static TextElement drawn(Line line) {
        TextElement drawn = text(line.text()).ellipsis().length(1);
        if (line.faded()) {
            drawn.dim();
        }
        return line.alert() ? drawn.red() : drawn;
    }

    private static String title(Screen screen) {
        String label = screen.label();
        return Character.toUpperCase(label.charAt(0)) + label.substring(1);
    }
}
