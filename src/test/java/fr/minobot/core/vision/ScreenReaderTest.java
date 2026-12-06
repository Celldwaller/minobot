package fr.minobot.core.vision;

import fr.minobot.core.Requests;
import fr.minobot.core.domain.GameWindow;
import fr.minobot.core.domain.Request;
import fr.minobot.win32.FakeTextReader;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static fr.minobot.core.vision.BannerCaptures.blank;
import static fr.minobot.core.vision.BannerCaptures.requestBox;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * The requests reader: what a look at one window costs in copies off the GPU, and what it tells
 * {@link Requests} of that window.
 */
class ScreenReaderTest {

    private static final GameWindow BRAVO = new GameWindow(1L, "Bravo - Dofus Retro v1.48.18");
    private static final GameWindow CHARLIE = new GameWindow(2L, "Charlie - Dofus Retro v1.48.18");

    private final Requests requests = new Requests(Runnable::run, () -> 0L);
    private final List<Request> asked = new ArrayList<>();
    private final ScreenReader reader = ScreenReader.requests(
            new RequestDialog(new FakeTextReader().reading("Alpha t'invite à rejoindre son groupe.\nAcceptes-tu ?")),
            requests);

    ScreenReaderTest() {
        requests.onRequest((_, request) -> asked.add(request));
    }

    @Test
    @DisplayName("a request up is told on, its title row read once in the look")
    void readsARequestUpOnce() {
        final var frame = RecordingFrame.of(requestBox());

        reader.read(BRAVO, frame, 0L);

        assertThat(asked).containsExactly(new Request(Request.Kind.GROUP_INVITE, "Alpha"));
        assertThat(frame.regions).hasSize(2);
    }

    @Test
    @DisplayName("no request up costs one row of the window")
    void readsOneRowWithoutARequest() {
        final var frame = RecordingFrame.of(blank(2560, 1369));

        reader.read(BRAVO, frame, 0L);

        assertThat(asked).isEmpty();
        assertThat(frame.regions).hasSize(1);
    }

    @Test
    @DisplayName("a request seen gone from its window is new when it comes back, within the same-request delay")
    void clearsTheWindowWhoseBoxIsGone() {
        reader.read(BRAVO, requestBox(), 0L);
        reader.read(BRAVO, blank(2560, 1369), 0L);
        reader.read(BRAVO, requestBox(), 0L);

        assertThat(asked).hasSize(2);
    }

    @Test
    @DisplayName("no box on one window does not clear another's request")
    void clearsOnlyTheWindowRead() {
        reader.read(BRAVO, requestBox(), 0L);
        reader.read(CHARLIE, blank(2560, 1369), 0L);
        reader.read(BRAVO, requestBox(), 0L);

        assertThat(asked).hasSize(1);
    }
}
