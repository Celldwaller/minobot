package fr.minobot.ui.overlay.characters;

import fr.minobot.ui.utils.Metrics;
import fr.minobot.ui.utils.Scale;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The row's seven columns: the cells drawn, and the cells a click is routed to, are one layout — so a
 * click on the crown can only ever land on the crown.
 */
class RowColumnsTest {

    /** About the natural width of a row inside the team card, at which the panel is laid out. */
    private static final int ROW_WIDTH = TeamCard.WIDTH - 2 * Metrics.PADDING;

    @ParameterizedTest
    @ValueSource(doubles = {1.0, 1.5, 2.0})
    @DisplayName("the seven columns tile the row in order, with no two overlapping")
    void tilesTheRow(double factor) {
        final var scale = new Scale(factor);
        final var total = scale.px(ROW_WIDTH);
        final var columns = new RowColumns(scale, total);

        assertThat(columns.crownWidth).as("the crown has a column of its own").isPositive();
        assertThat(columns.nameWidth).as("the name still has room").isPositive();

        assertThat(columns.gripX + columns.gripWidth).isLessThanOrEqualTo(columns.indexX);
        assertThat(columns.indexX + columns.indexWidth).isLessThanOrEqualTo(columns.iconX);
        assertThat(columns.iconX + columns.iconWidth).isLessThanOrEqualTo(columns.nameX);
        assertThat(columns.nameX + columns.nameWidth).isLessThanOrEqualTo(columns.classX);
        assertThat(columns.classX + columns.classWidth)
                .as("the crown sits after the class")
                .isLessThanOrEqualTo(columns.crownX);
        assertThat(columns.crownX + columns.crownWidth)
                .as("and before the status")
                .isLessThanOrEqualTo(columns.statusX);
        assertThat(columns.statusX + columns.statusWidth).isLessThanOrEqualTo(total);
    }

    @ParameterizedTest
    @ValueSource(doubles = {1.0, 1.5, 2.0})
    @DisplayName("a click lands in the class, the crown or the status — never in two of them")
    void routesEveryClickToOneCellAtMost(double factor) {
        final var scale = new Scale(factor);
        final var total = scale.px(ROW_WIDTH);
        final var columns = new RowColumns(scale, total);

        for (var x = 0; x < total; x++) {
            var cells = 0;
            cells += columns.inClass(x) ? 1 : 0;
            cells += columns.inCrown(x) ? 1 : 0;
            cells += columns.inStatus(x) ? 1 : 0;
            assertThat(cells).as("x = %d", x).isLessThanOrEqualTo(1);
        }
    }

    @ParameterizedTest
    @ValueSource(doubles = {1.0, 1.5, 2.0})
    @DisplayName("the whole crown drawn is the crown clicked, and the class cell stops where it begins")
    void hitTestsTheCrownWhereItIsDrawn(double factor) {
        final var scale = new Scale(factor);
        final var columns = new RowColumns(scale, scale.px(ROW_WIDTH));

        assertThat(columns.inCrown(columns.crownX)).isTrue();
        assertThat(columns.inCrown(columns.crownX + columns.crownWidth - 1)).isTrue();
        assertThat(columns.inCrown(columns.classX)).as("the class cell is not the crown").isFalse();
        assertThat(columns.inCrown(columns.statusX)).as("nor is the status cell").isFalse();

        assertThat(columns.inClass(columns.classX)).isTrue();
        assertThat(columns.inClass(columns.crownX)).as("the class cell ends where the crown begins").isFalse();
        assertThat(columns.inStatus(columns.statusX)).isTrue();
    }
}
