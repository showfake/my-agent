package com.myagent.myagent.ui;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

class MarkdownBlockParserTest {
    @Test
    void producesStableSignaturesForUnchangedBlocks() {
        List<MarkdownBlock> first = MarkdownBlockParser.parseBlocks("hello\n\n```java\nint n = 1;\n```\n");
        List<MarkdownBlock> second = MarkdownBlockParser.parseBlocks("hello\n\n```java\nint n = 1;\n```\n");

        assertEquals(first.stream().map(MarkdownBlock::signature).toList(),
                second.stream().map(MarkdownBlock::signature).toList());
        assertEquals(MarkdownBlock.Kind.CODE, first.get(1).kind());
        assertEquals("java", first.get(1).language());
    }

    @Test
    void changesOnlyTheEditedBlockSignature() {
        List<MarkdownBlock> before = MarkdownBlockParser.parseBlocks("stable\n\nold tail");
        List<MarkdownBlock> after = MarkdownBlockParser.parseBlocks("stable\n\nnew tail");

        assertEquals(before.getFirst().signature(), after.getFirst().signature());
        assertNotEquals(before.getLast().signature(), after.getLast().signature());
    }
}
