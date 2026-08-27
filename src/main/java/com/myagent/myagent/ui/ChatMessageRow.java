package com.myagent.myagent.ui;

import javafx.animation.FadeTransition;
import javafx.animation.Interpolator;
import javafx.geometry.Pos;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.util.Duration;

/**
 * 虚拟对话流中的单条消息行，集中管理用户/助手对齐方式和一次性入场过渡。
 */
final class ChatMessageRow extends HBox {
    private static final Duration BUBBLE_FADE_DURATION = Duration.millis(150);

    ChatMessageRow(ChatMessageEntry entry, ChatMessageBubble bubble, boolean first) {
        getStyleClass().addAll("message-row", entry.roleClass());
        setFirst(first);
        setMaxWidth(Double.MAX_VALUE);

        boolean user = "user".equals(entry.roleClass());
        HBox lane = new HBox(bubble);
        lane.getStyleClass().add("message-lane");
        lane.setAlignment(user ? Pos.CENTER_RIGHT : Pos.CENTER_LEFT);
        lane.setMinWidth(0);
        lane.setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(lane, Priority.ALWAYS);

        bubble.setMinWidth(0);
        if (user) {
            HBox.setHgrow(bubble, Priority.NEVER);
            bubble.setMaxWidth(600);
        } else {
            HBox.setHgrow(bubble, Priority.ALWAYS);
            bubble.setMaxWidth(Double.MAX_VALUE);
        }

        getChildren().add(lane);
        if (entry.consumeEntranceFade()) {
            bubble.setOpacity(0.0);
            FadeTransition fade = new FadeTransition(BUBBLE_FADE_DURATION, bubble);
            fade.setFromValue(0.0);
            fade.setToValue(1.0);
            fade.setInterpolator(Interpolator.EASE_BOTH);
            fade.play();
        } else {
            bubble.setOpacity(1.0);
        }
    }

    void setFirst(boolean first) {
        if (first) {
            if (!getStyleClass().contains(StyleClasses.FIRST)) {
                getStyleClass().add(StyleClasses.FIRST);
            }
        } else {
            getStyleClass().remove(StyleClasses.FIRST);
        }
    }
}
