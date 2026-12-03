package com.ultikits.plugins.chat.config;

import com.ultikits.ultitools.abstracts.AbstractConfigEntity;
import com.ultikits.ultitools.annotations.ConfigEntity;
import com.ultikits.ultitools.annotations.ConfigEntry;
import lombok.Getter;
import lombok.Setter;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

/**
 * Channel settings.
 */
@Getter
@Setter
@ConfigEntity("config/channels.yml")
public class ChannelConfig extends AbstractConfigEntity {

    /** The display name every earlier version shipped for each shipped channel, by channel ID. */
    static final Map<String, String> SHIPPED_DISPLAY_NAMES;

    static {
        Map<String, String> names = new LinkedHashMap<>();
        names.put("global", "&f[Global]");
        names.put("local", "&a[Local]");
        names.put("staff", "&c[Staff]");
        SHIPPED_DISPLAY_NAMES = Collections.unmodifiableMap(names);
    }

    /**
     * The three channel formats earlier versions shipped, and wrote into every server's
     * {@code channels.yml} (taken from the shipped file and the default map at the module's initial
     * commit, the only version either ever had). They were never applied, so an upgraded server
     * holding one of them has never seen it: removing it from the file keeps that server's chat line
     * exactly as it was and makes the file say so (UltiKits/UltiChat#16, #18). Two of them name no
     * player at all. These old formats are ignored. An operator cannot deliberately choose one
     * of these exact strings -- any change, even one character, makes a format count as custom.
     */
    static final Set<String> LEGACY_SHIPPED_FORMATS = Collections.unmodifiableSet(
            new HashSet<String>(Arrays.asList(
                    "{display}&f: {message}",
                    "{display}&7: {message}",
                    "&c[Staff] &f{player}&7: {message}")));

    @ConfigEntry(path = "channels.enabled", comment = "{chat.config.comment.channels.enabled}", previousComments = "Enable channel system / 启用频道系统")
    private boolean enabled = true;

    @ConfigEntry(path = "channels.default-channel", comment = "{chat.config.comment.channels.default.channel}", previousComments = "Default channel for new players / 默认频道")
    private String defaultChannel = "global";

    /**
     * Channel definitions. A channel may set {@code format:} to replace the chat line for its
     * members, with {@code {display}} for the channel's display name; without one the line is the
     * global {@code chat.format} with the display name in front. Either way, a line format is applied
     * only while {@code channels.enabled} and {@code chat.format-enabled} (in {@code chat.yml}) are
     * both true. The shipped channels set none (UltiKits/UltiChat#16); formats from older releases
     * are ignored when they exactly match a historical default.
     */
    @ConfigEntry(path = "channels.channels", comment = "{chat.config.comment.channels.channels}", previousComments = "Channel definitions / 频道定义")
    private Map<String, Map<String, Object>> channels = new HashMap<String, Map<String, Object>>() {{
        HashMap<String, Object> global = new HashMap<>();
        global.put("display-name", SHIPPED_DISPLAY_NAMES.get("global"));
        global.put("permission", "");
        global.put("range", -1);
        global.put("cross-world", true);
        put("global", global);

        HashMap<String, Object> local = new HashMap<>();
        local.put("display-name", SHIPPED_DISPLAY_NAMES.get("local"));
        local.put("permission", "");
        local.put("range", 100);
        local.put("cross-world", false);
        put("local", local);

        HashMap<String, Object> staff = new HashMap<>();
        staff.put("display-name", SHIPPED_DISPLAY_NAMES.get("staff"));
        staff.put("permission", "ultichat.channel.staff");
        staff.put("range", -1);
        staff.put("cross-world", true);
        put("staff", staff);
    }};

    public ChannelConfig() {
        super("config/channels.yml");
    }

    public static boolean hasBuiltInDisplayName(String channel, Object configured) {
        String original = SHIPPED_DISPLAY_NAMES.get(channel);
        return original != null
                && ConfigTextDefaults.isBuiltIn("config_channel_" + channel + "_display_name", configured, original);
    }

    public static boolean isLegacyShippedFormat(Object configured) {
        return LEGACY_SHIPPED_FORMATS.contains(configured);
    }
}
