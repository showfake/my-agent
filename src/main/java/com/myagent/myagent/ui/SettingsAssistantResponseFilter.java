package com.myagent.myagent.ui;

import com.myagent.myagent.settings.SettingsOption;
import com.myagent.myagent.settings.SettingsQuestion;

import java.util.Locale;

final class SettingsAssistantResponseFilter {
    private SettingsAssistantResponseFilter() {
    }

    static String compactRepeatedOptions(String rawAnswer, SettingsQuestion question, String fallback) {
        String answer = rawAnswer == null ? "" : rawAnswer.trim();
        if (answer.isEmpty() || question == null || question.options().isEmpty()) {
            return answer;
        }
        return repeatsMultipleOptions(answer, question)
                ? (fallback == null ? "" : fallback.trim())
                : answer;
    }

    private static boolean repeatsMultipleOptions(String answer, SettingsQuestion question) {
        String normalizedAnswer = normalize(answer);
        int mentionedOptions = 0;
        for (SettingsOption option : question.options()) {
            if (mentionsOption(normalizedAnswer, option)) {
                mentionedOptions++;
            }
        }
        int threshold = Math.min(question.options().size(), 2);
        return mentionedOptions >= threshold;
    }

    private static boolean mentionsOption(String normalizedAnswer, SettingsOption option) {
        return containsNormalized(normalizedAnswer, option.label())
                || containsNormalized(normalizedAnswer, option.value());
    }

    private static boolean containsNormalized(String normalizedAnswer, String source) {
        String needle = normalize(source);
        return !needle.isEmpty() && normalizedAnswer.contains(needle);
    }

    private static String normalize(String text) {
        if (text == null || text.isBlank()) {
            return "";
        }
        StringBuilder normalized = new StringBuilder(text.length());
        text.toLowerCase(Locale.ROOT).codePoints()
                .filter(Character::isLetterOrDigit)
                .forEach(normalized::appendCodePoint);
        return normalized.toString();
    }
}
