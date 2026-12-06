package fr.minobot.ui.overlay.characters;

import fr.minobot.core.domain.Character;
import fr.minobot.i18n.Words;
import fr.minobot.ui.CharacterEntry;
import fr.minobot.ui.OverlayContent;
import fr.minobot.ui.Theme;
import fr.minobot.ui.overlay.characters.clazz.ClassIcons;
import fr.minobot.ui.utils.Draw;
import fr.minobot.ui.utils.Fonts;
import fr.minobot.ui.utils.Metrics;
import fr.minobot.ui.utils.Scale;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.imageio.ImageIO;
import javax.swing.DefaultListCellRenderer;
import javax.swing.JList;
import java.awt.AlphaComposite;
import java.awt.BasicStroke;
import java.awt.Component;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Image;
import java.awt.RenderingHints;
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;
import java.io.IOException;

/**
 * A character on a tile of their own, so a row can be picked up by eye before it is by hand: the grip it
 * is dragged by, its rank in the cycle, its class icon, its name, the class it is pinned to, whether it is
 * the main character, and whether its window is open right now. The crown offered to a character who is
 * not the main shows only on the row under the pointer.
 *
 * <p><strong>A character on screen wears the ember down its left edge; one who is not, does not.</strong>
 * That stripe is the row's whole state, said before anything is read — the fill, the name, the icon and
 * the index all step back a shade with it, so eight rows sort themselves into "playing" and "not" at a
 * glance and the green dot only confirms it.
 *
 * <p>The row is divided into seven columns by {@link RowColumns}, the one layout {@link CharacterList} also
 * reads so its click routing lands on the very cells drawn here. This class draws a cell per column; how
 * wide each column is lives in {@code RowColumns}, so the two never disagree on where a cell begins.
 */
public final class CharacterRow extends DefaultListCellRenderer {

    /** The ember down the left edge of a character who is on screen. */
    private static final int STRIPE = 3;

    /** The status dot at the tail of a connected row. */
    private static final int DOT = 6;

    /** The forget cross at the tail of a disconnected one. */
    private static final int FORGET_SIZE = 12;

    private static final Logger log = LoggerFactory.getLogger(CharacterRow.class);

    /** The crown's side, at scale 1: the height of the name's text, a little more. */
    private static final int CROWN = 14;

    /**
     * The shipped file is 512 pixels wide, and a bilinear draw straight from there down to fourteen skips
     * most of it and comes out ragged; it is smoothed down once, to about twice the largest size drawn
     * (scale 2.0), and drawn bilinearly from here.
     */
    private static final int CROWN_SOURCE = 64;

    /** How much of the crown a connected character who is not the main shows while the pointer is on their row. */
    private static final float GHOST_CROWN = 0.2f;

    /** The crown, or {@code null} when there is no {@code crown.png}: no row then wears one. */
    private static final BufferedImage CROWN_IMAGE = loadCrown();

    /** The vertical breathing room between one row's tile and the next. */
    private static final int INSET = 2;

    /** How much of a disconnected character's portrait is left — enough to recognise, not to read first. */
    private static final float DIMMED = 0.45f;

    /** Captured at build, and never changing under a row already on screen — the surface rebuilds instead. */
    private final Scale scale;
    private final Words words;
    private final ClassIcons classIcons;

    /** Never {@code getBackground()}: with none of its own, a component answers with its parent's. */
    private boolean highlighted;

    /** The row's character, to draw their name, their rank, their class and their sex from. */
    private Character character = new Character("");

    /** The row's rank in the cycle, drawn as {@code 01} — a mirror of the order, rebuilt at each row. */
    private String index = "";

    /** Whether their game window is open: the stripe, the shade of everything, and the dot all read it. */
    private boolean connected = true;

    /** How much of the crown this stamp draws, worked out from the row's entry and the pointer at each row. */
    private float crown;

    /** The row under the pointer, {@code -1} for none; the stamp is shared by every row, so an index is kept. */
    private int hoveredIndex = -1;

    public CharacterRow(Scale scale, Words words, ClassIcons classIcons) {
        this.scale = scale;
        this.words = words;
        this.classIcons = classIcons;
    }

    /** How much of the crown the row last stamped draws — for the tests, which cannot see the paint. */
    float crown() {
        return crown;
    }

    /** Told by the table which row the pointer is on; the table repaints the rows involved. */
    void hover(int index) {
        hoveredIndex = index;
    }

    @Override
    public Component getListCellRendererComponent(JList<?> list, Object value, int position,
                                                  boolean selected, boolean focused) {
        super.getListCellRendererComponent(list, value, position, selected, focused);

        final var entry = (CharacterEntry) value;
        character = entry.character();
        connected = entry.connected();
        crown = crownOpacity(entry, position == hoveredIndex);
        // The number is the row's rank read off the panel — 01 at the top — and no more: it is a
        // mirror of the order, not a name, so a drag that reorders the list renumbers it for free. Two
        // digits so eight rows make one column rather than a ragged edge.
        index = String.format("%02d", position + 1);
        // Every cell is drawn by hand below, so the label paints no text of its own; only the selection
        // state it carries is kept.
        setText("");

        highlighted = selected;
        setOpaque(false);
        return this;
    }

    @Override
    protected void paintComponent(Graphics graphics) {
        final var canvas = Draw.smooth(graphics);
        final var columns = new RowColumns(scale, getWidth());
        final var inset = scale.px(INSET);
        final var height = getHeight() - 2 * inset;
        final var radius = scale.px(Metrics.RADIUS_TILE);

        canvas.setColor(highlighted ? Theme.HOVER : connected ? Theme.ROW : Theme.ROW_QUIET);
        canvas.fillRoundRect(0, inset, getWidth(), height, radius, radius);
        canvas.setColor(connected ? Theme.EDGE_STRONG : Theme.RULE);
        canvas.drawRoundRect(0, inset, getWidth() - 1, height - 1, radius, radius);

        // The stripe, clipped to the tile's rounded left edge so it does not square the corner off.
        //
        // `clip` and not `setClip`: a row is a rubber stamp, painted with the scroll pane's own clip
        // already in force, and `setClip` would *replace* that one instead of narrowing it. The half-row
        // at the foot of a scrolled list then painted its stripe past the bottom of the viewport, over
        // the hint below the list — the one part of the row that escaped, because it is the only one
        // drawn under a clip of its own.
        final var clip = canvas.getClip();
        canvas.clip(new RoundRectangle2D.Float(0, inset, getWidth(), height, radius, radius));
        canvas.setColor(connected ? Theme.ACCENT : Theme.EDGE);
        canvas.fillRect(0, inset, scale.px(STRIPE), height);
        canvas.setClip(clip);

        Draw.grip(canvas, columns.gripX, inset, columns.gripWidth, height,
                connected ? Theme.GHOST : Theme.EDGE_STRONG);
        paintIndex(canvas, columns);

        // The login placeholder is a window with no character yet: it has no name to give a class to, no
        // status of its own and nothing to forget, so the columns to the right of the index stay empty.
        if (character.name().equals(OverlayContent.LOGGING_IN)) {
            paintName(canvas, columns, words.get("character.logging_in"), columns.iconX,
                    columns.classX - columns.iconX);
            canvas.dispose();
            return;
        }

        paintIcon(canvas, columns);
        paintName(canvas, columns, character.name(), columns.nameX, columns.nameWidth);
        paintClass(canvas, columns);
        paintCrown(canvas, columns);
        paintStatus(canvas, columns);

        canvas.dispose();
    }

    /**
     * The class icon — or, until a class is pinned, the empty frame where one will go.
     *
     * <p>The frame is dashed and holds a {@code +}: the row keeps its shape either way, so a list of
     * eight does not gain a ragged column the day one character is configured and another is not.
     */
    private void paintIcon(Graphics2D canvas, RowColumns columns) {
        final var size = columns.iconWidth;
        final var top = (getHeight() - size) / 2;

        final var clazz = character.clazz();
        if (clazz != null) {
            // A character who is not on screen has their portrait faded with everything else on the row:
            // the icon is the loudest thing on it, and left at full strength it would be the one part of
            // a sleeping row still shouting.
            final var faded = (Graphics2D) canvas.create();
            if (!connected) {
                faded.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, DIMMED));
            }
            classIcons.paint(scale, faded, clazz, character.sexOrDefault(), columns.iconX, top, size);
            faded.dispose();
            return;
        }

        final var dash = scale.px(3);
        final var radius = scale.px(Metrics.RADIUS_CHIP);
        canvas.setColor(Theme.EDGE_STRONG);
        canvas.setStroke(new BasicStroke(Math.max(1, scale.px(1)), BasicStroke.CAP_BUTT,
                BasicStroke.JOIN_MITER, 1f, new float[]{dash, dash}, 0f));
        canvas.drawRoundRect(columns.iconX, top, size - 1, size - 1, radius, radius);

        canvas.setFont(scale.font(Fonts.MEDIUM, Metrics.BODY));
        canvas.setColor(Theme.FAINT);
        final var fm = canvas.getFontMetrics();
        canvas.drawString("+", columns.iconX + (size - fm.stringWidth("+")) / 2,
                baseline(fm.getAscent(), fm.getDescent()));
    }

    /** The rank, monospaced so eight of them line up, in the ember while the character is on screen. */
    private void paintIndex(Graphics2D canvas, RowColumns columns) {
        final var font = scale.font(connected ? Fonts.MONO_BOLD : Fonts.MONO, Metrics.SMALL);
        canvas.setFont(font);
        canvas.setColor(connected ? Theme.ACCENT_HOVER : Theme.GHOST);
        final var fm = canvas.getFontMetrics();
        canvas.drawString(index, columns.indexX, baseline(fm.getAscent(), fm.getDescent()));
    }

    /**
     * The name, elided if too long so it stays inside its cell instead of running into the class beside
     * it. A disconnected character is dimmed — still legible, plainly not playing right now.
     */
    private void paintName(Graphics2D canvas, RowColumns columns, String name, int x, int width) {
        final var font = scale.font(connected ? Fonts.SEMIBOLD : Fonts.MEDIUM, Metrics.BODY);
        canvas.setFont(font);
        canvas.setColor(connected ? Theme.TEXT : Theme.FAINT);
        final var fm = canvas.getFontMetrics();
        canvas.drawString(Draw.elide(fm, name, width), x,
                baseline(fm.getAscent(), fm.getDescent()));
    }

    /**
     * The class in its column: its name once one is pinned, and the ember invitation to pick one until
     * then. The invitation is the only ember on an otherwise finished row, which is what makes an
     * unconfigured character findable in a list of eight.
     */
    private void paintClass(Graphics2D canvas, RowColumns columns) {
        final var clazz = character.clazz();
        final var font = scale.font(clazz == null ? Fonts.SEMIBOLD : Fonts.MEDIUM, Metrics.SMALL);
        canvas.setFont(font);
        canvas.setColor(clazz == null ? Theme.ACCENT_HOVER : connected ? Theme.FAINT : Theme.GHOST);

        final var fm = canvas.getFontMetrics();
        final var text = clazz == null ? words.get("character.no_class") : clazz.label();
        canvas.drawString(Draw.elide(fm, text, columns.classWidth), columns.classX,
                baseline(fm.getAscent(), fm.getDescent()));
    }

    /**
     * The crown: whole on the main character, faint on another connected one only while the pointer is on
     * their row — where a click makes it the main — and absent from a row that is not on screen, which
     * cannot be.
     */
    private void paintCrown(Graphics2D canvas, RowColumns columns) {
        if (CROWN_IMAGE == null || crown == 0f) {
            return;
        }

        final var size = scale.px(CROWN);
        final var painter = (Graphics2D) canvas.create();
        painter.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        if (crown < 1f) {
            painter.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, crown));
        }
        painter.drawImage(CROWN_IMAGE, columns.crownX + (columns.crownWidth - size) / 2,
                (getHeight() - size) / 2, size, size, null);
        painter.dispose();
    }

    /**
     * The tail of the row: a green dot for a character on screen, a forget cross for one who is not.
     *
     * <p>The two never both appear, and that is the point — the cross is offered exactly where it can do
     * no harm. A connected character would come straight back from the list they were dropped from, so
     * there is nothing to forget while the dot is lit.
     */
    private void paintStatus(Graphics2D canvas, RowColumns columns) {
        if (connected) {
            final var size = scale.px(DOT);
            Draw.dot(canvas, columns.statusX + (columns.statusWidth - size) / 2, getHeight(), size,
                    Theme.CONNECTED);
            return;
        }

        final var size = scale.px(FORGET_SIZE);
        Draw.cross(canvas, columns.statusX + (columns.statusWidth - size) / 2,
                (getHeight() - size) / 2, size, Theme.GHOST, Math.max(1, scale.px(2)));
    }

    /**
     * How much of the crown a row shows: all of it on the main, {@link #GHOST_CROWN} of it on a connected
     * character under the pointer, none anywhere else — the login placeholder has no character to crown.
     */
    static float crownOpacity(CharacterEntry entry, boolean hovered) {
        if (entry.character().name().equals(OverlayContent.LOGGING_IN) || !entry.connected()) {
            return 0f;
        }
        return entry.main() ? 1f : hovered ? GHOST_CROWN : 0f;
    }

    /** Read once, off the classpath like the logo; absent or unreadable, no row wears a crown. */
    private static BufferedImage loadCrown() {
        final var resource = CharacterRow.class.getResource("/crown.png");
        if (resource == null) {
            log.debug("No /crown.png on the classpath: no character wears a crown.");
            return null;
        }

        try {
            final var full = ImageIO.read(resource);
            if (full == null) {
                log.warn("Could not decode the crown /crown.png.");
                return null;
            }
            final var small = new BufferedImage(CROWN_SOURCE, CROWN_SOURCE, BufferedImage.TYPE_INT_ARGB);
            final var canvas = small.createGraphics();
            canvas.drawImage(full.getScaledInstance(CROWN_SOURCE, CROWN_SOURCE, Image.SCALE_SMOOTH), 0, 0, null);
            canvas.dispose();
            return small;
        } catch (IOException e) {
            log.warn("Could not read the crown /crown.png: {}", e.getMessage());
            return null;
        }
    }

    /** The baseline that centres a line of text in the row, whatever the typeface's own metrics. */
    private int baseline(int ascent, int descent) {
        return (getHeight() + ascent - descent) / 2;
    }
}
