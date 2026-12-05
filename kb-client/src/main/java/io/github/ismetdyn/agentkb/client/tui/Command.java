package io.github.ismetdyn.agentkb.client.tui;

import io.github.ismetdyn.agentkb.client.tui.Mode.Screen;
import java.util.List;
import java.util.function.Function;
import org.jspecify.annotations.Nullable;

/**
 * One row of the single command table (Commands.ALL): the key of the list and the detail, the
 * {@code :} palette and the {@code ?} help all come from it, so a key and its palette row do the
 * same thing. {@code id} is stable English; {@code key} is empty for a palette-only command; {@code
 * on} is the screen it works on, null for every screen; {@code blocked} says why it cannot run now
 * there, null if it can.
 */
record Command(
        String id,
        String label,
        String key,
        @Nullable Screen on,
        Function<TuiState, List<Intent>> run,
        Function<TuiState, @Nullable String> blocked) {

    /** Why it cannot run now, null if it can: another screen first, then its own reason. */
    @Nullable String why(TuiState state) {
        if (on != null && on != state.mode.screen()) {
            return on == Screen.RECORDS
                    ? "only on the records screen (Esc)"
                    : "only on the " + on.label() + " screen";
        }
        return blocked.apply(state);
    }
}
