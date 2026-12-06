package fr.minobot.core.vision;

import fr.minobot.win32.Capture;
import fr.minobot.win32.Rect;
import fr.minobot.win32.TextReader;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;

import static fr.minobot.core.vision.BannerCaptures.BEIGE;
import static fr.minobot.core.vision.BannerCaptures.INK;
import static fr.minobot.core.vision.BannerCaptures.blank;
import static fr.minobot.core.vision.BannerCaptures.paint;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * Paints the chat where the game draws it on a 2560x1369 window — its beige from x 410 to 1160, its last
 * line from y 1270 to 1300 and five above it every 30 — with a block of ink for each line's text, and reads
 * it with an OCR that tells the lines apart by where their ink begins.
 */
class ChatLogTest {

    /** The OCR: a line whose ink begins {@code 10 * n} pixels in reads {@code "line n"}. */
    private final List<Capture> read = new ArrayList<>();
    private final TextReader reader = image -> {
        read.add(image);
        return ocr(image);
    };

    private static Optional<String> ocr(Capture image) {
        for (var x = 0; x < image.width(); x++) {
            if (image.rgb(x, image.height() / 2) == INK) {
                return Optional.of(" line " + (x - 20) / 10 + " ");
            }
        }
        return Optional.of("");
    }

    /** A chat, its lines oldest first: {@code n} is the line's ink offset, a negative one a blank line. */
    private static Capture chat(int... lines) {
        final var capture = blank(2560, 1369);
        paint(capture, 410, 1115, 1160, 1320, BEIGE);
        for (var index = 0; index < lines.length; index++) {
            if (lines[index] >= 0) {
                final var top = 1270 - 30 * (lines.length - 1 - index);
                final var left = 410 + 10 * lines[index];
                paint(capture, left, top + 8, left + 120, top + 22, INK);
            }
        }
        return capture;
    }

    @Test
    @DisplayName("the last six lines come back oldest first, each read on its own")
    void readsTheLastLines() {
        assertThat(new ChatLog(reader).lines(chat(1, 2, 3, 4, 5, 6)))
                .contains(List.of("line 1", "line 2", "line 3", "line 4", "line 5", "line 6"));
        assertThat(read).hasSize(6).allSatisfy(line -> {
            assertThat(line.height()).isEqualTo(30 + 2 * 20);
            assertThat(line.rgb(0, 0)).as("the margin").isEqualTo(BEIGE);
        });
    }

    @Test
    @DisplayName("a blank line is blank, and the OCR is not asked")
    void blankLinesAreNotRead() {
        assertThat(new ChatLog(reader).lines(chat(-1, -1, -1, -1, 2, 3)))
                .contains(List.of("", "", "", "", "line 2", "line 3"));
        assertThat(read).hasSize(2);
    }

    @Test
    @DisplayName("a line already read is not read again, even scrolled up a line")
    void readsEachLineOnce() {
        final var chat = new ChatLog(reader);

        chat.lines(chat(1, 2, 3, 4, 5, 6));
        chat.lines(chat(1, 2, 3, 4, 5, 6));
        assertThat(read).hasSize(6);

        assertThat(chat.lines(chat(2, 3, 4, 5, 6, 7)))
                .contains(List.of("line 2", "line 3", "line 4", "line 5", "line 6", "line 7"));
        assertThat(read).hasSize(7);
    }

    @Test
    @DisplayName("of a frame, the layout's borders are read, then the chat, once")
    void readsOneRegionOffTheFrame() {
        final var frame = RecordingFrame.of(chat(1, 2, 3, 4, 5, 6));

        assertThat(new ChatLog(reader).lines(frame)).isPresent();
        assertThat(frame.regions).hasSize(3).last().satisfies(region -> {
            assertThat(region.left()).isEqualTo(410);
            assertThat(region.right()).isEqualTo(1159);
            assertThat(region.top()).isEqualTo(1120);
            assertThat(region.bottom()).isEqualTo(1306);
        });
    }

    /** Where the classic chat's line {@code index} (oldest first, of six) is cut, right and bottom exclusive. */
    private static Rect classicLine(int index) {
        final var stage = GameStage.of(2560, 1369);
        final var pane = ChatLog.CLASSIC;
        final var fromBottom = pane.lines() - 1 - index;
        return new Rect(stage.x(pane.left()), stage.y(pane.bottom() - (fromBottom + 1) * pane.pitch()),
                stage.x(pane.right()), stage.y(pane.bottom() - fromBottom * pane.pitch()));
    }

    /** How many times the OCR was handed a line that reads {@code "line n"}. */
    private long readsOf(int n) {
        return read.stream().filter(image -> ocr(image).orElseThrow().strip().equals("line " + n)).count();
    }

    @Test
    @DisplayName("a line that differs by one pixel on any of its edges is another line, read again")
    void tellsLinesApartToTheirEdges() {
        final var line = classicLine(5);
        final var edges = new int[][]{
                {line.left(), line.top() + line.height() / 2},
                {line.right() - 1, line.top() + line.height() / 2},
                {line.left() + line.width() / 2, line.top()},
                {line.left() + line.width() / 2, line.bottom() - 1}};
        for (final var edge : edges) {
            read.clear();
            final var chat = new ChatLog(reader);
            final var changed = chat(1, 2, 3, 4, 5, 6);
            paint(changed, edge[0], edge[1], edge[0] + 1, edge[1] + 1, 0x7F3F1F);

            chat.lines(chat(1, 2, 3, 4, 5, 6));
            assertThat(chat.lines(changed)).as("(%d, %d)", edge[0], edge[1])
                    .contains(List.of("line 1", "line 2", "line 3", "line 4", "line 5", "line 6"));
            assertThat(read).as("(%d, %d)", edge[0], edge[1]).hasSize(7);
        }
    }

    @Test
    @DisplayName("a pixel just under the last line, in the box but in no line, reads no line again")
    void endsALineAtItsBottomEdge() {
        final var line = classicLine(5);
        final var chat = new ChatLog(reader);
        final var changed = chat(1, 2, 3, 4, 5, 6);
        final var x = line.left() + line.width() / 3;
        paint(changed, x, line.bottom(), x + 1, line.bottom() + 1, 0x7F3F1F);

        chat.lines(chat(1, 2, 3, 4, 5, 6));
        assertThat(chat.lines(changed))
                .contains(List.of("line 1", "line 2", "line 3", "line 4", "line 5", "line 6"));
        assertThat(read).hasSize(6);
    }

    @Test
    @DisplayName("a line is forgotten once forty others were read after it")
    void forgetsTheLeastRecentlyRead() {
        final var chat = new ChatLog(reader);

        chat.lines(chat(1, 2, 3, 4, 5, 6));
        for (var first = 7; first <= 31; first += 6) {
            chat.lines(chat(first, first + 1, first + 2, first + 3, first + 4, first + 5));
        }
        chat.lines(chat(36, 37, 38, 39, 40, 41));
        assertThat(readsOf(1)).as("read once, before lines 2 to 41").isEqualTo(1);

        chat.lines(chat(1, 37, 38, 39, 40, 41));
        assertThat(readsOf(1)).isEqualTo(2);
    }

    @Test
    @DisplayName("a line is remembered while thirty-nine others were read after it")
    void remembersUpToTheLastRead() {
        final var chat = new ChatLog(reader);

        chat.lines(chat(1, 2, 3, 4, 5, 6));
        for (var first = 7; first <= 31; first += 6) {
            chat.lines(chat(first, first + 1, first + 2, first + 3, first + 4, first + 5));
        }
        chat.lines(chat(35, 36, 37, 38, 39, 40));

        chat.lines(chat(1, 36, 37, 38, 39, 40));
        assertThat(readsOf(1)).isEqualTo(1);
    }

    @Test
    @DisplayName("a line seen again is remembered anew, however many others were read since it was first")
    void remembersALineSeenAgain() {
        final var chat = new ChatLog(reader);

        chat.lines(chat(1, 2, 3, 4, 5, 6));
        for (var first = 7; first <= 31; first += 6) {
            chat.lines(chat(first, first + 1, first + 2, first + 3, first + 4, first + 5));
        }
        chat.lines(chat(1, 37, 38, 39, 40, 41));
        chat.lines(chat(42, 43, 44, 45, 46, 47));
        chat.lines(chat(1, 42, 43, 44, 45, 46));

        assertThat(readsOf(1)).isEqualTo(1);
        chat.lines(chat(2, 42, 43, 44, 45, 46));
        assertThat(readsOf(2)).as("not seen again, forgotten").isEqualTo(2);
    }

    @Test
    @DisplayName("a line remembered keeps its own pixels: the frame's may be written over once read")
    void keepsItsOwnPixels() {
        final var chat = new ChatLog(reader);
        final var frame = RecordingFrame.of(chat(1, 2, 3, 4, 5, 6));
        chat.lines(frame);
        frame.handedOut.forEach(region -> Arrays.fill(region.pixels(), 0));

        assertThat(chat.lines(chat(1, 2, 3, 4, 5, 6)))
                .contains(List.of("line 1", "line 2", "line 3", "line 4", "line 5", "line 6"));
        assertThat(read).hasSize(6);
    }

    @Test
    @DisplayName("no chat, no OCR")
    void readsNothingWithoutAChat() {
        assertThat(new ChatLog(reader).lines(blank(2560, 1369))).isEmpty();
        assertThat(read).isEmpty();
    }

    @Test
    @DisplayName("a line the OCR fails on fails the whole read: a hole would make a line look new")
    void aFailedLineFailsTheRead() {
        final TextReader failing = _ -> Optional.empty();

        assertThat(new ChatLog(failing).lines(chat(1, 2, 3, 4, 5, 6))).isEmpty();
    }

    /**
     * A 16:9 window: the column's border, and its chat's upper pane — from x 0 to 347 — its last line from
     * y 517 to 536 and nine above it every 19; a negative offset is a blank line.
     */
    private static Capture wideChat(int... lines) {
        return wideChatOn(BEIGE, lines);
    }

    private static Capture wideChatOn(int background, int... lines) {
        return wideChat(HudTest.wide(), 0, background, lines);
    }

    /** The column right of the stage: its pane from x 2199 to 2546. */
    private static Capture wideChatRight(int... lines) {
        return wideChat(HudTest.wideChatRight(), 2199, BEIGE, lines);
    }

    private static Capture wideChat(Capture capture, int x, int background, int... lines) {
        paint(capture, x, 300, x + 348, 545, background);
        for (var index = 0; index < lines.length; index++) {
            final var top = 517 - 19 * (lines.length - 1 - index);
            if (lines[index] >= 0) {
                final var left = x + 4 + 10 * lines[index];
                paint(capture, left, top + 3, left + 100, top + 15, INK);
            }
        }
        return capture;
    }

    @Test
    @DisplayName("in the 16:9 layout, the last ten lines of the column's upper pane are read")
    void readsTheWideChat() {
        assertThat(new ChatLog(reader).lines(wideChat(1, 2, 3, 4, 5, 6, 7, 8, 9, 10)))
                .contains(List.of("line 1", "line 2", "line 3", "line 4", "line 5",
                        "line 6", "line 7", "line 8", "line 9", "line 10"));
        assertThat(read).allSatisfy(line -> assertThat(line.height()).isEqualTo(19 + 2 * 20));
    }

    @Test
    @DisplayName("the dark chat is read as the light one, its blank lines blank, its margins dark")
    void readsTheDarkChat() {
        final var dark = 0x14120D;

        assertThat(new ChatLog(reader).lines(wideChatOn(dark, -1, -1, -1, -1, -1, -1, -1, -1, 1, 2)))
                .contains(List.of("", "", "", "", "", "", "", "", "line 1", "line 2"));
        assertThat(read).hasSize(2).allSatisfy(line -> assertThat(line.rgb(0, 0)).isEqualTo(dark));
    }

    @Test
    @DisplayName("with the column right of the stage, its chat is read there")
    void readsTheWideChatOnTheRight() {
        assertThat(new ChatLog(reader).lines(wideChatRight(1, 2, 3, 4, 5, 6, 7, 8, 9, 10)))
                .contains(List.of("line 1", "line 2", "line 3", "line 4", "line 5",
                        "line 6", "line 7", "line 8", "line 9", "line 10"));
    }

    @Test
    @DisplayName("in the 16:9 layout, the classic chat's place is not read")
    void ignoresTheClassicPlaceInTheWideLayout() {
        final var capture = chat(1, 2, 3, 4, 5, 6);
        paint(capture, 360, 0, 366, 1369, HudTest.BORDER);

        assertThat(new ChatLog(reader).lines(capture)).isEmpty();
    }
}
