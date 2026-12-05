package io.github.ismetdyn.agentkb.client;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/**
 * Where kb run puts a {@code --file} file on Windows: {@code run} in agentkb's data dir. The data
 * dir is the server's rule (AgentkbPaths) written again, so both sides read one table,
 * fixtures/paths/windows-data-dir.json (the server half is WindowsDataDirContractTest). A pure
 * function of the environment, so it runs on Linux.
 */
class KbRunWindowsDirTest {

    private static final Path TABLE = Path.of("..", "fixtures", "paths", "windows-data-dir.json");

    @Test
    @SuppressWarnings("unchecked")
    void the_run_dir_is_in_the_data_dir_the_server_resolves() throws IOException {
        Map<String, Object> table = (Map<String, Object>) Json.parse(Files.readString(TABLE));
        Path home = Path.of((String) table.get("home"));
        List<Map<String, Object>> cases = (List<Map<String, Object>>) table.get("cases");

        assertThat(cases).isNotEmpty();
        for (Map<String, Object> each : cases) {
            Map<String, String> env = (Map<String, String>) each.get("env");
            assertThat(RunCommand.windowsRunDir(env, home))
                    .as(env.toString())
                    .isEqualTo(Path.of((String) each.get("dataDir")).resolve("run"));
        }
    }
}
