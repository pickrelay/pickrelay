package io.github.pickyrelay.buildlogic;

import java.util.Locale;

/** Small helpers for writing Android resource files. */
public final class AndroidText {
    private AndroidText() {
    }

    /**
     * Escapes a text so that it can stand between {@code <string>} or {@code <item>} tags and come back unchanged
     * from {@code Resources.getString()}. First the Android rules (they apply after the XML is read), then XML.
     */
    public static String escape(String text) {
        StringBuilder out = new StringBuilder(text.length() + 16);
        int last = text.length() - 1;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c == '\\') {
                out.append("\\\\");
            } else if (c == '\'') {
                out.append("\\'");
            } else if (c == '"') {
                out.append("\\\"");
            } else if (c == '\n') {
                out.append("\\n");
            } else if (c == '\t') {
                out.append("\\t");
            } else if (c == ' ') {
                // Android trims spaces at both ends and folds a run of spaces into one.
                out.append(i == 0 || i == last || text.charAt(i - 1) == ' ' ? "\\u0020" : " ");
            } else if ((c == '@' || c == '?') && i == 0) {
                out.append('\\').append(c);
            } else if (c > 0x7F && isSeparator(c)) {
                // Spaces that cannot be seen (no-break space and so on) are written out.
                out.append(String.format("\\u%04X", (int) c));
            } else if (c == '&') {
                out.append("&amp;");
            } else if (c == '<') {
                out.append("&lt;");
            } else if (c == '>') {
                out.append("&gt;");
            } else {
                out.append(c);
            }
        }
        return out.toString();
    }

    private static boolean isSeparator(char c) {
        int type = Character.getType(c);
        return type == Character.SPACE_SEPARATOR || type == Character.LINE_SEPARATOR || type == Character.PARAGRAPH_SEPARATOR;
    }

    /** Turns a language tag such as {@code ko}, {@code pt-BR} or {@code zh-Hans} into a values folder name. */
    public static String valuesFolder(String languageTag) {
        if (languageTag.equals("default")) {
            return "values";
        }
        String[] parts = languageTag.split("-");
        String language = parts[0].toLowerCase(Locale.ROOT);
        if (parts.length == 1) {
            return "values-" + language;
        }
        if (parts.length == 2 && parts[1].length() == 2 && parts[1].chars().allMatch(Character::isLetter)) {
            return "values-" + language + "-r" + parts[1].toUpperCase(Locale.ROOT);
        }
        return "values-b+" + String.join("+", parts);
    }
}
