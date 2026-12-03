package com.ultikits.plugins.chat.service;

import com.ultikits.plugins.chat.UltiChat;
import com.ultikits.plugins.chat.config.AnnouncementConfig;
import com.ultikits.plugins.chat.text.LegacyConfigText;
import com.ultikits.ultitools.annotations.Scheduled;
import com.ultikits.ultitools.testkit.UltiToolsTest;
import com.ultikits.ultitools.testkit.config.ConfigOverride;
import com.ultikits.ultitools.testkit.time.TestTime;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.ServerMock;

import static org.assertj.core.api.Assertions.assertThat;

@UltiToolsTest(value = UltiChat.class, config = {
        @ConfigOverride(module = UltiChat.class, entity = AnnouncementConfig.class, key = "announcements.bossbar.enabled", value = "true"),
        @ConfigOverride(module = UltiChat.class, entity = AnnouncementConfig.class, key = "announcements.bossbar.interval", value = "2"),
        @ConfigOverride(module = UltiChat.class, entity = AnnouncementConfig.class, key = "announcements.bossbar.duration", value = "1"),
        @ConfigOverride(module = UltiChat.class, entity = AnnouncementConfig.class, key = "announcements.bossbar.messages", value = "['&bOne', '&aTwo']")
})
class AnnouncementTimingTest {
    @Test
    void bossBarRotatesOnItsConfiguredPeriodAndIsHiddenOnTime(ServerMock server) throws Exception {
        var viewer = server.addPlayer();
        var time = new TestTime(server);
        var schedule = AnnouncementService.class.getMethod("broadcastBossBar").getAnnotation(Scheduled.class);
        assertThat(viewer.getBossBars()).isEmpty();
        time.advanceTicksFor(1, schedule);
        assertThat(viewer.getBossBars()).singleElement().satisfies(bar ->
                assertThat(bar.name()).isEqualTo(LegacyConfigText.text("&bOne")));
        time.advanceTicksFor(19, schedule);
        assertThat(viewer.getBossBars()).hasSize(1);
        time.advanceTicksFor(1, schedule);
        assertThat(viewer.getBossBars()).isEmpty();
        time.advanceTicksFor(19, schedule);
        assertThat(viewer.getBossBars()).isEmpty();
        time.advanceTicksFor(1, schedule);
        assertThat(viewer.getBossBars()).singleElement().satisfies(bar ->
                assertThat(bar.name()).isEqualTo(LegacyConfigText.text("&aTwo")));
    }
}
