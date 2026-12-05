package io.github.ismetdyn.agentkb.server;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * The server half of the Windows data dir contract: kb run puts its {@code --file} file in {@code
 * run} under the data dir it resolves by the same rule (kb may not depend on the server, so the
 * rule is written twice). Both sides read fixtures/paths/windows-data-dir.json; the kb half is
 * KbRunWindowsDirTest.
 */
class WindowsDataDirContractTest {

    private static final Path TABLE = Path.of("..", "fixtures", "paths", "windows-data-dir.json");

    @Test
    void the_server_resolves_each_data_dir_of_the_shared_table() throws IOException {
        JsonNode table = JsonMapper.shared().readTree(Files.readString(TABLE));
        Path home = Path.of(table.get("home").asString());

        assertThat(table.get("cases").values()).isNotEmpty();
        for (JsonNode each : table.get("cases")) {
            Map<String, String> env = new HashMap<>();
            each.get("env").properties().forEach(e -> env.put(e.getKey(), e.getValue().asString()));
            assertThat(AgentkbPaths.resolve("Windows 11", env, home, path -> false).dataDir())
                    .as(env.toString())
                    .isEqualTo(Path.of(each.get("dataDir").asString()));
        }
    }
}
