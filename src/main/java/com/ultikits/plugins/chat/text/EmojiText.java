package com.ultikits.plugins.chat.text;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Keeps the colours of an emoji mapping apart from the text a player typed (UltiKits/UltiChat#107).
 * A mapping's own codes are translated on their own, and the mapping is bracketed by markers until the
 * whole line is known; {@link #close} then puts the colour and style from before the emoji back after it.
 * The markers are control characters, which a client cannot send, and hold nothing a shortcode could match.
 */
public final class EmojiText {
    /** Stands in for a section sign that is text, not the start of a code. */
    public static final String LITERAL_SECTION = "\u0001";

    private static final String START = "\u0002";
    private static final String END = "\u0003";
    private static final String CODE = "\u00a7(?:x(?:\u00a7[0-9a-fA-F]){6}|#[0-9a-fA-F]{6}|[0-9a-fk-or])";
    private static final Pattern BARE_SECTION = Pattern.compile("(?!" + CODE + ")\u00a7");
    private static final Pattern TOKENS = Pattern.compile(CODE + "|" + START + "|" + END + "|(?s:.)");

    private EmojiText() {
    }

    /** The replacement text for a mapping value; a value without colour codes is returned as it is. */
    public static String of(String value) {
        String translated = BARE_SECTION.matcher(LegacyConfigText.sectionTemplate(value)).replaceAll(LITERAL_SECTION);
        return translated.indexOf('\u00a7') < 0 ? translated : START + translated + END;
    }

    /** Removes the markers from a section-coded line, restoring the surrounding style after each emoji. */
    public static String close(String line) {
        if (!line.contains(START)) {
            return line;
        }
        StringBuilder out = new StringBuilder(line.length());
        Deque<String> outer = new ArrayDeque<>();
        String style = "";
        boolean restore = false;
        Matcher tokens = TOKENS.matcher(line);
        while (tokens.find()) {
            String token = tokens.group();
            if (token.equals(START)) {
                outer.push(style);
            } else if (token.equals(END)) {
                if (!outer.isEmpty()) {
                    String before = outer.pop();
                    restore |= !before.equals(style);
                    style = before;
                }
            } else {
                boolean code = token.length() > 1;
                boolean decoration = code && "klmno".indexOf(token.charAt(1)) >= 0;
                // A colour or a reset replaces the whole style, so nothing has to be restored before it.
                if (restore && (!code || decoration)) {
                    out.append("\u00a7r").append(style);
                }
                restore = false;
                if (decoration) {
                    style = style.contains(token) ? style : style + token;
                } else if (code) {
                    style = token.equals("\u00a7r") ? "" : token;
                }
                out.append(token);
            }
        }
        return out.toString();
    }
}
