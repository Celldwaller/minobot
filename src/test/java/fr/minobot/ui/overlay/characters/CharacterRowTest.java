package fr.minobot.ui.overlay.characters;

import fr.minobot.core.domain.Character;
import fr.minobot.i18n.Language;
import fr.minobot.i18n.Words;
import fr.minobot.ui.CharacterEntry;
import fr.minobot.ui.OverlayContent;
import fr.minobot.ui.overlay.characters.clazz.ClassIcons;
import fr.minobot.ui.utils.Scale;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import javax.swing.DefaultListModel;
import javax.swing.JList;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The crown at rest is the main character's alone: the faint one, the place to click to move it, is
 * offered only on the connected row under the pointer — never on a row that could not take it.
 */
class CharacterRowTest {

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    @DisplayName("the main character wears the whole crown, under the pointer or not")
    void theMainWearsTheWholeCrown(boolean hovered) {
        final var main = new CharacterEntry(new Character("Ama"), true, true);

        assertThat(CharacterRow.crownOpacity(main, hovered)).isEqualTo(1f);
    }

    @Test
    @DisplayName("a connected character under the pointer is offered a faint crown")
    void aHoveredConnectedRowIsOfferedAFaintCrown() {
        final var other = new CharacterEntry(new Character("Bob"), true, false);

        assertThat(CharacterRow.crownOpacity(other, true))
                .as("visible, but fainter than the main's")
                .isGreaterThan(0f)
                .isLessThan(1f);
    }

    @Test
    @DisplayName("a connected character not under the pointer shows no crown")
    void anIdleConnectedRowShowsNoCrown() {
        final var other = new CharacterEntry(new Character("Bob"), true, false);

        assertThat(CharacterRow.crownOpacity(other, false)).isZero();
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    @DisplayName("a disconnected character never shows a crown, under the pointer or not")
    void aDisconnectedRowNeverShowsACrown(boolean hovered) {
        final var away = new CharacterEntry(new Character("Cid"), false, false);

        assertThat(CharacterRow.crownOpacity(away, hovered)).isZero();
    }

    @Test
    @DisplayName("a window still logging in shows no crown, even under the pointer")
    void aLoginRowShowsNoCrown() {
        final var login = new CharacterEntry(new Character(OverlayContent.LOGGING_IN), true, false);

        assertThat(CharacterRow.crownOpacity(login, true)).isZero();
    }

    @Test
    @DisplayName("the row the table says is under the pointer is the one stamped with the faint crown")
    void theHoveredRowIsTheOneStampedWithTheFaintCrown() {
        final var model = new DefaultListModel<CharacterEntry>();
        model.addElement(new CharacterEntry(new Character("Ama"), true, false));
        model.addElement(new CharacterEntry(new Character("Bob"), true, false));
        final var list = new JList<>(model);
        final var row = new CharacterRow(new Scale(1.0), Words.in(Language.EN), new ClassIcons());

        row.hover(1);

        row.getListCellRendererComponent(list, model.get(0), 0, false, false);
        assertThat(row.crown()).as("the row beside it").isZero();
        row.getListCellRendererComponent(list, model.get(1), 1, false, false);
        assertThat(row.crown()).as("the row under the pointer")
                .isEqualTo(CharacterRow.crownOpacity(model.get(1), true))
                .isGreaterThan(0f);
    }

    @Test
    @DisplayName("once the pointer leaves, no row is stamped with a crown")
    void noRowIsStampedOnceThePointerLeaves() {
        final var model = new DefaultListModel<CharacterEntry>();
        model.addElement(new CharacterEntry(new Character("Bob"), true, false));
        final var list = new JList<>(model);
        final var row = new CharacterRow(new Scale(1.0), Words.in(Language.EN), new ClassIcons());

        row.hover(0);
        row.hover(-1);

        row.getListCellRendererComponent(list, model.get(0), 0, false, false);
        assertThat(row.crown()).isZero();
    }
}
