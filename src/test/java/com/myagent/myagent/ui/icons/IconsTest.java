package com.myagent.myagent.ui.icons;

import javafx.scene.shape.SVGPath;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class IconsTest {

    @Test
    void multiPathIconUsesOneSvgNodeSoItsGeometryStaysTogether() {
        Icons.AppIcon icon = Icons.icon(Icons.TRASH, 16);

        assertEquals(1, icon.getChildren().size());
        assertSame(icon.path(), icon.getChildren().getFirst());
        assertTrue(((SVGPath) icon.getChildren().getFirst()).getContent().contains("M10 11v6"));
    }

    @Test
    void moreIconKeepsAllThreeDotsInOneCoordinateSystem() {
        Icons.AppIcon icon = Icons.icon(Icons.DOTS_HORIZONTAL, 14);

        assertEquals(1, icon.getChildren().size());
        assertTrue(icon.path().getContent().contains("M5 10.75"));
        assertTrue(icon.path().getContent().contains("M19 10.75"));
    }

    @Test
    void pencilDetailStartsFromAnAbsoluteCoordinate() {
        Icons.AppIcon icon = Icons.icon(Icons.PENCIL, 15);

        // The bundled Lucide outline starts its detail path with an absolute M command.
        assertTrue(icon.path().getContent().contains("M16.5 3.5"));
    }

    @Test
    void composerIconsComeFromBundledVectorResources() {
        assertTrue(Icons.icon(Icons.SEND, 14).path().getContent().contains("M12 19V5"));
        assertTrue(Icons.icon(Icons.STOP, 14).path().getContent().contains("M8 8h8v8H8z"));
    }
}
