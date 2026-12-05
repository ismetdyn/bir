package io.github.ismetdyn.agentkb.client.tui;

import io.github.ismetdyn.agentkb.client.tui.Forms.Question;
import io.github.ismetdyn.agentkb.client.tui.Mode.Focus;
import io.github.ismetdyn.agentkb.client.tui.Mode.Screen;
import java.util.List;
import java.util.function.Function;
import java.util.function.LongFunction;
import org.jspecify.annotations.Nullable;

/**
 * The single command table (tui-gui-references §1.3): the keys of the list and the detail, the
 * {@code :} palette and the {@code ?} help all read it, so a key and its palette row do the same
 * (TuiStateTest). Its order is the help's. Keys outside it (arrows, j/k, PgUp/PgDn, Esc, Ctrl+C)
 * only move or leave. Every write of a review screen asks first (Questions).
 */
final class Commands {

    private static final Screen RECORDS = Screen.RECORDS;

    static final List<Command> ALL =
            List.of(
                    new Command(
                            "search",
                            "Search as you type",
                            "/",
                            RECORDS,
                            go(Focus.SEARCH),
                            s -> null),
                    new Command(
                            "open",
                            "Open the detail",
                            Keys.ENTER,
                            null,
                            go(Focus.DETAIL),
                            Commands::nothingSelected),
                    new Command(
                            "type",
                            "Browse the next entity type",
                            "t",
                            RECORDS,
                            s -> List.of(s.listing.nextType(s.forms.schema())),
                            s -> s.forms.schema() == null ? "the schema is not loaded" : null),
                    new Command(
                            "edit",
                            "Edit aliases and summary",
                            "e",
                            RECORDS,
                            s -> form(s, id -> FormTemplates.edit(id, s.detail.entity())),
                            Commands::needsEntity),
                    new Command(
                            "fact",
                            "Add a fact",
                            "a",
                            RECORDS,
                            s ->
                                    form(
                                            s,
                                            id ->
                                                    FormTemplates.fact(
                                                            id,
                                                            s.detail.entity().id(),
                                                            s.forms.schema())),
                            Commands::needsEntity),
                    new Command(
                            "relation",
                            "Add a relation",
                            "r",
                            RECORDS,
                            s ->
                                    form(
                                            s,
                                            id ->
                                                    FormTemplates.relation(
                                                            id,
                                                            s.detail.entity().id(),
                                                            s.forms.schema())),
                            Commands::needsEntity),
                    new Command(
                            "archive",
                            "Archive the record",
                            "d",
                            RECORDS,
                            s -> ask(s, Questions.archive(s.detail.entity().id())),
                            s -> s.detail.isArchived() ? "archived already" : needsEntity(s)),
                    new Command(
                            "unarchive",
                            "Unarchive the record",
                            "u",
                            RECORDS,
                            s -> List.of(new Intent.Unarchive(s.detail.entity().id())),
                            s ->
                                    needsEntity(s) != null || s.detail.isArchived()
                                            ? needsEntity(s)
                                            : "not archived"),
                    new Command(
                            "reload", "Reload the screen", "", null, Commands::reload, s -> null),
                    screen("conflicts", "Conflicts: the values waiting", "c", Screen.CONFLICTS),
                    screen("proposals", "Proposals: accept or reject", "p", Screen.PROPOSALS),
                    screen("activity", "Activity: the batches, revert", "l", Screen.ACTIVITY),
                    screen("stale", "Stale: the facts to check again", "s", Screen.STALE),
                    new Command(
                            "records",
                            "Back to the records",
                            "",
                            null,
                            Commands::records,
                            s -> null),
                    new Command(
                            "accept-new",
                            "Take the waiting value",
                            "n",
                            Screen.CONFLICTS,
                            s -> ask(s, Questions.resolve(s.review.conflicts.selected(), true)),
                            Commands::noConflict),
                    new Command(
                            "keep-old",
                            "Keep the current value",
                            "o",
                            Screen.CONFLICTS,
                            s -> ask(s, Questions.resolve(s.review.conflicts.selected(), false)),
                            Commands::noConflict),
                    new Command(
                            "accept",
                            "Accept the proposal",
                            "y",
                            Screen.PROPOSALS,
                            s -> ask(s, Questions.accept(s.review.proposals.selected())),
                            s -> Questions.reviewed(s.review.proposals.selected())),
                    new Command(
                            "reject",
                            "Reject the proposal, with a note",
                            "x",
                            Screen.PROPOSALS,
                            s -> ask(s, Questions.reject(s.review.proposals.selected())),
                            s -> Questions.reviewed(s.review.proposals.selected())),
                    new Command(
                            "filter",
                            "Filter by source and time",
                            "f",
                            Screen.ACTIVITY,
                            s -> form(s, id -> FormTemplates.filter(id, s.review)),
                            s -> null),
                    new Command(
                            "revert",
                            "Revert the batch",
                            "z",
                            Screen.ACTIVITY,
                            s -> ask(s, Questions.revert(s.review.batches.selected())),
                            s ->
                                    s.review.activity.revertBlocked(
                                            s.review.batches.selected() == null
                                                    ? null
                                                    : s.review.batches.selected().batch())),
                    new Command(
                            "verify",
                            "Verified: write the same value as user",
                            "v",
                            Screen.STALE,
                            s ->
                                    ask(
                                            s,
                                            Questions.verify(
                                                    s.detail.entity().id(), Questions.fact(s))),
                            Questions::unverifiable),
                    new Command(
                            "add-entity",
                            "Add an entity: type and id",
                            "+",
                            RECORDS,
                            s -> form(s, id -> FormTemplates.entity(id, s.forms.schema())),
                            s -> null),
                    new Command(
                            "close",
                            "Close the fact or relation at the detail line",
                            "-",
                            RECORDS,
                            s -> ask(s, Questions.close(s.detail.entity().id(), s.detail.item())),
                            Questions::unclosable),
                    new Command(
                            "cypher",
                            "Cypher console, read-only",
                            "Q",
                            null,
                            s -> form(s, id -> FormTemplates.cypher(id, s.review)),
                            s -> null),
                    screen(
                            "secrets",
                            "Secrets: names and placeholders, never a value",
                            "S",
                            Screen.SECRETS),
                    screen(
                            "documents",
                            "Documents: the store, newest first",
                            "D",
                            Screen.DOCUMENTS),
                    new Command(
                            "add-document",
                            "Add a file to the document store",
                            "i",
                            Screen.DOCUMENTS,
                            s -> form(s, FormTemplates::document),
                            s -> null),
                    new Command(
                            "maintenance",
                            "Maintenance: scan, sync, check, doctor",
                            "m",
                            null,
                            s -> {
                                s.mode.show(Screen.MAINTENANCE);
                                return List.of();
                            },
                            s -> null),
                    job(
                            Jobs.Job.SCAN,
                            "Scan a project directory",
                            s -> form(s, FormTemplates::scan)),
                    job(
                            Jobs.Job.SYNC,
                            "Sync: merge the remote, commit, push",
                            s -> ask(s, Questions.sync())),
                    job(
                            Jobs.Job.CHECK,
                            "Check the graph, snapshot and repository",
                            s -> List.of(new Intent.Check())),
                    job(
                            Jobs.Job.DOCTOR,
                            "Doctor: git, git-lfs, repo, data dir",
                            s -> List.of(new Intent.Doctor())),
                    new Command("help", "Show the keys", "?", null, overlay(Focus.HELP), s -> null),
                    new Command(
                            "palette",
                            "Command palette",
                            ":",
                            null,
                            s -> {
                                s.palette.reset();
                                s.mode.overlay(Focus.PALETTE);
                                return List.of();
                            },
                            s -> null),
                    new Command(
                            "quit", "Quit", "q", null, s -> List.of(new Intent.Quit()), s -> null));

    private Commands() {}

    /** The command bound to {@code token} (Keys.token), if any. */
    static @Nullable Command find(String token) {
        return token.isEmpty()
                ? null
                : ALL.stream().filter(c -> c.key().equals(token)).findFirst().orElse(null);
    }

    /** The records screen again, its list asked for again: a review write may have changed it. */
    static List<Intent> records(TuiState s) {
        s.mode.show(RECORDS);
        return List.of(s.listing.load(false));
    }

    /** The screen's list again; the maintenance screen's jobs are not a server list. */
    private static List<Intent> reload(TuiState s) {
        return switch (s.mode.screen()) {
            case RECORDS -> List.of(new Intent.LoadSchema(), s.listing.load(false));
            case MAINTENANCE -> List.of();
            default -> List.of(s.review.load(s.mode.screen()));
        };
    }

    /** A maintenance job, on its screen, by its key; one run at a time. */
    private static Command job(Jobs.Job job, String label, Function<TuiState, List<Intent>> run) {
        return new Command(
                job.id(), label, job.key(), Screen.MAINTENANCE, run, s -> s.jobs.blocked(job));
    }

    /** Shows a review screen and asks for its list. */
    private static Command screen(String id, String label, String key, Screen screen) {
        return new Command(
                id,
                label,
                key,
                null,
                s -> {
                    s.mode.show(screen);
                    return List.of(s.review.load(screen));
                },
                s -> null);
    }

    private static Function<TuiState, List<Intent>> go(Focus focus) {
        return s -> {
            s.mode.go(focus);
            return List.of();
        };
    }

    private static Function<TuiState, List<Intent>> overlay(Focus dialog) {
        return s -> {
            s.mode.overlay(dialog);
            return List.of();
        };
    }

    private static List<Intent> form(TuiState s, LongFunction<Form> template) {
        s.forms.open(template);
        s.mode.overlay(Focus.FORM);
        return List.of();
    }

    private static List<Intent> ask(TuiState s, Question question) {
        s.forms.ask(question);
        s.mode.overlay(Focus.CONFIRM);
        return List.of();
    }

    private static @Nullable String needsEntity(TuiState s) {
        return s.detail.blocked(s.listing.selectedId());
    }

    private static @Nullable String noConflict(TuiState s) {
        return s.review.conflicts.selected() == null ? "no conflict selected" : null;
    }

    private static @Nullable String nothingSelected(TuiState s) {
        Screen screen = s.mode.screen();
        boolean none =
                screen == RECORDS
                        ? s.listing.selectedId() == null
                        : s.review.rows(screen).selected() == null;
        return none ? Detail.NO_RECORD : null;
    }
}
