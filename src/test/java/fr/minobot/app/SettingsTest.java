package fr.minobot.app;

import fr.minobot.core.domain.DofusClass;
import fr.minobot.core.domain.Sex;
import fr.minobot.i18n.Language;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/** The live configuration: what the overlay changes, and who hears about it. */
class SettingsTest {

    @Nested
    class Changing {

        @Test
        @DisplayName("a change is visible to everyone reading through the settings")
        void swapsTheConfiguration() {
            final var settings = TestConfigs.settings(Map.of("characters", TestConfigs.characters("Bravo")));

            settings.update(config -> config.withCharacterOrder(List.of("Alpha", "Bravo")));

            assertThat(settings.get().characterOrder()).containsExactly("Alpha", "Bravo");
        }

        @Test
        @DisplayName("the listeners are told, and are handed the configuration that took effect")
        void notifiesTheListeners() {
            final var settings = TestConfigs.settings(Map.of());
            final var seen = new ArrayList<String>();
            settings.onChange(config -> seen.add(Feature.GROUP_INVITE.hotkeyIn(config)));

            settings.update(config -> config.withHotkey(Feature.GROUP_INVITE, "F7"));

            assertThat(seen).containsExactly("F7");
        }

        @Test
        @DisplayName("a change swaps in a new Config and never mutates the old one")
        void keepsTheChangeInMemory() {
            final var initial = TestConfigs.with(Map.of("characters", TestConfigs.characters("Bravo")));
            final var settings = new Settings(initial);

            settings.update(config -> config.withCharacterOrder(List.of("Alpha")));

            assertThat(initial.characterOrder())
                    .as("the Config that was loaded is untouched — Settings swaps, never edits in place")
                    .containsExactly("Bravo");
        }
    }

    @Nested
    class Editing {

        @Test
        @DisplayName("rebinding one feature leaves every other key where it was")
        void changesOneHotkeyOnly() {
            final var config = TestConfigs.with(Map.of()).withHotkey(Feature.GROUP_INVITE, "F7");

            assertThat(Feature.GROUP_INVITE.hotkeyIn(config)).isEqualTo("F7");
            assertThat(Feature.MULTICLICK.hotkeyIn(config)).isEqualTo("x1");
            assertThat(Feature.WINDOW_CYCLE_NEXT.hotkeyIn(config)).isEqualTo("x2");
            assertThat(Feature.WINDOW_CYCLE_PREV.hotkeyIn(config)).isEqualTo("shift+x2");
            assertThat(Feature.WINDOW_REORDER.hotkeyIn(config)).isEqualTo("F9");
            assertThat(Feature.RESET_WINDOWS.hotkeyIn(config)).isEqualTo("shift+x1");
        }

        @Test
        @DisplayName("a blank hotkey is how a feature is turned off — there is no enabled flag")
        void clearingAHotkeyDisablesTheFeature() {
            final var config = TestConfigs.with(Map.of()).withHotkey(Feature.WINDOW_REORDER, "");

            assertThat(Feature.WINDOW_REORDER.hotkeyIn(config)).isEmpty();
        }

        @Test
        @DisplayName("a hotkey set to null in config.json reads as off, and does not blow up")
        void readsANullHotkeyAsBlank() {
            final var config = new Config("INFO", "x1", List.of(), "shift+x1", null,
                    List.of(), "", "x2", "shift+x2", "F9", "F10", "shift+middle", 1.5, false, false, false, false, null);

            assertThat(Feature.GROUP_INVITE.hotkeyIn(config)).isEmpty();
        }
    }

    @Nested
    class MainCharacter {

        /** Alpha leads the order, Bravo wears the crown. */
        private static Config crowned() {
            return TestConfigs.with(Map.of(
                    "characters", TestConfigs.characters("Alpha", "Bravo", "Charlie"),
                    "main_character", "Bravo"));
        }

        @Test
        @DisplayName("no character is crowned by default: the main is the first of the order")
        void crownsNobodyByDefault() {
            assertThat(Config.defaults().mainCharacter()).isEmpty();
        }

        @Test
        @DisplayName("a main_character set to null in config.json reads as none, and does not blow up")
        void readsANullMainCharacterAsBlank() {
            final var config = new Config("INFO", "x1", List.of(), "shift+x1", "F8",
                    List.of(), null, "x2", "shift+x2", "F9", "F10", "shift+middle", 1.5, false, false, false, false,
                    null);

            assertThat(config.mainCharacter()).isEmpty();
        }

        @Test
        @DisplayName("crowning a character changes the main, and nothing else")
        void crownsACharacter() {
            final var before = TestConfigs.with(Map.of(
                    "characters", TestConfigs.characters("Alpha", "Bravo"),
                    "group_invite_hotkey", "F7"));

            final var after = before.withMainCharacter("Bravo");

            assertThat(after.mainCharacter()).isEqualTo("Bravo");
            assertThat(after)
                    .as("the crown is a single setting: the order, the pins and the keys stay as they were")
                    .usingRecursiveComparison().ignoringFields("mainCharacter").isEqualTo(before);
        }

        @Test
        @DisplayName("every other edit keeps the crown where it is")
        void everyOtherEditKeepsTheCrown() {
            final var crowned = crowned();

            assertThat(List.of(
                    crowned.withHotkey(Feature.GROUP_INVITE, "F7"),
                    crowned.withCharacterOrder(List.of("Charlie", "Bravo", "Alpha")),
                    crowned.withMulticlickExclude(List.of("Alpha")),
                    crowned.withOverlayScale(2.0),
                    crowned.withAutoPassTurn(true),
                    crowned.withAutoAcceptTrade(false),
                    crowned.withEconome(true),
                    crowned.withSpellSetup(true),
                    crowned.withLanguage(Language.EN),
                    crowned.withCharacterClass("Alpha", DofusClass.IOP),
                    crowned.withCharacterSex("Alpha", Sex.FEMALE),
                    crowned.withoutCharacter("Alpha")))
                    .extracting(Config::mainCharacter)
                    .containsOnly("Bravo");
        }

        @Test
        @DisplayName("forgetting the crowned character takes the crown with it")
        void forgettingTheMainUncrownsIt() {
            assertThat(crowned().withoutCharacter("Bravo").mainCharacter()).isEmpty();
        }

        @Test
        @DisplayName("forgetting the crowned character un-crowns them whatever the case the crown was saved in")
        void forgettingTheMainUncrownsItWhateverItsCase() {
            final var crowned = TestConfigs.with(Map.of(
                    "characters", TestConfigs.characters("Alpha", "Bravo"),
                    "main_character", "bravo"));

            assertThat(crowned.withoutCharacter("Bravo").mainCharacter()).isEmpty();
        }

        @Test
        @DisplayName("forgetting another character leaves the crown where it is")
        void forgettingAnotherKeepsTheMain() {
            assertThat(crowned().withoutCharacter("Charlie").mainCharacter()).isEqualTo("Bravo");
        }

        @Test
        @DisplayName("crowning another character moves the crown: there is only ever one")
        void crowningAgainMovesTheCrown() {
            assertThat(crowned().withMainCharacter("Charlie").mainCharacter()).isEqualTo("Charlie");
        }
    }
}
