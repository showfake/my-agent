package com.myagent.myagent.ui;

import javafx.animation.Animation;
import javafx.animation.KeyFrame;
import javafx.animation.Timeline;
import javafx.geometry.Pos;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Region;
import javafx.util.Duration;

public final class ChatThinkingIndicator extends HBox {
    private final Region firstDot = dot();
    private final Region secondDot = dot();
    private final Region thirdDot = dot();
    private final Timeline pulse = new Timeline(
            new KeyFrame(Duration.ZERO, event -> setPhase(0)),
            new KeyFrame(Duration.millis(260), event -> setPhase(1)),
            new KeyFrame(Duration.millis(520), event -> setPhase(2)),
            new KeyFrame(Duration.millis(780), event -> setPhase(0)));

    public ChatThinkingIndicator(String text) {
        Label label = new Label(text);
        label.getStyleClass().add(StyleClasses.THINKING_LABEL);

        HBox dots = new HBox(4, firstDot, secondDot, thirdDot);
        dots.setAlignment(Pos.CENTER_LEFT);
        dots.getStyleClass().add(StyleClasses.THINKING_DOTS);

        getChildren().addAll(label, dots);
        getStyleClass().add(StyleClasses.MESSAGE_THINKING);
        setAlignment(Pos.CENTER_LEFT);
        setActive(false);
        pulse.setCycleCount(Animation.INDEFINITE);
    }

    public void setActive(boolean active) {
        setManaged(active);
        setVisible(active);
        if (active) {
            pulse.play();
        } else {
            pulse.stop();
            setPhase(0);
        }
    }

    public void dispose() {
        pulse.stop();
    }

    private void setPhase(int phase) {
        firstDot.setOpacity(phase == 0 ? 1.0 : 0.35);
        secondDot.setOpacity(phase == 1 ? 1.0 : 0.35);
        thirdDot.setOpacity(phase == 2 ? 1.0 : 0.35);
    }

    private static Region dot() {
        Region dot = new Region();
        dot.getStyleClass().add(StyleClasses.THINKING_DOT);
        return dot;
    }
}
