package fr.minobot.core.vision;

import fr.minobot.win32.Capture;
import fr.minobot.win32.Frame;
import fr.minobot.win32.Rect;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * A frame that says which regions were read off it — each of which, off the compositor's frame, is a
 * copy off the GPU — and that can refuse them all, as a frame whose window moved on does.
 */
final class RecordingFrame implements Frame {

    private final Capture shown;
    private final boolean readable;
    final List<Rect> regions = new ArrayList<>();
    /**
     * The regions handed out, in order — for a test to write over once read: what a reader keeps must own
     * its pixels, for a view into a region would keep the whole capture it was cut from alive.
     */
    final List<Capture> handedOut = new ArrayList<>();

    private RecordingFrame(Capture shown, boolean readable) {
        this.shown = shown;
        this.readable = readable;
    }

    static RecordingFrame of(Capture shown) {
        return new RecordingFrame(shown, true);
    }

    static RecordingFrame unreadable(Capture shown) {
        return new RecordingFrame(shown, false);
    }

    @Override
    public int width() {
        return shown.width();
    }

    @Override
    public int height() {
        return shown.height();
    }

    @Override
    public Optional<Capture> region(int left, int top, int right, int bottom) {
        regions.add(new Rect(left, top, right, bottom));
        final var region = readable ? shown.region(left, top, right, bottom) : Optional.<Capture>empty();
        region.ifPresent(handedOut::add);
        return region;
    }
}
