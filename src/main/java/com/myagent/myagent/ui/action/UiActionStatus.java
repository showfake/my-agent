package com.myagent.myagent.ui.action;

/**
 * UI Action 从模型结构化产物到用户实际操作的可观测状态。
 * 文本回复不参与该状态机，避免“模型说已经弹出”被误当作界面事实。
 */
public enum UiActionStatus {
    MODEL_GENERATED,
    VALIDATED,
    SENT,
    RENDERED,
    CLICKED,
    FAILED
}
