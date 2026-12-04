package com.ultikits.plugins.chat.text;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;

import java.util.Locale;
import java.util.regex.Pattern;

public final class LegacyConfigText {
    private static final Pattern UPPERCASE_CODE = Pattern.compile("&[A-FK-ORX]");
    private static final Pattern AMPERSAND_CODE = Pattern.compile("(?i)&[0-9a-fk-orx]");

    private LegacyConfigText() {
    }

    public static Component text(String value) {
        String normalized = UPPERCASE_CODE.matcher(value).replaceAll(match -> match.group().toLowerCase(Locale.ROOT));
        return LegacyComponentSerializer.legacyAmpersand().deserialize(normalized);
    }

    public static String sectionTemplate(String value) {
        return AMPERSAND_CODE.matcher(value).replaceAll(match ->
                LegacyComponentSerializer.SECTION_CHAR + match.group().substring(1).toLowerCase(Locale.ROOT));
    }

    public static Component sectionText(String value) {
        return LegacyComponentSerializer.legacySection().deserialize(value);
    }
}
