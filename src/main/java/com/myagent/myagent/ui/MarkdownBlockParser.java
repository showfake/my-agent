package com.myagent.myagent.ui;

import org.commonmark.Extension;
import org.commonmark.ext.gfm.tables.TablesExtension;
import org.commonmark.node.Code;
import org.commonmark.node.FencedCodeBlock;
import org.commonmark.node.HtmlBlock;
import org.commonmark.node.HtmlInline;
import org.commonmark.node.IndentedCodeBlock;
import org.commonmark.node.Node;
import org.commonmark.parser.Parser;

import java.util.ArrayList;
import java.util.List;

/** 单例 CommonMark 解析入口，同时生成可用于 JavaFX block diff 的稳定签名。 */
final class MarkdownBlockParser {
    private static final List<Extension> EXTENSIONS = List.of(TablesExtension.create());
    private static final Parser PARSER = Parser.builder().extensions(EXTENSIONS).build();

    private MarkdownBlockParser() {
    }

    static Node parseDocument(String markdown) {
        return PARSER.parse(markdown == null ? "" : markdown);
    }

    static List<MarkdownBlock> parseBlocks(String markdown) {
        Node document = parseDocument(markdown);
        List<MarkdownBlock> blocks = new ArrayList<>();
        Node node = document.getFirstChild();
        int index = 0;
        while (node != null) {
            blocks.add(toBlock(node, index++));
            node = node.getNext();
        }
        return List.copyOf(blocks);
    }

    private static MarkdownBlock toBlock(Node node, int index) {
        if (node instanceof FencedCodeBlock fenced) {
            String language = fenced.getInfo() == null ? "" : fenced.getInfo();
            String code = fenced.getLiteral();
            return new MarkdownBlock(
                    MarkdownBlock.Kind.CODE,
                    "code|" + index + "|" + language + "|" + code,
                    node,
                    code,
                    language,
                    true);
        }
        if (node instanceof IndentedCodeBlock indented) {
            String code = indented.getLiteral();
            return new MarkdownBlock(
                    MarkdownBlock.Kind.CODE,
                    "code|" + index + "||" + code,
                    node,
                    code,
                    "",
                    true);
        }
        return new MarkdownBlock(
                MarkdownBlock.Kind.NODE,
                node.getClass().getName() + "|" + index + "|" + textSignature(node),
                node,
                "",
                "",
                MarkdownTextView.isSingleVisualBlockType(node));
    }

    private static String textSignature(Node node) {
        StringBuilder result = new StringBuilder(node.getClass().getName());
        if (node instanceof org.commonmark.node.Text text) {
            result.append('|').append(text.getLiteral());
        } else if (node instanceof Code code) {
            result.append('|').append(code.getLiteral());
        } else if (node instanceof HtmlBlock html) {
            result.append('|').append(html.getLiteral());
        } else if (node instanceof HtmlInline html) {
            result.append('|').append(html.getLiteral());
        }
        Node child = node.getFirstChild();
        while (child != null) {
            result.append('{').append(textSignature(child)).append('}');
            child = child.getNext();
        }
        return result.toString();
    }
}
