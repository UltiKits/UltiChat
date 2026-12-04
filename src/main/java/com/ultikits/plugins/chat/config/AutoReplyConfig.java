package com.ultikits.plugins.chat.config;

import com.ultikits.ultitools.abstracts.AbstractConfigEntity;
import com.ultikits.ultitools.annotations.ConfigEntity;
import com.ultikits.ultitools.annotations.ConfigEntry;
import com.ultikits.ultitools.annotations.config.Range;
import lombok.Getter;
import lombok.Setter;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * Auto-reply settings.
 */
@Getter
@Setter
@ConfigEntity("config/autoreply.yml")
public class AutoReplyConfig extends AbstractConfigEntity {

    /** The keyword and response every earlier version shipped for each example rule, by rule name. */
    static final Map<String, List<String>> SHIPPED_RULES;

    static {
        Map<String, List<String>> rules = new LinkedHashMap<>();
        rules.put("server-ip", Collections.unmodifiableList(Arrays.asList("server IP", "Server address: play.example.com")));
        rules.put("rules-info", Collections.unmodifiableList(Arrays.asList("rules", "Please check /rules for server rules.")));
        SHIPPED_RULES = Collections.unmodifiableMap(rules);
    }

    /**
     * The longest {@code autoreply.cooldown} the setting accepts, in seconds. The auto-reply
     * cooldown table keeps an entry for this long, so a raised cooldown still counts it.
     */
    public static final int MAX_COOLDOWN_SECONDS = 300;

    @ConfigEntry(path = "autoreply.enabled", comment = "{chat.config.comment.autoreply.enabled}", previousComments = "Enable auto-reply / 启用自动回复")
    private boolean enabled = true;

    @Range(min = 0, max = MAX_COOLDOWN_SECONDS)
    @ConfigEntry(path = "autoreply.cooldown", comment = "{chat.config.comment.autoreply.cooldown}", previousComments = "Global cooldown between auto-replies (seconds) / 全局冷却(秒)")
    private int cooldown = 10;

    @ConfigEntry(path = "autoreply.rules", comment = "{chat.config.comment.autoreply.rules}", previousComments = "Auto-reply rules / 自动回复规则")
    private Map<String, Map<String, Object>> rules = new HashMap<String, Map<String, Object>>() {{
        HashMap<String, Object> rule1 = new HashMap<>();
        rule1.put("keyword", SHIPPED_RULES.get("server-ip").get(0));
        rule1.put("response", SHIPPED_RULES.get("server-ip").get(1));
        rule1.put("mode", "contains");
        rule1.put("case-sensitive", false);
        put("server-ip", rule1);

        HashMap<String, Object> rule2 = new HashMap<>();
        rule2.put("keyword", SHIPPED_RULES.get("rules-info").get(0));
        rule2.put("response", SHIPPED_RULES.get("rules-info").get(1));
        rule2.put("mode", "contains");
        rule2.put("case-sensitive", false);
        put("rules-info", rule2);
    }};

    public AutoReplyConfig() {
        super("config/autoreply.yml");
    }

    public static boolean isBuiltInRule(String name, Map<String, Object> rule) {
        List<String> original = SHIPPED_RULES.get(name);
        return original != null
                && ConfigTextDefaults.isBuiltIn(historicalKey(name, "keyword"), rule.get("keyword"), original.getFirst())
                && ConfigTextDefaults.isBuiltIn(historicalKey(name, "response"), rule.get("response"), original.getLast());
    }

    public static List<String> builtInKeywords(String name, Optional<Locale> forced, Locale fallback) {
        String key = historicalKey(name, "keyword");
        if (forced.isPresent()) {
            String keyword = ConfigTextDefaults.historical(key, forced.get().getLanguage());
            if (keyword == null) {
                keyword = ConfigTextDefaults.historical(key, fallback.getLanguage());
            }
            return List.of(keyword == null ? SHIPPED_RULES.get(name).getFirst() : keyword);
        }
        return ConfigTextDefaults.LANGUAGES.stream()
                .map(language -> ConfigTextDefaults.historical(key, language))
                .filter(Objects::nonNull).distinct().toList();
    }

    public static String builtInResponseKey(String name) {
        return "chat.defaults.autoreply." + name.replace('-', '.');
    }

    private static String historicalKey(String name, String suffix) {
        return "config_autoreply_" + name.replace('-', '_') + "_" + suffix;
    }
}
