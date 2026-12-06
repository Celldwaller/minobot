package fr.minobot.ui.overlay.characters;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

/**
 * The crown is an asset, and a panel without it is still a panel: a missing or unreadable
 * {@code crown.png} leaves every row uncrowned, never the row renderer unable to load.
 *
 * <p>The crown is read once, when the class loads, so each case loads {@link CharacterRow} afresh in a
 * class loader of its own that serves the crown it is given — or none.
 */
class CharacterRowCrownTest {

    private static final String ROW = CharacterRow.class.getName();

    @Test
    @DisplayName("with no crown.png at all, the row renderer still loads")
    void loadsWithoutTheCrown() throws IOException {
        try (var loader = new CrownServingLoader(null)) {
            assertThatCode(() -> Class.forName(ROW, true, loader)).doesNotThrowAnyException();
        }
    }

    @Test
    @DisplayName("with a crown.png that is not an image, the row renderer still loads")
    void loadsWithACorruptCrown(@TempDir Path dir) throws IOException {
        final var corrupt = dir.resolve("crown.png");
        Files.writeString(corrupt, "not a png");

        try (var loader = new CrownServingLoader(corrupt.toUri().toURL())) {
            assertThatCode(() -> Class.forName(ROW, true, loader)).doesNotThrowAnyException();
        }
    }

    @Test
    @DisplayName("the shipped crown.png is on the classpath, and the row renderer loads with it")
    void loadsWithTheShippedCrown() throws IOException {
        final var shipped = CharacterRow.class.getResource("/crown.png");
        assertThat(shipped).as("the asset ships with the application").isNotNull();

        try (var loader = new CrownServingLoader(shipped)) {
            assertThatCode(() -> Class.forName(ROW, true, loader)).doesNotThrowAnyException();
        }
    }

    /**
     * Loads Minobot's own classes afresh, child-first, so their static state is built again; everything
     * else comes from the test's loader. {@code crown.png} is whatever it was handed — {@code null} for
     * none.
     */
    private static final class CrownServingLoader extends URLClassLoader {

        private final URL crown;

        CrownServingLoader(URL crown) {
            super(new URL[]{CharacterRow.class.getProtectionDomain().getCodeSource().getLocation()},
                    CharacterRowCrownTest.class.getClassLoader());
            this.crown = crown;
        }

        @Override
        protected Class<?> loadClass(String name, boolean resolve) throws ClassNotFoundException {
            if (!name.startsWith("fr.minobot.")) {
                return super.loadClass(name, resolve);
            }
            synchronized (getClassLoadingLock(name)) {
                var loaded = findLoadedClass(name);
                if (loaded == null) {
                    loaded = findClass(name);
                }
                if (resolve) {
                    resolveClass(loaded);
                }
                return loaded;
            }
        }

        @Override
        public URL getResource(String name) {
            return name.equals("crown.png") ? crown : super.getResource(name);
        }
    }
}
