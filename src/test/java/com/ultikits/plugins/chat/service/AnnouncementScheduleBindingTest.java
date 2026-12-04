package com.ultikits.plugins.chat.service;

import com.ultikits.plugins.chat.UltiChat;
import com.ultikits.plugins.chat.config.AnnouncementConfig;
import com.ultikits.plugins.chat.text.LegacyConfigText;
import com.ultikits.ultitools.annotations.Autowired;
import com.ultikits.ultitools.annotations.Scheduled;
import com.ultikits.ultitools.testkit.UltiToolsTest;
import com.ultikits.ultitools.testkit.config.ConfigOverride;
import com.ultikits.ultitools.testkit.time.TestTime;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.ServerMock;

import java.io.IOException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@UltiToolsTest(value = UltiChat.class, config = {
        @ConfigOverride(module = UltiChat.class, entity = AnnouncementConfig.class, key = "announcements.chat.interval", value = "5"),
        @ConfigOverride(module = UltiChat.class, entity = AnnouncementConfig.class, key = "announcements.chat.prefix", value = "'&f'"),
        @ConfigOverride(module = UltiChat.class, entity = AnnouncementConfig.class, key = "announcements.chat.messages", value = "['First', 'Second']")
})
class AnnouncementScheduleBindingTest {
    @Autowired private AnnouncementConfig config;

    @Test
    void reloadAppliesTheNewIntervalFromTheLastRun(ServerMock server) throws Exception {
        var player = server.addPlayer();
        while (player.nextComponentMessage() != null) {
            continue;
        }
        var time = new TestTime(server);
        var schedule = AnnouncementService.class.getMethod("broadcastChat").getAnnotation(Scheduled.class);
        time.advanceTicksFor(1, schedule);
        assertThat(player.nextComponentMessage()).isEqualTo(LegacyConfigText.text("&fFirst"));
        time.advanceTicksFor(100, schedule);
        assertThat(player.nextComponentMessage()).isEqualTo(LegacyConfigText.text("&fSecond"));
        time.advanceTicksFor(9, schedule);
        reloadInterval(server, 2);
        assertThat(config.getChatInterval()).isEqualTo(2);
        time.advanceTicksFor(30, schedule);
        assertThat(player.nextComponentMessage()).isNull();
        time.advanceTicksFor(1, schedule);
        assertThat(player.nextComponentMessage()).isEqualTo(LegacyConfigText.text("&fFirst"));
    }

    @Test
    void boundIntervalsRejectZeroThroughTheSameValidatorAsThePanel() throws Exception {
        for (String kind : new String[]{"chat", "bossbar", "title"}) {
            String key = "announcements." + kind + ".interval";
            var proposed = new com.google.gson.JsonObject();
            proposed.addProperty(key, 0);
            assertThatThrownBy(() -> config.validateProposedProperties(proposed)).hasMessageContaining(key);
            proposed.addProperty(key, 30);
            config.validateProposedProperties(proposed);
        }
        assertThat(config.getChatInterval()).isEqualTo(5);
    }

    private void reloadInterval(ServerMock server, int seconds) throws IOException {
        var file = server.getPluginManager().getPlugin("UltiTools").getDataFolder().toPath()
                .resolve("pluginConfig/UltiTools-Chat/config/announcements.yml").toFile();
        var yaml = YamlConfiguration.loadConfiguration(file);
        yaml.set("announcements.chat.interval", seconds);
        yaml.save(file);
        assertThat(server.dispatchCommand(server.getConsoleSender(), "uchat reload")).isTrue();
    }
}
