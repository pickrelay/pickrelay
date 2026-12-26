package io.github.pickyrelay.buildlogic;

/**
 * Says whether a text is JSON exactly as the standard has it (RFC 8259). The reader the build otherwise uses
 * (Groovy's) also takes a file that was cut off, or has a comma too many, and reads what it can; an app would not
 * read such a file at all. What goes into the app as it is written (the recipe list) is checked with this first.
 */
final class StrictJson {
    /** Far deeper than a recipe ever is; a file made to be deeper is refused rather than followed down. */
    private static final int MAX_DEPTH = 64;

    private final String text;
    private int at;

    private StrictJson(String text) {
        this.text = text;
    }

    /** Null when {@code text} is one JSON value and nothing else; otherwise what is wrong and where. */
    static String problem(String text) {
        StrictJson json = new StrictJson(text);
        try {
            json.space();
            json.value(0);
            json.space();
            if (json.at < text.length()) {
                throw json.wrong("something follows the end of the JSON");
            }
            return null;
        } catch (IllegalArgumentException e) {
            return e.getMessage();
        }
    }

    private IllegalArgumentException wrong(String what) {
        int line = 1;
        int column = 1;
        for (int i = 0; i < at && i < text.length(); i++) {
            if (text.charAt(i) == '\n') {
                line++;
                column = 1;
            } else {
                column++;
            }
        }
        return new IllegalArgumentException(what + " (line " + line + ", column " + column + ")");
    }

    private char peek() {
        if (at >= text.length()) {
            throw wrong("the text ends too early");
        }
        return text.charAt(at);
    }

    private void space() {
        while (at < text.length()) {
            char c = text.charAt(at);
            if (c != ' ' && c != '\n' && c != '\r' && c != '\t') {
                return;
            }
            at++;
        }
    }

    private void value(int depth) {
        if (depth > MAX_DEPTH) {
            throw wrong("nested deeper than " + MAX_DEPTH + " levels");
        }
        char c = peek();
        if (c == '{') {
            object(depth);
        } else if (c == '[') {
            array(depth);
        } else if (c == '"') {
            string();
        } else if (c == '-' || (c >= '0' && c <= '9')) {
            number();
        } else if (text.startsWith("true", at) || text.startsWith("null", at)) {
            at += 4;
        } else if (text.startsWith("false", at)) {
            at += 5;
        } else {
            throw wrong("a value was expected");
        }
    }

    private void object(int depth) {
        at++;
        space();
        if (peek() == '}') {
            at++;
            return;
        }
        while (true) {
            space();
            if (peek() != '"') {
                throw wrong("a name in double quotes was expected");
            }
            string();
            space();
            if (peek() != ':') {
                throw wrong("a colon was expected after the name");
            }
            at++;
            space();
            value(depth + 1);
            space();
            char c = peek();
            at++;
            if (c == '}') {
                return;
            }
            if (c != ',') {
                at--;
                throw wrong("a comma or } was expected");
            }
        }
    }

    private void array(int depth) {
        at++;
        space();
        if (peek() == ']') {
            at++;
            return;
        }
        while (true) {
            space();
            value(depth + 1);
            space();
            char c = peek();
            at++;
            if (c == ']') {
                return;
            }
            if (c != ',') {
                at--;
                throw wrong("a comma or ] was expected");
            }
        }
    }

    private void string() {
        at++;
        while (true) {
            char c = peek();
            at++;
            if (c == '"') {
                return;
            }
            if (c < 0x20) {
                at--;
                throw wrong("a line break or another control character stands inside a text");
            }
            if (c == '\\') {
                char escaped = peek();
                at++;
                if (escaped == 'u') {
                    for (int i = 0; i < 4; i++) {
                        if (Character.digit(peek(), 16) < 0) {
                            throw wrong("\\u must be followed by four hexadecimal digits");
                        }
                        at++;
                    }
                } else if ("\"\\/bfnrt".indexOf(escaped) < 0) {
                    at--;
                    throw wrong("\\" + escaped + " is not an escape of JSON");
                }
            }
        }
    }

    private void number() {
        if (peek() == '-') {
            at++;
        }
        if (peek() == '0') {
            at++;
        } else {
            digits();
        }
        if (at < text.length() && text.charAt(at) == '.') {
            at++;
            digits();
        }
        if (at < text.length() && (text.charAt(at) == 'e' || text.charAt(at) == 'E')) {
            at++;
            if (peek() == '+' || peek() == '-') {
                at++;
            }
            digits();
        }
        if (at < text.length() && (Character.isLetterOrDigit(text.charAt(at)) || text.charAt(at) == '.')) {
            throw wrong("this is not a number of JSON");
        }
    }

    private void digits() {
        char c = peek();
        if (c < '0' || c > '9') {
            throw wrong("a digit was expected");
        }
        while (at < text.length() && text.charAt(at) >= '0' && text.charAt(at) <= '9') {
            at++;
        }
    }
}
