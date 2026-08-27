package com.myagent.myagent.ui;

import com.myagent.myagent.i18n.I18n;
import com.myagent.myagent.settings.SettingsOption;
import com.myagent.myagent.settings.SettingsQuestion;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;

import java.util.function.Consumer;

public final class SettingsQuestionCard extends VBox {
    private final FlowPane optionPane = new FlowPane();
    private final TextField customInput = new TextField();
    private final Button customSubmit = new Button();

    public SettingsQuestionCard(
            SettingsQuestion question,
            I18n i18n,
            Consumer<SettingsOption> optionHandler,
            Consumer<String> customInputHandler) {
        getStyleClass().add(StyleClasses.SETTINGS_ASSISTANT_CARD);
        setFillWidth(true);

        Label title = new Label(i18n.text("settingsAssistant.questionTitle"));
        title.getStyleClass().add(StyleClasses.SETTINGS_ASSISTANT_TITLE);

        Label prompt = new Label(question.prompt());
        prompt.getStyleClass().add(StyleClasses.SETTINGS_ASSISTANT_PROMPT);
        prompt.setWrapText(true);

        optionPane.getStyleClass().add(StyleClasses.SETTINGS_ASSISTANT_OPTIONS);
        for (SettingsOption option : question.options()) {
            Button button = new Button(option.label());
            button.getStyleClass().add(StyleClasses.TOOLBAR_BUTTON);
            button.setOnAction(event -> {
                disableControls();
                optionHandler.accept(option);
            });
            optionPane.getChildren().add(button);
        }

        getChildren().addAll(title, prompt);
        if (!question.options().isEmpty()) {
            getChildren().add(optionPane);
        }
        if (question.customInputAllowed()) {
            customInput.setPromptText(question.customInputPrompt().isBlank()
                    ? i18n.text("settingsAssistant.customInput")
                    : question.customInputPrompt());
            customSubmit.setText(i18n.text("settingsAssistant.submitCustom"));
            customSubmit.getStyleClass().add(StyleClasses.TOOLBAR_BUTTON);
            customSubmit.setDisable(true);
            customInput.textProperty().addListener((observable, oldValue, newValue) ->
                    customSubmit.setDisable(newValue == null || newValue.trim().isEmpty()));
            customSubmit.setOnAction(event -> submitCustomInput(customInputHandler));
            customInput.setOnAction(event -> {
                if (!customSubmit.isDisabled()) {
                    submitCustomInput(customInputHandler);
                }
            });

            HBox customRow = new HBox(8, customInput, customSubmit);
            customRow.setAlignment(Pos.CENTER_LEFT);
            customRow.getStyleClass().add(StyleClasses.SETTINGS_ASSISTANT_CUSTOM_ROW);
            HBox.setHgrow(customInput, Priority.ALWAYS);
            getChildren().add(customRow);
        }
    }

    private void submitCustomInput(Consumer<String> customInputHandler) {
        String value = customInput.getText() == null ? "" : customInput.getText().trim();
        if (value.isEmpty()) {
            return;
        }
        disableControls();
        customInputHandler.accept(value);
    }

    private void disableControls() {
        customInput.setDisable(true);
        customSubmit.setDisable(true);
        for (javafx.scene.Node node : optionPane.getChildren()) {
            node.setDisable(true);
        }
    }
}
