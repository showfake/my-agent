package com.myagent.myagent.ui;

import javafx.application.Platform;
import javafx.collections.FXCollections;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SettingsSelectTest {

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
    void itemsAndSelectionWorkThroughComboBoxApi() throws InterruptedException {
        runOnFxThread(() -> {
            SettingsSelect<String> select = new SettingsSelect<>(value -> "L:" + value);
            select.setItems(FXCollections.observableArrayList("zh-CN", "en-US"));

            // 标准 ComboBox 设置 items 不会自动选中，需显式选首项
            select.setValue("zh-CN");
            assertEquals("zh-CN", select.getValue());

            select.setValue("en-US");
            assertEquals("en-US", select.getValue());
            assertTrue(select.getItems().contains("en-US"));
            return null;
        });
    }

    @Test
    void labelProviderDrivesDisplayTextAndRefreshes() throws InterruptedException {
        runOnFxThread(() -> {
            SettingsSelect<String> select = new SettingsSelect<>(value -> "L:" + value);
            select.setItems(FXCollections.observableArrayList("zh-CN", "en-US"));
            select.setValue("zh-CN");

            // 展示文案由 labelProvider 决定
            assertEquals("L:zh-CN", select.displayOf("zh-CN"));

            // 切换 labelProvider 并刷新后，文案随之更新
            select.setLabelProvider(value -> "X:" + value);
            select.refreshDisplay();
            assertEquals("X:zh-CN", select.displayOf("zh-CN"));
            return null;
        });
    }

    private static <T> T runOnFxThread(FxSupplier<T> action) throws InterruptedException {
        CountDownLatch latch = new CountDownLatch(1);
        AtomicReference<T> value = new AtomicReference<>();
        AtomicReference<RuntimeException> error = new AtomicReference<>();
        Platform.runLater(() -> {
            try {
                value.set(action.get());
            } catch (RuntimeException runtimeException) {
                error.set(runtimeException);
            } finally {
                latch.countDown();
            }
        });
        assertTrue(latch.await(5, TimeUnit.SECONDS));
        if (error.get() != null) {
            throw error.get();
        }
        return value.get();
    }

    @FunctionalInterface
    private interface FxSupplier<T> {
        T get();
    }
}
