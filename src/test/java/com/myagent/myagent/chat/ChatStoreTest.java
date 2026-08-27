package com.myagent.myagent.chat;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.Statement;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ChatStoreTest {
    @TempDir
    Path tempDir;

    @Test
    void initializesDatabaseFile() {
        Path database = tempDir.resolve("storage").resolve("my-agent.db");
        ChatStore store = new ChatStore(database);

        assertEquals(database, store.databaseFile());
        assertTrue(Files.isRegularFile(database));
    }

    @Test
    void createsAndListsConversationsByRecentActivity() throws InterruptedException {
        ChatStore store = new ChatStore(tempDir.resolve("chat.db"));
        ConversationSummary older = store.createConversation("Older");
        Thread.sleep(2);
        ConversationSummary newer = store.createConversation("Newer");

        List<ConversationSummary> conversations = store.listConversations();

        assertEquals(newer.id(), conversations.getFirst().id());
        assertEquals(older.id(), conversations.get(1).id());
        assertFalse(conversations.getFirst().titleGenerated());
        assertEquals(ChatStore.DEFAULT_WORKSPACE_ID, conversations.getFirst().workspaceId());
        assertEquals(ChatStore.DEFAULT_WORK_DIRECTORY_ID, conversations.getFirst().workDirectoryId());
    }

    @Test
    void savesMessagesAndTouchesConversation() throws InterruptedException {
        ChatStore store = new ChatStore(tempDir.resolve("chat.db"));
        ConversationSummary conversation = store.createConversation("Session");
        Thread.sleep(2);

        store.addMessage(conversation.id(), "user", "hidden model text", "visible text");
        store.addMessage(conversation.id(), "assistant", "answer", "answer");

        List<StoredChatMessage> messages = store.listMessages(conversation.id());
        ConversationSummary updated = store.findConversation(conversation.id()).orElseThrow();

        assertEquals(2, messages.size());
        assertEquals("user", messages.getFirst().role());
        assertEquals("hidden model text", messages.getFirst().modelText());
        assertEquals("visible text", messages.getFirst().visibleText());
        assertTrue(updated.updatedAt().isAfter(conversation.updatedAt()));
    }

    @Test
    void updatesTitleForOneConversation() {
        ChatStore store = new ChatStore(tempDir.resolve("chat.db"));
        ConversationSummary first = store.createConversation("First");
        ConversationSummary second = store.createConversation("Second");

        store.updateConversationTitle(first.id(), " AI title ");

        assertEquals("AI title", store.findConversation(first.id()).orElseThrow().title());
        assertTrue(store.findConversation(first.id()).orElseThrow().titleGenerated());
        assertEquals("Second", store.findConversation(second.id()).orElseThrow().title());
        assertFalse(store.findConversation(second.id()).orElseThrow().titleGenerated());
    }

    @Test
    void migratesLegacyConversationsIntoDefaultWorkspace() throws Exception {
        Path database = tempDir.resolve("legacy.db");
        try (Connection connection = DriverManager.getConnection("jdbc:sqlite:" + database);
             Statement statement = connection.createStatement()) {
            statement.executeUpdate("""
                    create table conversations (
                        id text primary key,
                        title text not null,
                        title_generated integer not null default 0,
                        created_at text not null,
                        updated_at text not null
                    )
                    """);
            statement.executeUpdate("""
                    create table messages (
                        id integer primary key autoincrement,
                        conversation_id text not null,
                        role text not null,
                        model_text text not null,
                        visible_text text not null,
                        created_at text not null
                    )
                    """);
            statement.executeUpdate("""
                    insert into conversations(id, title, title_generated, created_at, updated_at)
                    values ('legacy', 'Legacy Chat', 0, '2026-01-01T00:00:00Z', '2026-01-01T00:00:00Z')
                    """);
        }

        ChatStore store = new ChatStore(database);
        ConversationSummary migrated = store.findConversation("legacy").orElseThrow();

        assertEquals(ChatStore.DEFAULT_WORKSPACE_ID, migrated.workspaceId());
        assertEquals(ChatStore.DEFAULT_WORK_DIRECTORY_ID, migrated.workDirectoryId());
        assertEquals("Legacy Chat", store.listConversations(ChatStore.DEFAULT_WORK_DIRECTORY_ID).getFirst().title());
    }

    @Test
    void managesWorkDirectoriesByWorkspace() {
        ChatStore store = new ChatStore(tempDir.resolve("chat.db"));
        WorkspaceSummary workspace = store.createWorkspace("Client");
        WorkDirectorySummary first = store.addWorkDirectory(workspace.id(), tempDir.resolve("repo"), "Repo");
        WorkDirectorySummary duplicate = store.addWorkDirectory(workspace.id(), tempDir.resolve(".").resolve("repo"), "Repo Again");

        assertEquals(first.id(), duplicate.id());
        assertEquals("Repo Again", duplicate.name());
        assertEquals(2, store.listWorkDirectories(workspace.id()).size());
    }

    @Test
    void updatesWorkspaceName() {
        ChatStore store = new ChatStore(tempDir.resolve("chat.db"));
        WorkspaceSummary workspace = store.createWorkspace("Client");

        store.updateWorkspaceName(workspace.id(), " Renamed Client ");

        assertEquals("Renamed Client", store.findWorkspace(workspace.id()).orElseThrow().name());
    }

    @Test
    void pinsDirectoriesBeforeRecentActivity() throws InterruptedException {
        ChatStore store = new ChatStore(tempDir.resolve("chat.db"));
        WorkspaceSummary workspace = store.createWorkspace("Client");
        WorkDirectorySummary pinned = store.addWorkDirectory(workspace.id(), tempDir.resolve("pinned"), "Pinned");
        Thread.sleep(2);
        WorkDirectorySummary recent = store.addWorkDirectory(workspace.id(), tempDir.resolve("recent"), "Recent");

        store.updateWorkDirectoryPinned(pinned.id(), true);

        List<WorkDirectorySummary> directories = store.listWorkDirectories(workspace.id());
        assertEquals(pinned.id(), directories.getFirst().id());
        assertTrue(directories.getFirst().pinned());
        assertTrue(directories.stream().anyMatch(directory -> directory.id().equals(recent.id())));
    }

    @Test
    void archivesDirectoryAndHidesItsConversations() {
        ChatStore store = new ChatStore(tempDir.resolve("chat.db"));
        WorkspaceSummary workspace = store.createWorkspace("Client");
        WorkDirectorySummary directory = store.addWorkDirectory(workspace.id(), tempDir.resolve("repo"), "Repo");
        ConversationSummary conversation = store.createConversation("Session", workspace.id(), directory.id());

        store.archiveWorkDirectory(directory.id());

        assertTrue(store.listWorkDirectories(workspace.id()).stream()
                .noneMatch(candidate -> candidate.id().equals(directory.id())));
        assertTrue(store.listConversations(directory.id()).isEmpty());
        assertTrue(store.findConversation(conversation.id()).orElseThrow().archivedAt() != null);
    }

    @Test
    void archivesVirtualDirectoryAndHidesItsConversations() {
        ChatStore store = new ChatStore(tempDir.resolve("chat.db"));
        WorkspaceSummary workspace = store.createWorkspace("Client");
        WorkDirectorySummary virtualDirectory = store.defaultWorkDirectory(workspace.id());
        ConversationSummary conversation = store.createConversation("Session", workspace.id(), virtualDirectory.id());

        store.archiveWorkDirectory(virtualDirectory.id());

        assertTrue(store.listWorkDirectories(workspace.id()).stream()
                .noneMatch(candidate -> candidate.id().equals(virtualDirectory.id())));
        assertTrue(store.listConversations(virtualDirectory.id()).isEmpty());
        assertTrue(store.findConversation(conversation.id()).orElseThrow().archivedAt() != null);
    }

    @Test
    void listsWorkspaceConversationsByRecentActivity() throws InterruptedException {
        ChatStore store = new ChatStore(tempDir.resolve("chat.db"));
        WorkspaceSummary workspace = store.createWorkspace("Client");
        WorkDirectorySummary firstDirectory = store.addWorkDirectory(workspace.id(), tempDir.resolve("repo-a"), "Repo A");
        WorkDirectorySummary secondDirectory = store.addWorkDirectory(workspace.id(), tempDir.resolve("repo-b"), "Repo B");
        ConversationSummary older = store.createConversation("Older", workspace.id(), firstDirectory.id());
        Thread.sleep(2);
        ConversationSummary newer = store.createConversation("Newer", workspace.id(), secondDirectory.id());

        List<ConversationSummary> conversations = store.listConversationsByWorkspace(workspace.id());

        assertEquals(newer.id(), conversations.getFirst().id());
        assertEquals(older.id(), conversations.get(1).id());
    }

    @Test
    void archivesConversationAndHidesItFromWorkspaceList() {
        ChatStore store = new ChatStore(tempDir.resolve("chat.db"));
        WorkspaceSummary workspace = store.createWorkspace("Client");
        WorkDirectorySummary directory = store.addWorkDirectory(workspace.id(), tempDir.resolve("repo"), "Repo");
        ConversationSummary conversation = store.createConversation("Session", workspace.id(), directory.id());

        store.archiveConversation(conversation.id());

        assertTrue(store.listConversationsByWorkspace(workspace.id()).isEmpty());
        assertTrue(store.findConversation(conversation.id()).orElseThrow().archivedAt() != null);
    }

    @Test
    void listsOnlyTopLevelChatsInRecentAndOrdersPinnedChatsFirst() {
        ChatStore store = new ChatStore(tempDir.resolve("chat.db"));
        ConversationSummary ordinary = store.createConversation("Ordinary");
        WorkspaceSummary workspace = store.createWorkspace("Client");
        WorkDirectorySummary project = store.addWorkDirectory(workspace.id(), tempDir.resolve("repo"), "Repo");
        ConversationSummary projectChat = store.createConversation("Project", workspace.id(), project.id());
        ConversationSummary pinned = store.createConversation("Pinned");

        store.updateConversationPinned(pinned.id(), true);

        List<ConversationSummary> recent = store.listRecentConversations();
        assertEquals(List.of(pinned.id(), ordinary.id()), recent.stream().map(ConversationSummary::id).toList());
        assertTrue(recent.getFirst().pinned());
        assertTrue(recent.stream().noneMatch(chat -> chat.id().equals(projectChat.id())));
    }

    @Test
    void permanentlyDeletesOnlyConfirmedRecentConversations() {
        ChatStore store = new ChatStore(tempDir.resolve("chat.db"));
        ConversationSummary recent = store.createConversation("Recent");
        store.addMessage(recent.id(), "user", "hello", "hello");
        WorkspaceSummary workspace = store.createWorkspace("Client");
        WorkDirectorySummary project = store.addWorkDirectory(workspace.id(), tempDir.resolve("repo"), "Repo");
        ConversationSummary projectConversation = store.createConversation("Project", workspace.id(), project.id());

        assertEquals(1, store.deleteRecentConversations(List.of(recent.id(), projectConversation.id())));
        assertTrue(store.findConversation(recent.id()).isEmpty());
        assertTrue(store.listMessages(recent.id()).isEmpty());
        assertTrue(store.findConversation(projectConversation.id()).isPresent());
    }

    @Test
    void archivesWorkspaceAndHidesItsChildren() {
        ChatStore store = new ChatStore(tempDir.resolve("chat.db"));
        WorkspaceSummary workspace = store.createWorkspace("Client");
        WorkDirectorySummary directory = store.addWorkDirectory(workspace.id(), tempDir.resolve("repo"), "Repo");
        ConversationSummary conversation = store.createConversation("Session", workspace.id(), directory.id());

        store.archiveWorkspace(workspace.id());

        assertTrue(store.findWorkspace(workspace.id()).isEmpty());
        assertTrue(store.listWorkspaces().stream().noneMatch(candidate -> candidate.id().equals(workspace.id())));
        assertTrue(store.listWorkDirectories(workspace.id()).isEmpty());
        assertTrue(store.listConversationsByWorkspace(workspace.id()).isEmpty());
        assertTrue(store.findConversation(conversation.id()).orElseThrow().archivedAt() != null);
    }
}
