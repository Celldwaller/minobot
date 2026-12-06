package fr.minobot.ui.components.tables;

import fr.minobot.ui.utils.Scale;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import javax.swing.DefaultListCellRenderer;
import javax.swing.DefaultListModel;
import javax.swing.JList;
import java.awt.event.InputEvent;
import java.awt.event.MouseEvent;
import java.util.ArrayList;
import java.util.EventListener;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The table tells its caller which row the pointer is over — and only when that changes — without the
 * hover getting in the way of a click or a drag. The list is never shown: the mouse events are handed to
 * it directly, as the window it would live in would hand them.
 *
 * <p>Only the table's own mouse handling is left on the list. The look-and-feel's selection handler asks
 * the toolkit for the menu shortcut key on every press, which a headless toolkit refuses — and selection
 * is not what is tested here.
 */
class SmartTableTest {

    /** At scale 1, so a row is exactly this many pixels and the points below are easy to read. */
    private static final int ROW = 20;

    private static final int WIDTH = 200;

    /** Three rows, and room below the last one: the empty space a short list leaves at its foot. */
    private static final int HEIGHT = 5 * ROW;

    private final DefaultListModel<String> model = new DefaultListModel<>();
    private final List<Integer> hovers = new ArrayList<>();
    private final List<List<String>> reorders = new ArrayList<>();
    private final List<Integer> clicks = new ArrayList<>();

    private SmartTable<String> table;
    private JList<?> list;

    @BeforeEach
    void build() {
        build(List.of("a", "b", "c"), HEIGHT);
    }

    /** A table of these rows, laid out in a viewport this tall, as the card it sits on would lay it out. */
    private void build(List<String> rows, int height) {
        model.clear();
        rows.forEach(model::addElement);

        table = new SmartTable<>(model, new Scale(1.0), WIDTH, ROW, new DefaultListCellRenderer(),
                reorders::add, (clicked, index, point, count) -> clicks.add(index), hovers::add);
        list = (JList<?>) table.getViewport().getView();
        keepOnlyTheTablesOwnMouseHandling(list);

        table.setSize(WIDTH, height);
        table.doLayout();
        table.getViewport().doLayout();
    }

    private static void keepOnlyTheTablesOwnMouseHandling(JList<?> list) {
        for (final var listener : list.getMouseListeners()) {
            if (!isTheTables(listener)) {
                list.removeMouseListener(listener);
            }
        }
        for (final var listener : list.getMouseMotionListeners()) {
            if (!isTheTables(listener)) {
                list.removeMouseMotionListener(listener);
            }
        }
    }

    private static boolean isTheTables(EventListener listener) {
        return listener.getClass().getNestHost() == SmartTable.class;
    }

    @Test
    @DisplayName("moving onto a row reports it, once, however much the pointer moves inside it")
    void reportsTheRowUnderThePointerOnce() {
        move(row(1));
        move(row(1) + 3);
        move(row(1) - 3);

        assertThat(hovers).containsExactly(1);
    }

    @Test
    @DisplayName("moving to another row reports the new one")
    void followsThePointerFromRowToRow() {
        move(row(1));
        move(row(2));
        move(row(0));

        assertThat(hovers).containsExactly(1, 2, 0);
    }

    @Test
    @DisplayName("leaving the list reports no row")
    void leavingTheListReportsNoRow() {
        move(row(1));
        send(MouseEvent.MOUSE_EXITED, WIDTH + 10, row(1), 0, 0);

        assertThat(hovers).containsExactly(1, -1);
    }

    @Test
    @DisplayName("the empty space below the last row is no row, not the last one")
    void theSpaceBelowTheLastRowIsNoRow() {
        move(row(2));
        move(4 * ROW + ROW / 2);

        assertThat(hovers).containsExactly(2, -1);
    }

    @Test
    @DisplayName("leaving a list the pointer was never over reports nothing")
    void leavingWhileOverNoRowReportsNothing() {
        send(MouseEvent.MOUSE_EXITED, WIDTH + 10, row(1), 0, 0);

        assertThat(hovers).isEmpty();
    }

    @Test
    @DisplayName("a drag that moves a row clears the hover until the release, which reports the row under it")
    void aDragClearsTheHoverUntilTheRelease() {
        move(row(0));
        press(row(0));
        drag(row(1));
        drag(row(2));
        release(row(2));

        assertThat(reorders).as("the drag still reorders").containsExactly(List.of("b", "c", "a"));
        assertThat(clicks).as("a drag is not a click").isEmpty();
        assertThat(hovers).containsExactly(0, -1, 2);
    }

    @Test
    @DisplayName("a drag released outside the rows leaves no row hovered")
    void aDragReleasedOutsideTheRowsLeavesNoRowHovered() {
        move(row(0));
        press(row(0));
        drag(row(1));
        release(4 * ROW + ROW / 2);

        assertThat(reorders).containsExactly(List.of("b", "a", "c"));
        assertThat(hovers).containsExactly(0, -1);
    }

    @Test
    @DisplayName("a pointer that jitters inside the pressed row keeps the hover")
    void jitterInsideThePressedRowKeepsTheHover() {
        move(row(1));
        press(row(1));
        drag(row(1) + 2);
        release(row(1) + 2);

        assertThat(reorders).isEmpty();
        assertThat(hovers).containsExactly(1);
    }

    @Test
    @DisplayName("a press and a release without a drag is still a click on that row")
    void aPlainPressAndReleaseIsStillAClick() {
        move(row(1));
        press(row(1));
        release(row(1));

        assertThat(clicks).containsExactly(1);
        assertThat(reorders).isEmpty();
        assertThat(hovers).containsExactly(1);
    }

    /**
     * A list longer than its viewport: rows scrolled out of sight are under no pointer, and scrolling
     * moves the rows under a pointer that stays still.
     */
    @Nested
    class Scrolled {

        @BeforeEach
        void build() {
            SmartTableTest.this.build(List.of("a", "b", "c", "d", "e", "f"), 3 * ROW);
        }

        @Test
        @DisplayName("a drag released below the viewport hovers no row, not the one scrolled out of sight there")
        void aReleaseBelowTheViewportHoversNoRow() {
            assertThat(list.getVisibleRect().height).as("only three rows are in sight").isEqualTo(3 * ROW);

            move(row(1));
            press(row(1));
            drag(row(2));
            release(row(4));

            assertThat(hovers).containsExactly(1, -1);
        }

        @Test
        @DisplayName("once scrolled, a drag released above the viewport hovers no row")
        void aReleaseAboveTheScrolledViewportHoversNoRow() {
            table.scrollTo(3 * ROW);
            assertThat(list.getVisibleRect().y).as("the list is scrolled by three rows").isEqualTo(3 * ROW);

            move(row(4));
            press(row(4));
            drag(row(3));
            release(row(1));

            assertThat(hovers).containsExactly(4, -1);
        }

        @Test
        @DisplayName("scrolling with the pointer not over the list clears the hover")
        void scrollingWithThePointerElsewhereClearsTheHover() {
            move(row(1));
            table.scrollTo(2 * ROW);

            assertThat(hovers).containsExactly(1, -1);
        }

        @Test
        @DisplayName("scrolling with no row hovered reports nothing")
        void scrollingWithNoRowHoveredReportsNothing() {
            table.scrollTo(2 * ROW);

            assertThat(hovers).isEmpty();
        }
    }

    /** The vertical middle of a row. */
    private static int row(int index) {
        return index * ROW + ROW / 2;
    }

    private void move(int y) {
        send(MouseEvent.MOUSE_MOVED, WIDTH / 2, y, 0, 0);
    }

    private void press(int y) {
        send(MouseEvent.MOUSE_PRESSED, WIDTH / 2, y, InputEvent.BUTTON1_DOWN_MASK, 1);
    }

    private void drag(int y) {
        send(MouseEvent.MOUSE_DRAGGED, WIDTH / 2, y, InputEvent.BUTTON1_DOWN_MASK, 0);
    }

    private void release(int y) {
        send(MouseEvent.MOUSE_RELEASED, WIDTH / 2, y, 0, 1);
    }

    private void send(int id, int x, int y, int modifiers, int count) {
        final var button = id == MouseEvent.MOUSE_PRESSED || id == MouseEvent.MOUSE_RELEASED
                ? MouseEvent.BUTTON1 : MouseEvent.NOBUTTON;
        list.dispatchEvent(new MouseEvent(list, id, System.currentTimeMillis(), modifiers, x, y, count,
                false, button));
    }
}
