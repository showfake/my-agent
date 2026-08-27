package com.myagent.myagent.ui;

import com.myagent.myagent.i18n.AppLanguage;
import com.myagent.myagent.i18n.I18n;
import javafx.application.Platform;
import javafx.scene.layout.BorderPane;
import javafx.stage.Stage;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class WorkspaceTextInputDialogTest {
    @BeforeAll
    static void startJavaFx() throws InterruptedException {
        CountDownLatch latch = new CountDownLatch(1);
        try {
            Platform.startup(latch::countDown);
        } catch (IllegalStateException alreadyStarted) {
            Platform.runLater(latch::countDown);
        }
        assertTrue(latch.await(5, TimeUnit.SECONDS));
    }

    @Test
    void dialogBuildsWithHeaderBarAndForm() throws InterruptedException {
        AtomicReference<Object> rootRef = new AtomicReference<>();
        CountDownLatch latch = new CountDownLatch(1);
        Platform.runLater(() -> {
            WorkspaceTextInputDialog dialog = new WorkspaceTextInputDialog(
                    null,
                    List.of(),
                    "theme-light",
                    "Noto Sans SC",
                    new I18n(AppLanguage.EN_US),
                    "New Workspace",
                    "Name",
                    "demo");
            // 验证内部 stage 根节点使用新的 HeaderBar 布局。
            Stage stage = dialog.stage();
            rootRef.set(stage.getScene().getRoot());
            stage.close();
            latch.countDown();
        });
        assertTrue(latch.await(5, TimeUnit.SECONDS));

        Object root = rootRef.get();
        assertTrue(root instanceof BorderPane);
        BorderPane pane = (BorderPane) root;
        assertTrue(pane.getTop() instanceof DialogHeaderBar);
        assertNotNull(pane.getCenter());
        assertNotNull(pane.getBottom());
    }
}
