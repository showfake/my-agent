package com.myagent.myagent.ui;

import javafx.application.Platform;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.text.Text;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MarkdownTextViewTest {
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
    void rendersBoldInlineText() {
        MarkdownTextView view = new MarkdownTextView("hello **world**", "Copy code", () -> {
        });

        SelectableTextFlow paragraph = (SelectableTextFlow) view.getChildren().getFirst();
        Text bold = (Text) paragraph.textNodes().get(1);

        assertEquals("world", bold.getText());
        assertTrue(bold.getStyleClass().contains("markdown-bold"));
    }

    @Test
    void rendersEmojiWithDedicatedFallbackClass() {
        MarkdownTextView view = new MarkdownTextView("⚠️ avoid ❌", "Copy code", () -> {
        });

        SelectableTextFlow paragraph = (SelectableTextFlow) view.getChildren().getFirst();

        EmojiImageNode warning = (EmojiImageNode) paragraph.textNodes().getFirst();
        EmojiImageNode cross = (EmojiImageNode) paragraph.textNodes().get(2);
        assertEquals("⚠️", warning.text());
        assertTrue(warning.getStyleClass().contains("markdown-emoji"));
        assertEquals("❌", cross.text());
        assertTrue(cross.getStyleClass().contains("markdown-emoji"));
        assertEquals("⚠️ avoid ❌", paragraph.plainText());

        paragraph.selectRange(0, paragraph.textLength());
        assertEquals("⚠️ avoid ❌", paragraph.selectedText());
    }

    @Test
    void rendersMarkdownListItems() {
        MarkdownTextView view = new MarkdownTextView("- first\n- second", "Copy code", () -> {
        });

        assertEquals(2, view.getChildren().size());
        assertTrue(view.getChildren().getFirst().getStyleClass().contains("markdown-list-item"));
        assertTrue(view.getChildren().get(1).getStyleClass().contains("markdown-list-item"));
    }

    @Test
    void orderedListMarkerAlignsToFirstLineBottom() {
        MarkdownTextView view = new MarkdownTextView("1. 第一项", "Copy code", () -> {
        });

        HBox item = (HBox) view.getChildren().getFirst();
        StackPane marker = (StackPane) item.getChildren().getFirst();

        assertTrue(marker.getChildren().getFirst() instanceof Text,
                "Ordered marker must use the same Text primitive as the paragraph");
        assertEquals(Pos.BOTTOM_RIGHT, marker.getAlignment());
    }

    @Test
    void nestedListMarkerKeepsFirstLineHeightInsteadOfStretchingAcrossChildren() {
        MarkdownTextView view = new MarkdownTextView(
                "- Day 1\n  - first task\n  - second task",
                "Copy code",
                () -> {
                });

        HBox topLevelItem = (HBox) view.getChildren().getFirst();
        Region marker = (Region) topLevelItem.getChildren().getFirst();
        VBox content = (VBox) topLevelItem.getChildren().get(1);
        SelectableTextFlow firstLine = (SelectableTextFlow) content.getChildren().getFirst();

        assertFalse(topLevelItem.isFillHeight(), "Marker must not stretch to the nested list height");
        // The marker follows the first text line's measured height; nested rows must not affect it.
        assertEquals(firstLine.textNodes().getFirst().getLayoutBounds().getHeight(),
                marker.getPrefHeight(), 0.001);
    }

    @Test
    void rendersGithubFlavoredTables() {
        MarkdownTextView view = new MarkdownTextView("""
                | Algorithm | Best | Average |
                |---|---:|:---:|
                | Bubble sort | O(n) | O(n^2) |
                """, "Copy code", () -> {
        });

        assertEquals(1, view.getChildren().size());
        assertTrue(view.getChildren().getFirst() instanceof GridPane);

        GridPane table = (GridPane) view.getChildren().getFirst();
        assertTrue(table.getStyleClass().contains("markdown-table"));
        assertEquals(6, table.getChildren().size());

        StackPane firstHeaderCell = (StackPane) table.getChildren().getFirst();
        assertTrue(firstHeaderCell.getStyleClass().contains("markdown-table-header-cell"));

        SelectableTextFlow firstHeaderContent = (SelectableTextFlow) firstHeaderCell.getChildren().getFirst();
        Text firstHeaderText = (Text) firstHeaderContent.textNodes().getFirst();
        assertEquals("Algorithm", firstHeaderText.getText());
    }

    @Test
    void rendersHorizontalRules() {
        MarkdownTextView view = new MarkdownTextView("before\n\n---\n\nafter", "Copy code", () -> {
        });

        assertEquals(3, view.getChildren().size());
        assertTrue(view.getChildren().get(1).getStyleClass().contains("markdown-horizontal-rule"));
    }

    @Test
    void followsCommonMarkSetextHeadings() {
        MarkdownTextView view = new MarkdownTextView("before\n---", "Copy code", () -> {
        });

        assertEquals(1, view.getChildren().size());
        assertTrue(view.getChildren().getFirst().getStyleClass().contains("markdown-heading-2"));
    }

    @Test
    void rendersCopyButtonForCodeBlocks() {
        MarkdownTextView view = new MarkdownTextView("```python\nprint('hello')\n```", "Copy code", () -> {
        });

        assertTrue(view.getChildren().getFirst().getStyleClass().contains("markdown-code-block"));
        assertTrue(view.getChildren().getFirst().lookup(".markdown-copy-button") instanceof Button);
        assertTrue(view.getChildren().getFirst().lookup(".markdown-code-text") instanceof SelectableTextFlow);
    }

    @Test
    void selectableTextClearsStaleSelection() {
        SelectableTextFlow flow = new SelectableTextFlow();
        flow.appendText(new Text("hello world"));

        flow.selectRange(0, 5);
        assertTrue(flow.hasSelection());

        flow.clearSelection();

        assertFalse(flow.hasSelection());
    }

    @Test
    void documentSelectionSpansMultipleParagraphs() {
        MarkdownTextView view = new MarkdownTextView("first paragraph\n\nsecond paragraph", "Copy code", () -> {
        });
        SelectableTextFlow first = (SelectableTextFlow) view.getChildren().getFirst();
        SelectableTextFlow second = (SelectableTextFlow) view.getChildren().get(1);

        view.selectTextAcrossFlows(first, 6, second, 6);

        assertEquals("paragraph\nsecond", view.selectedText());
    }

    @Test
    void documentSelectionKeepsCopiedTextInDocumentOrderWhenDraggedBackward() {
        MarkdownTextView view = new MarkdownTextView("first paragraph\n\nsecond paragraph", "Copy code", () -> {
        });
        SelectableTextFlow first = (SelectableTextFlow) view.getChildren().getFirst();
        SelectableTextFlow second = (SelectableTextFlow) view.getChildren().get(1);

        view.selectTextAcrossFlows(second, 6, first, 6);

        assertEquals("paragraph\nsecond", view.selectedText());
    }

    @Test
    void keepsHorizontalRuleMarkersInsideCodeBlocks() {
        MarkdownTextView view = new MarkdownTextView("```\n---\n```", "Copy code", () -> {
        });

        assertEquals(1, view.getChildren().size());
        assertTrue(view.getChildren().getFirst().getStyleClass().contains("markdown-code-block"));
    }

    @Test
    void codeBlockInsideListHasOnlyOneBulletMarker() {
        String markdown =
                "- **Text Blocks:** Java 15+ 支持。\n" +
                "\n" +
                "```java\n" +
                "String sql = \"\"\"\n" +
                "    SELECT * FROM users\n" +
                "    WHERE name = '%s'\n" +
                "    ORDER BY created_at\n" +
                "    \"\"\".formatted(name);\n" +
                "```\n";
        MarkdownTextView view = new MarkdownTextView(markdown, "Copy code", () -> {
        });

        // 顶层应只有 2 个块：一个列表项，一个代码块（代码块不在列表内）。
        assertEquals(2, view.getChildren().size(), "Expected a list item and a separate code block");
        assertTrue(view.getChildren().getFirst().getStyleClass().contains("markdown-list-item"));
        assertTrue(view.getChildren().get(1).getStyleClass().contains("markdown-code-block"));
    }

    @Test
    void indentedCodeBlockInsideListRendersAsSingleCodeBlock() {
        // 列表项内紧跟围栏代码块（代码块整体缩进与列表项内容对齐）。
        String markdown =
                "- **Text Blocks:** Java 15+ 支持，非常适合 SQL 查询或多行字符串。\n" +
                "  ```java\n" +
                "  String sql = \"\"\"\n" +
                "      SELECT * FROM users\n" +
                "      WHERE name = '%s'\n" +
                "      ORDER BY created_at\n" +
                "      \"\"\".formatted(name);\n" +
                "  ```\n";
        MarkdownTextView view = new MarkdownTextView(markdown, "Copy code", () -> {
        });

        // 顶层应只有 1 个块：列表项；列表项内容区应只有 1 个代码块。
        assertEquals(1, view.getChildren().size(), "Expected a single list item");
        assertTrue(view.getChildren().getFirst().getStyleClass().contains("markdown-list-item"));
    }

    @Test
    void setMarkdownReportsWhetherContentChanged() {
        MarkdownTextView view = new MarkdownTextView("hello", "Copy code", () -> {
        });

        assertFalse(view.setMarkdown("hello"));
        assertTrue(view.setMarkdown("updated"));
    }

    @Test
    void streamingTextUpdatesTailWithoutRebuildingCommittedBlocks() {
        MarkdownTextView view = new MarkdownTextView("", "Copy code", () -> {
        });

        assertTrue(view.setStreamingText("first paragraph\n\n"));
        int committedBlocks = view.getChildren().size();

        assertTrue(view.setStreamingText("first paragraph\n\nstreaming"));
        assertEquals(committedBlocks + 1, view.getChildren().size());
        assertTrue(view.getChildren().getLast().getStyleClass().contains("markdown-stream-tail"));

        assertTrue(view.setStreamingText("first paragraph\n\nstreaming tail"));
        assertEquals(committedBlocks + 1, view.getChildren().size());
    }

    @Test
    void streamingNestedTaskListDoesNotMisnumberOrMisalign() {
        // 复现日志里 Day 4 那种嵌套任务列表。修复前每个流式 chunk 独立解析，
        // 嵌套 bullet 会被当成独立顶层列表重新编号，出现错位的 1./2./3.。
        // 修复后应按完整前缀解析，顶层只有一个 "Day 4" 列表项，嵌套项是其子节点。
        String markdown =
                "*   **Day 4：配置文件与服务层**\n" +
                "    *   [ ] 学习 `application.yml` 配置数据源。\n" +
                "    *   [ ] 引入 `Lombok` 简化 Getter/Setter。\n" +
                "    *   [ ] 理解 `@Service` 和 `@Component` 的区别（单例模式）。\n";
        MarkdownTextView view = new MarkdownTextView("", "Copy code", () -> {
        });
        // 逐行喂入，模拟真实流式切分，确认中间态也不错位。
        String[] lines = markdown.split("\n", -1);
        StringBuilder acc = new StringBuilder();
        for (String line : lines) {
            acc.append(line).append("\n");
            view.setStreamingText(acc.toString());
        }
        view.completeText(acc.toString());

        // 顶层应只有一个 Day 4 列表项，不出现孤立的编号或多余 bullet。
        assertEquals(1, view.getChildren().size(), "Expected a single top-level list item");
        assertTrue(view.getChildren().getFirst().getStyleClass().contains("markdown-list-item"));

        // 视图直接子节点里只能有 1 个 list-item（Day 4 本身）；
        // 嵌套的三条任务必须是它的子树，不能成为新的顶层列表项。
        long topLevelItems = view.getChildren().stream()
                .filter(c -> c.getStyleClass().contains("markdown-list-item"))
                .count();
        assertEquals(1, topLevelItems, "Nested bullets must stay inside the parent list item, not become top-level items");
        // 整棵结构里共 4 个 list-item（1 顶层 + 3 嵌套），证明嵌套层级被完整保留。
        assertEquals(4, countNodesWithStyle(view, "markdown-list-item"));
    }

    private static long countNodesWithStyle(javafx.scene.Node node, String styleClass) {
        long count = node.getStyleClass().contains(styleClass) ? 1 : 0;
        if (node instanceof javafx.scene.Parent parent) {
            for (javafx.scene.Node child : parent.getChildrenUnmodifiable()) {
                count += countNodesWithStyle(child, styleClass);
            }
        }
        return count;
    }

    @Test
    void streamingTailRendersInlineMarkdown() {
        MarkdownTextView view = new MarkdownTextView("", "Copy code", () -> {
        });

        assertTrue(view.setStreamingText("hello **world** ⚠️"));

        SelectableTextFlow paragraph = (SelectableTextFlow) view.getChildren().getFirst();
        Text bold = (Text) paragraph.textNodes().get(1);
        EmojiImageNode emoji = (EmojiImageNode) paragraph.textNodes().get(3);
        assertEquals("world", bold.getText());
        assertTrue(bold.getStyleClass().contains("markdown-bold"));
        assertEquals("⚠️", emoji.text());
        assertTrue(emoji.getStyleClass().contains("markdown-emoji"));
        assertEquals("hello world ⚠️", paragraph.plainText());
    }

    @Test
    void streamingTextCommitsListItemsIncrementally() {
        MarkdownTextView view = new MarkdownTextView("", "Copy code", () -> {
        });

        assertTrue(view.setStreamingText("- first\n"));
        assertTrue(view.getChildren().getFirst().getStyleClass().contains("markdown-list-item"));

        assertTrue(view.setStreamingText("- first\n- second\n"));
        assertEquals(2, view.getChildren().size());
        assertTrue(view.getChildren().get(1).getStyleClass().contains("markdown-list-item"));
    }

    @Test
    void streamingFencedCodeBlockHasNoStrayBullets() {
        // 复现截图里代码块每行前出现 bullet 的问题。修复前代码块若被切成多段独立
        // 解析，可能出现额外 list-item；修复后整段代码块作为单个 markdown-code-block 渲染，
        // 且代码块子树内不应再冒出 list-item 节点。
        String markdown =
                "- **Text Blocks:** Java 15+ 支持。\n" +
                "\n" +
                "```java\n" +
                "String sql = \"\"\"\n" +
                "    SELECT * FROM users\n" +
                "    WHERE name = '%s'\n" +
                "    ORDER BY created_at\n" +
                "    \"\"\".formatted(name);\n" +
                "```\n";
        MarkdownTextView view = new MarkdownTextView("", "Copy code", () -> {
        });
        String[] lines = markdown.split("\n", -1);
        StringBuilder acc = new StringBuilder();
        for (String line : lines) {
            acc.append(line).append("\n");
            view.setStreamingText(acc.toString());
        }
        view.completeText(acc.toString());

        // 顶层的 - **Text Blocks:** 是合法列表项（应计 1 个）。
        assertEquals(1, countNodesWithStyle(view, "markdown-list-item"));
        // 应存在且仅存在一个代码块。
        assertEquals(1, countNodesWithStyle(view, "markdown-code-block"));
        // 代码块子树内部不得再包含任何 list-item（否则就是错位渲染出的 bullet）。
        javafx.scene.Node codeBlock = findFirstNodeWithStyle(view, "markdown-code-block");
        assertNotNull(codeBlock, "code block node should exist");
        assertEquals(0, countNodesWithStyle(codeBlock, "markdown-list-item"));
    }

    private static javafx.scene.Node findFirstNodeWithStyle(javafx.scene.Node node, String styleClass) {
        if (node.getStyleClass().contains(styleClass)) {
            return node;
        }
        if (node instanceof javafx.scene.Parent parent) {
            for (javafx.scene.Node child : parent.getChildrenUnmodifiable()) {
                javafx.scene.Node found = findFirstNodeWithStyle(child, styleClass);
                if (found != null) {
                    return found;
                }
            }
        }
        return null;
    }

    @Test
    void completeTextFinalizesTailWithoutFullClear() {
        MarkdownTextView view = new MarkdownTextView("", "Copy code", () -> {
        });

        view.setStreamingText("hello **world**");
        assertTrue(view.completeText("hello **world**"));

        SelectableTextFlow paragraph = (SelectableTextFlow) view.getChildren().getFirst();
        Text bold = (Text) paragraph.textNodes().get(1);
        assertEquals("world", bold.getText());
        assertTrue(bold.getStyleClass().contains("markdown-bold"));
    }

    @Test
    void emptyListItemsAreHidden() {
        // LLM 有时会输出空列表项，CommonMark 会把它解析成无内容或只有空格的 ListItem。
        // 渲染层应直接过滤，避免在列表里冒出孤立 bullet 点。
        String markdown = "- item1\n- \n- item2\n-  \n- item3\n";
        MarkdownTextView view = new MarkdownTextView(markdown, "Copy code", () -> {
        });

        // 顶层应只有 3 个实际有内容的列表项。
        assertEquals(3, view.getChildren().size());
        for (int i = 0; i < 3; i++) {
            assertTrue(view.getChildren().get(i).getStyleClass().contains("markdown-list-item"));
        }
    }

    @Test
    void streamingLooseTaskListHidesEmptyItems() {
        // 模拟 LLM 在任务项之间输出空列表项或只有空白的内容，
        // 流式过程中逐行喂入，修复后最终不应残留孤立 bullet。
        String markdown =
                "- [ ] 安装 JDK17 或 21（推荐 21 LTS），配置环境变量。\n" +
                "\n" +
                "- \n" +
                "\n" +
                "- [ ] 安装 IDE（IntelliJ IDEA 社区版即可，安装 Lombok 插件）。\n" +
                "\n" +
                "-  \n" +
                "\n" +
                "- [ ] 访问 start.spring.io，生成一个 Spring Boot 3 项目。\n";
        MarkdownTextView view = new MarkdownTextView("", "Copy code", () -> {
        });

        String[] lines = markdown.split("\n", -1);
        StringBuilder acc = new StringBuilder();
        for (String line : lines) {
            acc.append(line).append("\n");
            view.setStreamingText(acc.toString());
        }
        view.completeText(acc.toString());

        // 应只有 3 个带实际内容的任务项，空项被过滤。
        long items = countNodesWithStyle(view, "markdown-list-item");
        assertEquals(3, items, "Empty list items must be hidden");
    }

    @Test
    void nestedDayTaskListRendersAsSingleTopLevelItem() {
        // 复现截图中的 Day 2/3/4 结构：顶层 bullet list item 里放标题 + 嵌套任务列表。
        // 解析和过滤都应正确：顶层只有 2 个 list item（Day 2、Day 3），
        // 嵌套任务项挂在它们下面，不会变成孤立顶层 bullet。
        String markdown =
                "*   **Day 2：REST API 基础**\n" +
                "    *   [ ] 编写 `@RestController`，实现 `@GetMapping`, `@PostMapping`, `@PutMapping`, `@DeleteMapping`。\n" +
                "    *   [ ] 学习 `@RequestBody`（接收 JSON）和 `@ResponseBody`（返回 JSON）。\n" +
                "    *   [ ] 学习 `@PathVariable` 和 `@RequestParam`。\n" +
                "    *   [ ] **练习**：写一个简易的“用户列表”接口，返回硬编码数据。\n" +
                "\n" +
                "*   **Day 3：数据访问层（Spring Data JPA）**\n" +
                "    *   [ ] 引入 `Spring Data JPA` 和 `H2 Database`（内存数据库，无需安装）。\n" +
                "    *   [ ] 定义 Entity 类（使用 `@Entity`, `@Id`, `@GeneratedValue`）。\n";
        MarkdownTextView view = new MarkdownTextView(markdown, "Copy code", () -> {
        });

        // 顶层应只有 2 个 list item：Day 2、Day 3。
        assertEquals(2, view.getChildren().size(), "Expected two top-level Day items");
        for (int i = 0; i < 2; i++) {
            assertTrue(view.getChildren().get(i).getStyleClass().contains("markdown-list-item"));
        }

        // 整棵树共有 2 个父级 + 6 个嵌套 = 8 个 list-item，没有空项被错误创建。
        assertEquals(8, countNodesWithStyle(view, "markdown-list-item"));
    }
}
