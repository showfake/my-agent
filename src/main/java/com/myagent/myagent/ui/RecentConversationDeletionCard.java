package com.myagent.myagent.ui;

import com.myagent.myagent.chat.ConversationSummary;
import com.myagent.myagent.i18n.I18n;
import com.myagent.myagent.llm.tools.RecentConversationDeletionProposal;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

public final class RecentConversationDeletionCard extends VBox {
    private final Button confirmButton = new Button();
    private final Button cancelButton = new Button();

    public RecentConversationDeletionCard(
            RecentConversationDeletionProposal proposal,
            I18n i18n,
            Runnable confirmHandler,
            Runnable cancelHandler) {
        getStyleClass().add(StyleClasses.SETTINGS_ASSISTANT_CARD);
        setFillWidth(true);
        Label title = new Label(i18n.text("recentDeletion.title"));
        title.getStyleClass().add(StyleClasses.SETTINGS_ASSISTANT_TITLE);
        getChildren().add(title);
        VBox rows = new VBox(7);
        rows.getStyleClass().add(StyleClasses.SETTINGS_ASSISTANT_CHANGES);
        for (ConversationSummary conversation : proposal.conversations()) {
            Label row = new Label(conversation.title());
            row.getStyleClass().add(StyleClasses.SETTINGS_ASSISTANT_CHANGE_VALUES);
            row.setWrapText(true);
            rows.getChildren().add(row);
        }
        getChildren().add(rows);
        confirmButton.setText(i18n.text("recentDeletion.confirm"));
        confirmButton.getStyleClass().add(StyleClasses.PRIMARY_BUTTON);
        confirmButton.setOnAction(event -> { disableActions(); confirmHandler.run(); });
        cancelButton.setText(i18n.text("recentDeletion.cancel"));
        cancelButton.getStyleClass().add(StyleClasses.TOOLBAR_BUTTON);
        cancelButton.setOnAction(event -> { disableActions(); cancelHandler.run(); });
        HBox actions = new HBox(8, spacer(), cancelButton, confirmButton);
        actions.setAlignment(Pos.CENTER_LEFT);
        actions.getStyleClass().add(StyleClasses.SETTINGS_ASSISTANT_ACTIONS);
        getChildren().add(actions);
    }

    private Region spacer() { Region spacer = new Region(); HBox.setHgrow(spacer, Priority.ALWAYS); return spacer; }
    private void disableActions() { confirmButton.setDisable(true); cancelButton.setDisable(true); }
}
