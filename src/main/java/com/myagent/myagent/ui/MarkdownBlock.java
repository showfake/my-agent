package com.myagent.myagent.ui;

import org.commonmark.node.Node;

/**
 * Markdown 顶层块的轻量不可变描述。解析阶段只产生数据模型；渲染阶段根据签名决定
 * 复用、原地更新或创建 JavaFX Node，避免把 AST 和场景图生命周期绑在一起。
 */
record MarkdownBlock(
        Kind kind,
        String signature,
        Node astNode,
        String code,
        String language,
        boolean singleVisualNode) {

    enum Kind {
        NODE,
        CODE
    }
}
