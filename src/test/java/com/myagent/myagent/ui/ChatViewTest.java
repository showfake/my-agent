package com.myagent.myagent.ui;

import javafx.geometry.BoundingBox;
import javafx.geometry.Bounds;
import org.junit.jupiter.api.Test;

import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ChatViewTest {
    @Test
    void selectionAutoScrollUsesNativeDirectionAtViewportEdges() {
        Bounds viewport = new BoundingBox(0, 100, 400, 500);

        double nearTop = ChatView.selectionAutoScrollDirection(150, viewport);
        double farTop = ChatView.selectionAutoScrollDirection(40, viewport);
        double middle = ChatView.selectionAutoScrollDirection(350, viewport);
        double nearBottom = ChatView.selectionAutoScrollDirection(550, viewport);
        double farBottom = ChatView.selectionAutoScrollDirection(700, viewport);

        assertEquals(-1.0, nearTop);
        assertEquals(-1.0, farTop);
        assertEquals(0.0, middle);
        assertEquals(1.0, nearBottom);
        assertEquals(1.0, farBottom);
    }

    @Test
    void transcriptUsesDedicatedNativeVirtualizationComponent() {
        Class<?>[] fieldTypes = Arrays.stream(ChatView.class.getDeclaredFields())
                .map(field -> field.getType())
                .toArray(Class<?>[]::new);

        assertTrue(Arrays.asList(fieldTypes).contains(ChatTranscriptView.class));
    }

}
