package com.myagent.myagent.ui;

import com.myagent.myagent.chat.ChatStore;
import com.myagent.myagent.chat.ConversationSummary;
import com.myagent.myagent.chat.WorkDirectorySummary;
import com.myagent.myagent.chat.WorkspaceSummary;
import com.myagent.myagent.i18n.AppLanguage;
import com.myagent.myagent.i18n.I18n;
import javafx.animation.PauseTransition;
import javafx.application.Platform;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.Label;
import javafx.scene.control.MenuItem;
import javafx.scene.control.ScrollPane;
import javafx.scene.layout.VBox;
import javafx.util.Duration;
import com.myagent.myagent.ui.icons.Icons;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class WorkspaceTreeViewTest {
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
    void rendersProjectsAndRecentAsSiblingSectionsInOrder() throws InterruptedException {
        runOnFxThread(() -> {
            Instant now = Instant.parse("2026-01-01T00:00:00Z");
            WorkspaceSummary workspace = new WorkspaceSummary("workspace", "Client", now, now);
            WorkDirectorySummary directory = new WorkDirectorySummary(
                    "repo", workspace.id(), "Repo", "/tmp/repo", false, false,
                    null, now, now, 0, now);
            ConversationSummary recentConversation = new ConversationSummary(
                    "recent", ChatStore.DEFAULT_WORKSPACE_ID, ChatStore.DEFAULT_WORK_DIRECTORY_ID,
                    "Recent Chat", false, false, null, now, now);
            WorkspaceTreeView tree = new WorkspaceTreeView(new I18n(AppLanguage.EN_US));
            RecentChatsView recentChats = new RecentChatsView(new I18n(AppLanguage.EN_US));
            tree.setRecentChatsView(recentChats);

            tree.render(
                    List.of(workspace), workspace,
                    Map.of(workspace.id(), List.<ConversationSummary>of()),
                    Map.of(directory.id(), List.<ConversationSummary>of()),
                    Map.of(workspace.id(), List.of(directory)),
                    Set.of(), Map.of(), null, directory.id(), true, true);
            recentChats.render(List.of(recentConversation), null, true);

            ScrollPane scrollPane = (ScrollPane) tree.getChildren().getFirst();
            VBox navigation = (VBox) scrollPane.getContent();
            assertEquals(ScrollPane.ScrollBarPolicy.NEVER, scrollPane.getVbarPolicy());
            assertEquals(ScrollPane.ScrollBarPolicy.NEVER, scrollPane.getHbarPolicy());
            assertTrue(navigation.getChildren().get(0).getStyleClass().contains("workspace-nav-row"));
            assertTrue(navigation.getChildren().get(1).getStyleClass().contains("workspace-directory-list"));
            assertSame(recentChats, navigation.getChildren().get(2));
            assertTrue(hasLabelText(recentChats, "Recent"));
            return null;
        });
    }

    @Test
    void rendersEveryWorkDirectoryAsAProjectRow() throws InterruptedException {
        runOnFxThread(() -> {
            Instant now = Instant.parse("2026-01-01T00:00:00Z");
            WorkspaceSummary workspace = new WorkspaceSummary("workspace", "My Agent", now, now);
            WorkDirectorySummary first = new WorkDirectorySummary(
                    "repo-a",
                    workspace.id(),
                    "Repo A",
                    "/tmp/repo-a",
                    false,
                    false,
                    null,
                    now,
                    now,
                    0,
                    now);
            WorkDirectorySummary second = new WorkDirectorySummary(
                    "repo-b",
                    workspace.id(),
                    "Repo B",
                    "/tmp/repo-b",
                    false,
                    false,
                    null,
                    now,
                    now,
                    0,
                    now);
            WorkspaceTreeView tree = new WorkspaceTreeView(new I18n(AppLanguage.EN_US));

            tree.render(
                    List.of(workspace),
                    workspace,
                    Map.of(workspace.id(), List.<ConversationSummary>of()),
                    Map.of(first.id(), List.<ConversationSummary>of(), second.id(), List.<ConversationSummary>of()),
                    Map.of(workspace.id(), List.of(first, second)),
                    Set.of(first.id(), second.id()),
                    Map.of(),
                    null,
                    first.id(),
                    true,
                    true);

            assertTrue(hasLabelText(tree, "Repo A"));
            assertTrue(hasLabelText(tree, "Repo B"));
            return null;
        });
    }

    @Test
    void hidesVirtualDefaultDirectoryFromProjectRows() throws InterruptedException {
        runOnFxThread(() -> {
            Instant now = Instant.parse("2026-01-01T00:00:00Z");
            WorkspaceSummary workspace = new WorkspaceSummary(ChatStore.DEFAULT_WORKSPACE_ID, "My Agent", now, now);
            WorkDirectorySummary defaultDirectory = new WorkDirectorySummary(
                    ChatStore.DEFAULT_WORK_DIRECTORY_ID,
                    workspace.id(),
                    "My Agent",
                    null,
                    false,
                    true,
                    null,
                    now,
                    now,
                    0,
                    now);
            WorkspaceTreeView tree = new WorkspaceTreeView(new I18n(AppLanguage.EN_US));

            tree.render(
                    List.of(workspace),
                    workspace,
                    Map.of(workspace.id(), List.<ConversationSummary>of()),
                    Map.of(defaultDirectory.id(), List.<ConversationSummary>of()),
                    Map.of(workspace.id(), List.of(defaultDirectory)),
                    Set.of(defaultDirectory.id()),
                    Map.of(),
                    null,
                    defaultDirectory.id(),
                    true,
                    true);

            assertFalse(hasLabelText(tree, "My Agent"));
            assertTrue(hasLabelText(tree, "No work directories"));
            return null;
        });
    }

    @Test
    void rendersUserWorkspaceWhenItOnlyHasAVirtualDirectory() throws InterruptedException {
        runOnFxThread(() -> {
            Instant now = Instant.parse("2026-01-01T00:00:00Z");
            WorkspaceSummary workspace = new WorkspaceSummary("workspace", "Client Work", now, now);
            WorkDirectorySummary virtualDirectory = new WorkDirectorySummary(
                    "virtual-directory",
                    workspace.id(),
                    "My Agent",
                    null,
                    false,
                    true,
                    null,
                    now,
                    now,
                    0,
                    now);
            WorkspaceTreeView tree = new WorkspaceTreeView(new I18n(AppLanguage.EN_US));

            tree.render(
                    List.of(workspace),
                    workspace,
                    Map.of(workspace.id(), List.<ConversationSummary>of()),
                    Map.of(virtualDirectory.id(), List.<ConversationSummary>of()),
                    Map.of(workspace.id(), List.of(virtualDirectory)),
                    Set.of(virtualDirectory.id()),
                    Map.of(),
                    null,
                    virtualDirectory.id(),
                    true,
                    true);

            assertTrue(hasLabelText(tree, "Client Work"));
            assertFalse(hasLabelText(tree, "No work directories"));
            return null;
        });
    }

    @Test
    void virtualWorkspaceRowKeepsDirectoryActionsEnabled() throws InterruptedException {
        runOnFxThread(() -> {
            Instant now = Instant.parse("2026-01-01T00:00:00Z");
            WorkspaceSummary workspace = new WorkspaceSummary("workspace", "Client Work", now, now);
            WorkDirectorySummary virtualDirectory = new WorkDirectorySummary(
                    "virtual-directory",
                    workspace.id(),
                    "My Agent",
                    null,
                    false,
                    true,
                    null,
                    now,
                    now,
                    0,
                    now);
            WorkspaceTreeView tree = new WorkspaceTreeView(new I18n(AppLanguage.EN_US));
            AtomicReference<WorkDirectorySummary> renamedDirectory = new AtomicReference<>();
            tree.setOnRenameDirectory(renamedDirectory::set);

            tree.render(
                    List.of(workspace),
                    workspace,
                    Map.of(workspace.id(), List.<ConversationSummary>of()),
                    Map.of(virtualDirectory.id(), List.<ConversationSummary>of()),
                    Map.of(workspace.id(), List.of(virtualDirectory)),
                    Set.of(virtualDirectory.id()),
                    Map.of(),
                    null,
                    virtualDirectory.id(),
                    true,
                    true);

            Button renameButton = findButtonWithStyleClass(tree, "workspace-quick-button");
            assertFalse(renameButton.isDisabled());
            renameButton.fire();
            assertSame(virtualDirectory, renamedDirectory.get());
            return null;
        });
    }

    @Test
    void virtualWorkspaceContextMenuKeepsDirectoryActionsEnabled() throws InterruptedException {
        runOnFxThread(() -> {
            Instant now = Instant.parse("2026-01-01T00:00:00Z");
            WorkspaceSummary workspace = new WorkspaceSummary("workspace", "Client Work", now, now);
            WorkDirectorySummary virtualDirectory = new WorkDirectorySummary(
                    "virtual-directory",
                    workspace.id(),
                    "My Agent",
                    null,
                    false,
                    true,
                    null,
                    now,
                    now,
                    0,
                    now);
            WorkspaceTreeView tree = new WorkspaceTreeView(new I18n(AppLanguage.EN_US));

            ContextMenu menu = workspaceMenu(tree, workspace, virtualDirectory);

            assertFalse(menuItem(menu, "Pin project").isDisable());
            assertFalse(menuItem(menu, "Rename work directory").isDisable());
            assertFalse(menuItem(menu, "Remove").isDisable());
            return null;
        });
    }

    @Test
    void pinnedVirtualWorkspaceRowsRenderBeforeUnpinnedRows() throws InterruptedException {
        runOnFxThread(() -> {
            Instant now = Instant.parse("2026-01-01T00:00:00Z");
            WorkspaceSummary unpinnedWorkspace = new WorkspaceSummary("workspace-a", "Unpinned", now, now);
            WorkDirectorySummary unpinnedDirectory = new WorkDirectorySummary(
                    "virtual-directory-a",
                    unpinnedWorkspace.id(),
                    "My Agent",
                    null,
                    false,
                    true,
                    null,
                    now,
                    now,
                    0,
                    now);
            WorkspaceSummary pinnedWorkspace = new WorkspaceSummary("workspace-b", "Pinned", now, now);
            WorkDirectorySummary pinnedDirectory = new WorkDirectorySummary(
                    "virtual-directory-b",
                    pinnedWorkspace.id(),
                    "My Agent",
                    null,
                    true,
                    true,
                    null,
                    now,
                    now,
                    0,
                    now);
            WorkspaceTreeView tree = new WorkspaceTreeView(new I18n(AppLanguage.EN_US));

            tree.render(
                    List.of(unpinnedWorkspace, pinnedWorkspace),
                    unpinnedWorkspace,
                    Map.of(unpinnedWorkspace.id(), List.<ConversationSummary>of(), pinnedWorkspace.id(), List.<ConversationSummary>of()),
                    Map.of(unpinnedDirectory.id(), List.<ConversationSummary>of(), pinnedDirectory.id(), List.<ConversationSummary>of()),
                    Map.of(unpinnedWorkspace.id(), List.of(unpinnedDirectory), pinnedWorkspace.id(), List.of(pinnedDirectory)),
                    Set.of(),
                    Map.of(),
                    null,
                    unpinnedDirectory.id(),
                    true,
                    true);

            List<String> labels = labelTexts(tree);
            assertTrue(labels.indexOf("Pinned") < labels.indexOf("Unpinned"));
            return null;
        });
    }

    @Test
    void reusesUnchangedProjectRowWhenExpandingWorkspace() throws InterruptedException {
        runOnFxThread(() -> {
            Instant now = Instant.parse("2026-01-01T00:00:00Z");
            WorkspaceSummary workspace = new WorkspaceSummary("workspace", "My Agent", now, now);
            WorkDirectorySummary directory = new WorkDirectorySummary(
                    "repo-a",
                    workspace.id(),
                    "Repo A",
                    "/tmp/repo-a",
                    false,
                    false,
                    null,
                    now,
                    now,
                    0,
                    now);
            WorkspaceTreeView tree = new WorkspaceTreeView(new I18n(AppLanguage.EN_US));

            tree.render(
                    List.of(workspace),
                    workspace,
                    Map.of(workspace.id(), List.<ConversationSummary>of()),
                    Map.of(directory.id(), List.<ConversationSummary>of()),
                    Map.of(workspace.id(), List.of(directory)),
                    Set.of(),
                    Map.of(),
                    null,
                    directory.id(),
                    true,
                    true);
            Label originalLabel = findLabelText(tree, "Repo A");

            tree.render(
                    List.of(workspace),
                    workspace,
                    Map.of(workspace.id(), List.<ConversationSummary>of()),
                    Map.of(directory.id(), List.<ConversationSummary>of()),
                    Map.of(workspace.id(), List.of(directory)),
                    Set.of(directory.id()),
                    Map.of(),
                    null,
                    directory.id(),
                    true,
                    true);

            assertSame(originalLabel, findLabelText(tree, "Repo A"));
            return null;
        });
    }

    @Test
    void contextMenuCopiesThemeClassFromOwnerSceneRoot() throws InterruptedException {
        runOnFxThread(() -> {
            VBox root = new VBox();
            root.getStyleClass().add("theme-dark");
            Button owner = new Button();
            root.getChildren().add(owner);
            new Scene(root);

            ContextMenu menu = new ContextMenu();
            WorkspaceTreeView.syncPopupTheme(menu, owner);

            assertTrue(menu.getStyleClass().contains("theme-dark"));
            assertFalse(menu.getStyleClass().contains("theme-light"));
            return null;
        });
    }

    @Test
    void contextMenuRefreshesThemeClassWhenOwnerSceneRootChanges() throws InterruptedException {
        runOnFxThread(() -> {
            VBox root = new VBox();
            root.getStyleClass().add("theme-dark");
            Button owner = new Button();
            root.getChildren().add(owner);
            new Scene(root);

            ContextMenu menu = new ContextMenu();
            WorkspaceTreeView.syncPopupTheme(menu, owner);
            root.getStyleClass().setAll("theme-light");
            WorkspaceTreeView.syncPopupTheme(menu, owner);

            assertTrue(menu.getStyleClass().contains("theme-light"));
            assertFalse(menu.getStyleClass().contains("theme-dark"));
            return null;
        });
    }

    private static <T> T runOnFxThread(FxSupplier<T> action) throws InterruptedException {
        CountDownLatch latch = new CountDownLatch(1);
        AtomicReference<T> value = new AtomicReference<>();
        AtomicReference<Throwable> error = new AtomicReference<>();
        Platform.runLater(() -> {
            try {
                value.set(action.get());
            } catch (Throwable throwable) {
                error.set(throwable);
            } finally {
                latch.countDown();
            }
        });
        assertTrue(latch.await(5, TimeUnit.SECONDS));
        if (error.get() != null) {
            if (error.get() instanceof RuntimeException runtimeException) {
                throw runtimeException;
            }
            if (error.get() instanceof Error assertionError) {
                throw assertionError;
            }
            throw new RuntimeException(error.get());
        }
        return value.get();
    }

    private static void waitForFx(Duration duration) throws InterruptedException {
        CountDownLatch latch = new CountDownLatch(1);
        Platform.runLater(() -> {
            PauseTransition pause = new PauseTransition(duration);
            pause.setOnFinished(event -> latch.countDown());
            pause.play();
        });
        assertTrue(latch.await(5, TimeUnit.SECONDS));
    }

    private static boolean hasLabelText(Node node, String text) {
        return findLabelText(node, text) != null;
    }

    private static Label findLabelText(Node node, String text) {
        if (node instanceof Label label && text.equals(label.getText())) {
            return label;
        }
        if (node instanceof ScrollPane scrollPane && scrollPane.getContent() != null) {
            return findLabelText(scrollPane.getContent(), text);
        }
        if (node instanceof javafx.scene.Parent parent) {
            for (Node child : parent.getChildrenUnmodifiable()) {
                Label match = findLabelText(child, text);
                if (match != null) {
                    return match;
                }
            }
        }
        return null;
    }

    private static List<String> labelTexts(Node node) {
        List<String> texts = new java.util.ArrayList<>();
        collectLabelTexts(node, texts);
        return texts;
    }

    private static void collectLabelTexts(Node node, List<String> texts) {
        if (node instanceof Label label) {
            texts.add(label.getText());
        }
        if (node instanceof ScrollPane scrollPane && scrollPane.getContent() != null) {
            collectLabelTexts(scrollPane.getContent(), texts);
        }
        if (node instanceof javafx.scene.Parent parent) {
            for (Node child : parent.getChildrenUnmodifiable()) {
                collectLabelTexts(child, texts);
            }
        }
    }

    private static Button findButtonWithStyleClass(Node node, String styleClass) {
        if (node instanceof Button button && button.getStyleClass().contains(styleClass)) {
            return button;
        }
        if (node instanceof ScrollPane scrollPane && scrollPane.getContent() != null) {
            return findButtonWithStyleClass(scrollPane.getContent(), styleClass);
        }
        if (node instanceof javafx.scene.Parent parent) {
            for (Node child : parent.getChildrenUnmodifiable()) {
                Button match = findButtonWithStyleClass(child, styleClass);
                if (match != null) {
                    return match;
                }
            }
        }
        return null;
    }

    private static ContextMenu workspaceMenu(
            WorkspaceTreeView tree,
            WorkspaceSummary workspace,
            WorkDirectorySummary directory) {
        try {
            java.lang.reflect.Method method = WorkspaceTreeView.class.getDeclaredMethod(
                    "workspaceMenu",
                    WorkspaceSummary.class,
                    WorkDirectorySummary.class);
            method.setAccessible(true);
            return (ContextMenu) method.invoke(tree, workspace, directory);
        } catch (ReflectiveOperationException exception) {
            throw new IllegalStateException("Unable to create workspace menu", exception);
        }
    }

    private static MenuItem menuItem(ContextMenu menu, String text) {
        for (MenuItem item : menu.getItems()) {
            if (text.equals(item.getText())) {
                return item;
            }
        }
        throw new AssertionError("Menu item not found: " + text);
    }

    @FunctionalInterface
    private interface FxSupplier<T> {
        T get();
    }
}
