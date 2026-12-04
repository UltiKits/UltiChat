package com.ultikits.plugins.chat.config;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class ConfigTextDefaultsTest {
    @Test
    void eachHistoricalDefaultIsRecognisedWithoutTreatingAnEditAsBuiltIn() {
        var strings = List.of("config_announcement_chat_prefix", "config_join_message_format", "config_quit_message_format",
                "config_join_title_main", "config_first_join_message", "config_channel_global_display_name",
                "config_channel_local_display_name", "config_channel_staff_display_name", "config_autoreply_server_ip_keyword",
                "config_autoreply_server_ip_response", "config_autoreply_rules_info_keyword", "config_autoreply_rules_info_response");
        var lists = List.of("config_announcement_chat_messages", "config_announcement_bossbar_messages",
                "config_announcement_title_messages", "config_welcome_lines");
        for (String key : strings) {
            String original = ConfigTextDefaults.historical(key, "en");
            assertThat(original).as(key).isNotBlank();
            assertThat(ConfigTextDefaults.isBuiltIn(key, null, original)).as(key).isTrue();
            for (String language : ConfigTextDefaults.LANGUAGES) {
                String historical = ConfigTextDefaults.historical(key, language);
                assertThat(historical).as(key).isNotBlank();
                assertThat(ConfigTextDefaults.isBuiltIn(key, historical, original)).isTrue();
                assertThat(ConfigTextDefaults.isBuiltIn(key, historical + "!", original)).isFalse();
            }
        }
        for (String key : lists) {
            List<String> original = List.of(ConfigTextDefaults.historical(key, "en").split("\n"));
            assertThat(ConfigTextDefaults.isBuiltIn(key, null, original)).isTrue();
            for (String language : ConfigTextDefaults.LANGUAGES) {
                List<String> historical = List.of(ConfigTextDefaults.historical(key, language).split("\n"));
                assertThat(ConfigTextDefaults.isBuiltIn(key, historical, original)).isTrue();
                assertThat(ConfigTextDefaults.isBuiltIn(key, historical.reversed().equals(historical)
                        ? List.of(historical.getFirst() + "!") : historical.reversed(), original)).isFalse();
            }
        }
    }
}
