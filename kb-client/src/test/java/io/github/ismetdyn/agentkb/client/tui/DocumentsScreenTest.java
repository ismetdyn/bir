package io.github.ismetdyn.agentkb.client.tui;

import static io.github.ismetdyn.agentkb.client.tui.TuiSamples.key;
import static io.github.ismetdyn.agentkb.client.tui.TuiSamples.type;
import static org.assertj.core.api.Assertions.assertThat;

import dev.tamboui.tui.event.KeyCode;
import io.github.ismetdyn.agentkb.client.MaintenanceApi;
import io.github.ismetdyn.agentkb.client.tui.EntityLines.Line;
import io.github.ismetdyn.agentkb.client.tui.Mode.Focus;
import io.github.ismetdyn.agentkb.client.tui.Mode.Screen;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * The documents screen of plan.md H8d: the store newest first, the selection's detail from {@code
 * GET /documents/{id}}, and a file added through kb doc add's upload (i).
 */
class DocumentsScreenTest {

    @Test
    void D_lists_the_documents_and_the_selection_is_read_by_id() {
        TuiState state = TuiSamples.ready();
        Intent.LoadReview load = ReviewSamples.load(state.onKey(key('D')));
        assertThat(load.screen()).isEqualTo(Screen.DOCUMENTS);

        List<Intent> follow =
                state.review.loaded(state.review.documents, load.seq(), ReviewSamples.DOCUMENTS, 1);

        assertThat(follow).containsExactly(new Intent.OpenDocument(ReviewSamples.DOC));
        state.review.documentLoaded(ReviewSamples.DOC, ReviewSamples.DOCUMENTS.get(0));
        assertThat(state.review.document()).isEqualTo(ReviewSamples.DOCUMENTS.get(0));
        assertThat(ToolLines.document(state.review.document()))
                .extracting(Line::text)
                .contains("about: ornek-proje, ornek-app-01", "mime: text/markdown");
    }

    @Test
    void i_sends_the_file_and_waits_in_the_form() {
        TuiState state = ReviewSamples.on(Screen.DOCUMENTS);

        state.onKey(key('i'));
        type(state, "notes/runbook.md");
        state.onKey(key(KeyCode.TAB));
        state.onKey(key(KeyCode.TAB));
        type(state, "ornek-app-01");
        long form = state.forms.form().id();

        assertThat(state.onKey(key(KeyCode.ENTER)))
                .containsExactly(
                        new Intent.AddDocument("notes/runbook.md", "", "ornek-app-01", form));
        assertThat(state.mode.focus()).isEqualTo(Focus.FORM);
    }

    @Test
    void a_refused_file_stays_in_the_form() {
        TuiState state = ReviewSamples.on(Screen.DOCUMENTS);
        state.onKey(key('i'));
        Intent sent = state.onKey(key(KeyCode.ENTER)).get(0);

        state.failed(sent, "no such file: ", false);

        assertThat(state.mode.focus()).isEqualTo(Focus.FORM);
        assertThat(state.forms.form().error()).isEqualTo("no such file: ");
    }

    @Test
    void an_added_document_closes_the_form_warns_if_compressed_and_lists_again() {
        TuiState state = ReviewSamples.on(Screen.DOCUMENTS);
        state.onKey(key('i'));
        type(state, "a.pdf");
        Intent.AddDocument sent = (Intent.AddDocument) state.onKey(key(KeyCode.ENTER)).get(0);

        List<Intent> again =
                state.documentAdded(
                        sent, new MaintenanceApi.AddedDocument(true, "doc:9", "/blobs/9", true));

        assertThat(state.mode.focus()).isEqualTo(Focus.LIST);
        assertThat(state.mode.message())
                .isEqualTo(
                        "added doc:9 (/blobs/9); compressed or a container: content inside it"
                                + " was not scanned for secrets");
        assertThat(ReviewSamples.load(again).screen()).isEqualTo(Screen.DOCUMENTS);
    }
}
