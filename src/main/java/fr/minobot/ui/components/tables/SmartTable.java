package fr.minobot.ui.components.tables;

import fr.minobot.ui.Theme;
import fr.minobot.ui.utils.Fonts;
import fr.minobot.ui.utils.Metrics;
import fr.minobot.ui.utils.Scale;

import javax.swing.DefaultListModel;
import javax.swing.JList;
import javax.swing.JScrollPane;
import javax.swing.ListCellRenderer;
import javax.swing.ListSelectionModel;
import javax.swing.ScrollPaneConstants;
import java.awt.Component;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.HeadlessException;
import java.awt.Point;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.Collections;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.IntConsumer;

/**
 * A scrollable, reorderable list of tiles — the character list's shell, made agnostic of what a row
 * holds. It owns the Swing a flat, dark, drag-to-reorder list needs: the {@link JList}, the
 * {@link SmartTableScrollBar}, and the hand-routed press/drag/release that reorders a row without Swing's
 * focus-hungry drag-and-drop (see {@code ui/CLAUDE.md}).
 *
 * <p>What a row <em>is</em> — how it draws, what a plain click on it means — is the caller's, handed in
 * as a {@link ListCellRenderer} and three callbacks: {@code onReorder} for the settled order,
 * {@code onClick} for a click that was not a drag, and {@code onHover} for the row under the pointer. So
 * nothing here knows a character from a keybind; that knowledge stays one layer up, with the section
 * that built the table.
 *
 * @param <T> the element a row stands for
 */
public final class SmartTable<T> extends JScrollPane {

    /**
     * A plain click — not a drag — landed on a row. The {@link JList} and the row's {@code index} are
     * handed along so the caller can measure the click against the cell it drew.
     *
     * @param clicks how many clicks in a row this one is: {@code 1} for a single, {@code 2} for the
     *               second of a double. The first of a double still arrives as a click of its own, so a
     *               caller acting on both must make the single one harmless to repeat.
     */
    public interface RowClick<T> {
        void onClick(JList<T> list, int index, Point point, int clicks);
    }

    /** The card's content width, so a shrunk list keeps its width while it gives up height. */
    private final int innerWidth;

    /** The row height in pixels, so the orchestrator can floor a shrunk list at one row. */
    private final int rowHeight;

    /**
     * @param innerWidth the card's content width in pixels, kept for {@link #resizeTo}
     * @param rowHeight  the natural row height, scaled here so callers speak only natural sizes
     * @param onHover    told the index of the row under the pointer each time it changes, {@code -1} when
     *                   the pointer is on none — outside the list, in the empty space below the last row,
     *                   or while a row is being dragged. Only the old and the new row are repainted, so
     *                   the caller's renderer need only draw what it is told
     */
    public SmartTable(DefaultListModel<T> model, Scale scale, int innerWidth, int rowHeight,
                      ListCellRenderer<? super T> renderer,
                      Consumer<List<T>> onReorder, RowClick<T> onClick, IntConsumer onHover) {
        this.innerWidth = innerWidth;
        this.rowHeight = scale.px(rowHeight);

        final JList<T> list = new JList<>(model);
        list.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        list.setOpaque(false);
        list.setForeground(Theme.TEXT);
        list.setFont(scale.font(Fonts.MEDIUM, Metrics.BODY));
        list.setFixedCellHeight(this.rowHeight);
        list.setCellRenderer(renderer);
        list.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));

        final var drag = new ReorderByDragging<>(list, model, onReorder, onClick, onHover);
        list.addMouseListener(drag);
        list.addMouseMotionListener(drag);
        getViewport().addChangeListener(event -> drag.refresh());

        setViewportView(list);
        setBorder(null);
        setOpaque(false);
        getViewport().setOpaque(false);
        setAlignmentX(Component.LEFT_ALIGNMENT);
        setHorizontalScrollBarPolicy(ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER);
        getVerticalScrollBar().setUI(new SmartTableScrollBar());
        getVerticalScrollBar().setOpaque(false);
        getVerticalScrollBar().setPreferredSize(new Dimension(scale.px(Metrics.GAP / 2 + 2), 0));
    }

    /** The natural row height, in pixels, so the orchestrator can floor a shrunk list at one row. */
    public int rowHeight() {
        return rowHeight;
    }

    /**
     * How far down the list is scrolled, in pixels.
     *
     * <p>The surfaces this table lives on are <strong>rebuilt, never patched</strong> — every size on them
     * was computed with the scale of the moment — so a new table, and a new scroll bar sitting at zero,
     * is what every redraw produces. Read this before the rebuild and hand it back to {@link #scrollTo}
     * after, or a player who edits a row near the foot of a long list is answered by being thrown back to
     * the top of it.
     */
    public int scrollOffset() {
        return getVerticalScrollBar().getValue();
    }

    /**
     * Puts the list back where it was being read.
     *
     * <p><strong>After the layout, not before:</strong> a scroll bar whose extent is not settled yet
     * clamps every value to zero, and the offset would be silently lost.
     */
    public void scrollTo(int offset) {
        getVerticalScrollBar().setValue(offset);
    }

    /** Sets the list's height as the orchestrator shrinks it to the room the game leaves the cards. */
    public void resizeTo(int height) {
        setPreferredSize(new Dimension(innerWidth, height));
        setMaximumSize(new Dimension(Integer.MAX_VALUE, height));
    }

    /**
     * Reordering by hand, rather than through Swing's drag and drop.
     *
     * <p>Swing's own machinery goes through the platform's drag-and-drop stack, which is a great deal
     * of native ceremony to move a row inside one list — and it is ceremony that expects a window with
     * the focus, which the surface this table lives on deliberately does not have. Press, drag, release
     * is three mouse events and no ceremony at all.
     *
     * <p>A press that never drags is a plain click: it is handed back through {@code onClick} for the
     * caller to make sense of. Selection needs no help here — the {@link JList}'s own listener does it.
     *
     * <p>The pointer's row is tracked here too, since this is the one place that sees every mouse event
     * on the list. A row being dragged is under no hover: it follows the pointer and would never leave it.
     */
    private static final class ReorderByDragging<T> extends MouseAdapter {

        private final JList<T> list;
        private final DefaultListModel<T> model;
        private final Consumer<List<T>> onReorder;
        private final RowClick<T> onClick;
        private final IntConsumer onHover;

        private int from = -1;
        private boolean moved;
        private int hovered = -1;

        private ReorderByDragging(JList<T> list, DefaultListModel<T> model,
                                  Consumer<List<T>> onReorder, RowClick<T> onClick, IntConsumer onHover) {
            this.list = list;
            this.model = model;
            this.onReorder = onReorder;
            this.onClick = onClick;
            this.onHover = onHover;
        }

        @Override
        public void mousePressed(MouseEvent event) {
            from = list.locationToIndex(event.getPoint());
            moved = false;
        }

        @Override
        public void mouseDragged(MouseEvent event) {
            final var to = list.locationToIndex(event.getPoint());
            if (from < 0 || to < 0 || to == from || to >= model.size()) {
                return;
            }

            model.add(to, model.remove(from));
            list.setSelectedIndex(to);
            from = to;
            moved = true;
            hover(-1);
        }

        @Override
        public void mouseMoved(MouseEvent event) {
            hover(rowAt(event.getPoint()));
        }

        @Override
        public void mouseExited(MouseEvent event) {
            hover(-1);
        }

        @Override
        public void mouseReleased(MouseEvent event) {
            final var index = from;
            from = -1;
            if (moved) {
                moved = false;
                onReorder.accept(Collections.list(model.elements()));
            } else {
                onClick.onClick(list, index, event.getPoint(), event.getClickCount());
            }
            hover(rowAt(event.getPoint()));
        }

        /**
         * {@code locationToIndex} clamps to the last row, so the point must also lie inside that row's
         * cell — and inside the viewport, since a release can land outside it over a scrolled-out row.
         */
        private int rowAt(Point point) {
            if (point == null) {
                return -1;
            }
            final var index = list.locationToIndex(point);
            final var cell = index < 0 ? null : list.getCellBounds(index, index);
            return cell != null && cell.contains(point) && list.getVisibleRect().contains(point) ? index : -1;
        }

        /**
         * Scrolling moves the rows under a pointer that does not move, and no mouse event says so, so the
         * hover is read again from where the pointer is — except mid-drag, where the list's own handler
         * scrolls to the dragged row before the drag reaches this class, and would hover that row.
         */
        private void refresh() {
            if (!moved) {
                hover(rowAt(pointer()));
            }
        }

        /** {@code null} when the pointer is off the list — and headless, where there is no pointer to ask. */
        private Point pointer() {
            try {
                return list.getMousePosition();
            } catch (HeadlessException e) {
                return null;
            }
        }

        private void hover(int index) {
            if (index == hovered) {
                return;
            }

            final var previous = hovered;
            hovered = index;
            onHover.accept(index);
            repaintRow(previous);
            repaintRow(index);
        }

        private void repaintRow(int index) {
            final var cell = index < 0 ? null : list.getCellBounds(index, index);
            if (cell != null) {
                list.repaint(cell);
            }
        }
    }
}
