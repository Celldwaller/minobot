package fr.minobot.core.vision;

import fr.minobot.win32.Frame;
import fr.minobot.win32.Point;
import fr.minobot.win32.Rect;

import java.util.Optional;
import java.util.OptionalInt;

/**
 * Where the slots of a character's spell bar are, and whether the bar is on screen to be marked.
 *
 * <p>The slots are numbered once for all: {@value #WEAPON} is the weapon's, left of the main bar; 1 to 7
 * the main bar's top row and 8 to 14 its bottom row, left to right. From 15 come the extra slots, which
 * the {@link Hud} lays out its own way: as a column of eight at the left edge of the game, top to bottom
 * (15 to 22), or in the 16:9 display as a grid of sixteen under the map, row by row (15 to 30) â its first
 * two rows the same eight spells as the column, in the same order, so a layout learned in one holds in the
 * other. The 16:9 display may keep the column, a pixel or two off the classic one. They are where the game draws them, whatever is in them â a player's bar is theirs to fill,
 * not ours to read.
 *
 * <p>The bar is not always there to be marked. Hovering a fighter replaces it with that fighter's sheet,
 * and its <em>Obj.</em> tab with the character's items; it is up when the gaps between its slots show its
 * own background and its <em>Sorts</em> tab is the one lit. Slot edges are anti-aliased differently from
 * one column to the next: only the flat colours between them are checked.
 *
 * <p>Positions are the stage's (see {@link GameStage}), measured on a 2560x1369 window.
 */
public final class SpellBar {

    /** The weapon's slot. */
    public static final int WEAPON = 0;

    /** The first of the extra slots, past the main bar's two rows of seven. */
    private static final int ROW = 7;
    private static final int FIRST_EXTRA = 1 + 2 * ROW;

    /** A slot's side, its frame included. */
    private static final double SIDE = 25.6;

    private static final double WEAPON_LEFT = 486.7;

    /** The main bar: its first slot's left edge, and from one slot to the next across. */
    private static final double MAIN_LEFT = 518.0;
    private static final double MAIN_PITCH_X = 28.02;

    /** The classic top edges, of the weapon and of the main bar, and from one row to the next. */
    private static final Bar CLASSIC = new Bar(485.7, 486.1, 29.24,
            new Extra(3.0, 192.9, 1, 8, 28.02, SIDE));

    /** The 16:9 ones: the same bar a little lower, and the grid of four by four under the map. */
    private static final Bar WIDE = new Bar(486.55, 486.96, 28.84,
            new Extra(246.72, 451.22, 4, 4, 26.128, 24.27));

    /** The 16:9 bar with the column kept. */
    private static final Bar WIDE_COLUMN = new Bar(WIDE.weaponTop(), WIDE.mainTop(), WIDE.mainPitchY(),
            new Extra(2.5, 193.3, 1, 8, 28.02, SIDE));

    /** The bar's background, between its slots â where a fighter's sheet shows its own beige. */
    private static final int BACKGROUND = 0xB8B18F;

    /** The gaps checked: right of the first six slots of the top row, half way down it, in either layout. */
    private static final double GAP_OFFSET = SIDE + 1.2;
    private static final double GAP_ROW = CLASSIC.mainTop() + SIDE / 2;
    private static final int GAPS = 6;

    /** The <em>Sorts</em> tab while it is the one lit, at a point clear of its letters. */
    private static final int TAB_LIT = 0xB4AC8D;
    private static final double TAB_X = 720.3;
    private static final double TAB_Y = 483.3;

    private SpellBar() {
    }

    /** How many slots a layout has: the weapon, two rows of seven, and its extra slots. */
    public static int slots(Hud hud) {
        return FIRST_EXTRA + bar(hud).extra().count();
    }

    /**
     * Whether the frame shows the spell bar, with its spells: no fighter's sheet over it, no items.
     *
     * <p>The tab's pixel, then the one-pixel row through the gaps — not the block between them: each
     * region is a copy off the GPU into memory, and the block is some 140 KB at every look.
     */
    public static boolean isUp(Frame frame) {
        final var stage = GameStage.of(frame);
        final var tabX = stage.x(TAB_X);
        final var tabY = stage.y(TAB_Y);
        return Region.of(frame, tabX, tabY, tabX + 1, tabY + 1)
                .filter(tab -> tab.is(tabX, tabY, TAB_LIT))
                .flatMap(_ -> gapRow(frame, stage))
                .filter(row -> gapsShow(row, stage))
                .isPresent();
    }

    private static Optional<Region> gapRow(Frame frame, GameStage stage) {
        final var y = stage.y(GAP_ROW);
        return Region.of(frame, stage.x(gapX(0)), y, stage.x(gapX(GAPS - 1)) + 1, y + 1);
    }

    private static boolean gapsShow(Region row, GameStage stage) {
        final var y = stage.y(GAP_ROW);
        for (var gap = 0; gap < GAPS; gap++) {
            if (!row.is(stage.x(gapX(gap)), y, BACKGROUND)) {
                return false;
            }
        }
        return true;
    }

    private static double gapX(int gap) {
        return MAIN_LEFT + gap * MAIN_PITCH_X + GAP_OFFSET;
    }

    /**
     * Where a slot is drawn in a window's client area, in client coordinates.
     *
     * @param width  the client area's width
     * @param height the client area's height
     */
    public static Rect slot(Hud hud, int slot, int width, int height) {
        final var stage = GameStage.of(width, height);
        final var box = box(hud, slot);
        return new Rect(stage.x(box[0]), stage.y(box[1]), stage.x(box[0] + box[2]), stage.y(box[1] + box[2]));
    }

    /** The slot under a point of a client area this wide and high, in client coordinates. */
    public static OptionalInt slotAt(Hud hud, Point point, int width, int height) {
        final var stage = GameStage.of(width, height);
        final var x = stage.stageX(point.x());
        final var y = stage.stageY(point.y());
        for (var slot = 0; slot < slots(hud); slot++) {
            final var box = box(hud, slot);
            if (x >= box[0] && x < box[0] + box[2] && y >= box[1] && y < box[1] + box[2]) {
                return OptionalInt.of(slot);
            }
        }
        return OptionalInt.empty();
    }

    /** A slot's left edge, top edge and side, in stage coordinates. */
    private static double[] box(Hud hud, int slot) {
        if (slot < 0 || slot >= slots(hud)) {
            throw new IndexOutOfBoundsException("There is no spell slot " + slot + " in the " + hud + " layout");
        }
        final var bar = bar(hud);
        if (slot == WEAPON) {
            return new double[]{WEAPON_LEFT, bar.weaponTop(), SIDE};
        }
        if (slot < FIRST_EXTRA) {
            return new double[]{MAIN_LEFT + (slot - 1) % ROW * MAIN_PITCH_X,
                    bar.mainTop() + (slot - 1) / ROW * bar.mainPitchY(), SIDE};
        }
        final var extra = bar.extra();
        final var index = slot - FIRST_EXTRA;
        return new double[]{extra.left() + index % extra.columns() * extra.pitch(),
                extra.top() + index / extra.columns() * extra.pitch(), extra.side()};
    }

    private static Bar bar(Hud hud) {
        if (!hud.isWide()) {
            return CLASSIC;
        }
        return hud.grid() ? WIDE : WIDE_COLUMN;
    }

    /** A layout's top edges for the weapon and the main bar, its rows' pitch, and its extra slots. */
    private record Bar(double weaponTop, double mainTop, double mainPitchY, Extra extra) {
    }

    /** The extra slots: the first one's corner, laid out row by row, all at one pitch and of one side. */
    private record Extra(double left, double top, int columns, int rows, double pitch, double side) {

        int count() {
            return columns * rows;
        }
    }
}
