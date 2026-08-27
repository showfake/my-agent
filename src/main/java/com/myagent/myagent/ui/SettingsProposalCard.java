package com.myagent.myagent.ui;

import com.myagent.myagent.i18n.I18n;
import com.myagent.myagent.settings.SettingChange;
import com.myagent.myagent.settings.SettingsChangeProposal;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

import java.util.function.Function;

public final class SettingsProposalCard extends VBox {
    private final Button applyButton = new Button();
    private final Button cancelButton = new Button();

    public SettingsProposalCard(
            SettingsChangeProposal proposal,
            I18n i18n,
            Function<String, String> settingLabelResolver,
            Runnable applyHandler,
            Runnable cancelHandler) {
        getStyleClass().add(StyleClasses.SETTINGS_ASSISTANT_CARD);
        setFillWidth(true);

        Label title = new Label(i18n.text("settingsAssistant.proposalTitle"));
        title.getStyleClass().add(StyleClasses.SETTINGS_ASSISTANT_TITLE);
        getChildren().add(title);

        VBox changesBox = new VBox(7);
        changesBox.getStyleClass().add(StyleClasses.SETTINGS_ASSISTANT_CHANGES);
        for (SettingChange change : proposal.changes()) {
            changesBox.getChildren().add(changeRow(change, i18n, settingLabelResolver));
        }
        getChildren().add(changesBox);

        applyButton.setText(i18n.text("settingsAssistant.apply"));
        applyButton.getStyleClass().add(StyleClasses.PRIMARY_BUTTON);
        applyButton.setOnAction(event -> {
            disableActions();
            applyHandler.run();
        });

        cancelButton.setText(i18n.text("settingsAssistant.cancel"));
        cancelButton.getStyleClass().add(StyleClasses.TOOLBAR_BUTTON);
        cancelButton.setOnAction(event -> {
            disableActions();
            cancelHandler.run();
        });

        HBox actions = new HBox(8, spacer(), cancelButton, applyButton);
        actions.setAlignment(Pos.CENTER_LEFT);
        actions.getStyleClass().add(StyleClasses.SETTINGS_ASSISTANT_ACTIONS);
        getChildren().add(actions);
    }

    private HBox changeRow(SettingChange change, I18n i18n, Function<String, String> settingLabelResolver) {
        Label setting = new Label(settingLabelResolver.apply(change.settingKey()));
        setting.getStyleClass().add(StyleClasses.SETTINGS_ASSISTANT_SETTING_LABEL);

        Label values = new Label(change.displayCurrentValue()
                + " -> "
                + change.displayProposedValue()
                + (change.requiresRestart() ? "  " + i18n.text("settingsAssistant.requiresRestart") : ""));
        values.getStyleClass().add(StyleClasses.SETTINGS_ASSISTANT_CHANGE_VALUES);
        values.setWrapText(true);

        HBox row = new HBox(10, setting, values);
        row.setAlignment(Pos.CENTER_LEFT);
        HBox.setHgrow(values, Priority.ALWAYS);
        return row;
    }

    private Region spacer() {
        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        return spacer;
    }

    private void disableActions() {
        applyButton.setDisable(true);
        cancelButton.setDisable(true);
    }
}
