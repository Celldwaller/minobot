package fr.minobot.app;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class ConfigLoaderTest {

    @Test
    void createsTheFileWithDefaultsWhenNoneExists(@TempDir Path dir) {
        Path configPath = dir.resolve("config.json");

        Config config = ConfigLoader.load(configPath);

        assertThat(Files.exists(configPath)).as("config.json should have been generated").isTrue();
        assertThat(config).isEqualTo(Config.defaults());
    }

    @Test
    void generatedFileReloadsToTheSameConfig(@TempDir Path dir) {
        Path configPath = dir.resolve("config.json");
        ConfigLoader.load(configPath);

        assertThat(ConfigLoader.load(configPath)).isEqualTo(Config.defaults());
    }

    @Test
    void keysAbsentFromTheFileKeepTheirDefault(@TempDir Path dir) throws IOException {
        Path configPath = dir.resolve("config.json");
        Files.writeString(configPath, """
                {
                  "log_level": "DEBUG",
                  "characters": [{ "name": "Bravo" }, { "name": "Echo" }]
                }
                """);

        Config config = ConfigLoader.load(configPath);

        assertThat(config.logLevel()).isEqualTo("DEBUG");
        assertThat(config.characterOrder()).isEqualTo(List.of("Bravo", "Echo"));
        // Untouched keys must not collapse to null — a blank hotkey is a disabled feature.
        assertThat(config.multiclickHotkey()).isEqualTo("x1");
        assertThat(config.groupInviteHotkey()).isEqualTo("F8");
        assertThat(config.multiclickExclude()).isEmpty();
    }

    @Test
    void malformedFileFallsBackToDefaults(@TempDir Path dir) throws IOException {
        Path configPath = dir.resolve("config.json");
        Files.writeString(configPath, "{ not json");

        assertThat(ConfigLoader.load(configPath)).isEqualTo(Config.defaults());
    }

    @Test
    @DisplayName("a setting dropped from the record is ignored, not a crash on an old config.json")
    void ignoresUnknownKeys(@TempDir Path dir) throws IOException {
        Path configPath = dir.resolve("config.json");
        Files.writeString(configPath, """
                {
                  "multiclick_button": "right",
                  "smart_focus_enabled": false
                }
                """);

        assertThat(ConfigLoader.load(configPath)).isEqualTo(Config.defaults());
    }

    @Test
    @DisplayName("overlay.json overrides config.json — the persisted order and keybind win")
    void overlayStateOverridesConfig(@TempDir Path dir) throws IOException {
        Path configPath = dir.resolve("config.json");
        Path overlayPath = dir.resolve("overlay.json");
        Files.writeString(configPath, """
                {
                  "characters": [{ "name": "Alpha" }, { "name": "Bravo" }],
                  "group_invite_hotkey": "F8"
                }
                """);
        Files.writeString(overlayPath, """
                {
                  "characters": [{ "name": "Bravo" }, { "name": "Alpha" }],
                  "group_invite_hotkey": "F7"
                }
                """);

        Config config = ConfigLoader.load(configPath, overlayPath);

        assertThat(config.characterOrder()).containsExactly("Bravo", "Alpha");
        assertThat(config.groupInviteHotkey()).isEqualTo("F7");
    }

    @Test
    @DisplayName("with no overlay.json, config.json alone decides — the old behaviour")
    void withoutOverlayStateConfigDecides(@TempDir Path dir) throws IOException {
        Path configPath = dir.resolve("config.json");
        Path overlayPath = dir.resolve("overlay.json");
        Files.writeString(configPath, """
                { "characters": [{ "name": "Alpha" }, { "name": "Bravo" }] }
                """);

        Config config = ConfigLoader.load(configPath, overlayPath);

        assertThat(config.characterOrder()).containsExactly("Alpha", "Bravo");
    }

    @Test
    @DisplayName("a malformed overlay.json is ignored, not fatal: config.json is kept")
    void malformedOverlayStateKeepsConfig(@TempDir Path dir) throws IOException {
        Path configPath = dir.resolve("config.json");
        Path overlayPath = dir.resolve("overlay.json");
        Files.writeString(configPath, """
                { "characters": [{ "name": "Alpha" }, { "name": "Bravo" }] }
                """);
        Files.writeString(overlayPath, "{ not json");

        Config config = ConfigLoader.load(configPath, overlayPath);

        assertThat(config.characterOrder()).containsExactly("Alpha", "Bravo");
    }

    @Test
    @DisplayName("a config.json with no main_character crowns nobody: the main is the first of the order")
    void aMissingMainCharacterCrownsNobody(@TempDir Path dir) throws IOException {
        Path configPath = dir.resolve("config.json");
        Files.writeString(configPath, """
                { "characters": [{ "name": "Alpha" }, { "name": "Bravo" }] }
                """);

        assertThat(ConfigLoader.load(configPath).mainCharacter()).isEmpty();
    }

    @Test
    @DisplayName("a main_character written null in config.json crowns nobody, and does not blow up")
    void aNullMainCharacterCrownsNobody(@TempDir Path dir) throws IOException {
        Path configPath = dir.resolve("config.json");
        Files.writeString(configPath, """
                { "characters": [{ "name": "Alpha" }], "main_character": null }
                """);

        Config config = ConfigLoader.load(configPath);

        assertThat(config.mainCharacter()).isEmpty();
        assertThat(config.characterOrder()).as("the rest of the file still loads").containsExactly("Alpha");
    }

    @Test
    @DisplayName("overlay.json's main character overrides config.json's")
    void overlayStateOverridesTheMainCharacter(@TempDir Path dir) throws IOException {
        Path configPath = dir.resolve("config.json");
        Path overlayPath = dir.resolve("overlay.json");
        Files.writeString(configPath, """
                {
                  "characters": [{ "name": "Alpha" }, { "name": "Bravo" }],
                  "main_character": "Alpha"
                }
                """);
        Files.writeString(overlayPath, """
                { "main_character": "Bravo" }
                """);

        assertThat(ConfigLoader.load(configPath, overlayPath).mainCharacter()).isEqualTo("Bravo");
    }
}
