package com.ultikits.plugins.chat.service;

import com.ultikits.plugins.chat.UltiChat;
import com.ultikits.plugins.chat.config.AnnouncementConfig;
import com.ultikits.plugins.chat.text.LegacyConfigText;
import com.ultikits.ultitools.annotations.Autowired;
import com.ultikits.ultitools.testkit.UltiToolsTest;
import com.ultikits.ultitools.testkit.config.ConfigOverride;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.title.Title;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.ServerMock;
import org.mockbukkit.mockbukkit.entity.PlayerMock;

import java.time.Duration;
import java.util.List;
import java.util.Locale;

import static org.assertj.core.api.Assertions.assertThat;

@UltiToolsTest(value = UltiChat.class, config = {
        @ConfigOverride(module = UltiChat.class, entity = AnnouncementConfig.class, key = "announcements.chat.prefix", value = "'&6[Custom] &f'"),
        @ConfigOverride(module = UltiChat.class, entity = AnnouncementConfig.class, key = "announcements.chat.messages", value = "['First', '&bSecond']"),
        @ConfigOverride(module = UltiChat.class, entity = AnnouncementConfig.class, key = "announcements.title.enabled", value = "true"),
        @ConfigOverride(module = UltiChat.class, entity = AnnouncementConfig.class, key = "announcements.title.messages", value = "['&aHeading||&bSubtitle', 'Next']"),
        @ConfigOverride(module = UltiChat.class, entity = AnnouncementConfig.class, key = "announcements.title.fade-in", value = "6")
})
class AnnouncementServiceTest {
    @Autowired private AnnouncementService service;
    @Autowired private AnnouncementConfig config;

    @Test
    void chatRotatesAndKeepsOperatorPrefixAndColorsForAllPlayers(ServerMock server) {
        var first = server.addPlayer("English");
        var second = server.addPlayer("Chinese");
        first.setLocale(Locale.ENGLISH);
        second.setLocale(Locale.SIMPLIFIED_CHINESE);
        drain(first);
        drain(second);
        for (String line : List.of("&6[Custom] &fFirst", "&6[Custom] &f&bSecond", "&6[Custom] &fFirst")) {
            service.broadcastChat();
            assertThat(first.nextComponentMessage()).isEqualTo(LegacyConfigText.text(line));
            assertThat(second.nextComponentMessage()).isEqualTo(LegacyConfigText.text(line));
        }
        config.setChatEnabled(false);
        service.broadcastChat();
        assertThat(first.nextComponentMessage()).isNull();
        config.setChatEnabled(true);
        config.setChatMessages(List.of());
        service.broadcastChat();
        assertThat(first.nextComponentMessage()).isNull();
    }

    @Test
    void titleSeparatesSubtitleAndRotatesWithoutReusingIt(ServerMock server) {
        var player = new TitleReceiver(server);
        server.addPlayer(player);
        player.lastTitle = null;
        service.broadcastTitle();
        assertThat(player.lastTitle.title()).isEqualTo(LegacyConfigText.text("&aHeading"));
        assertThat(player.lastTitle.subtitle()).isEqualTo(LegacyConfigText.text("&bSubtitle"));
        assertThat(player.lastTitle.times().fadeIn()).isEqualTo(Duration.ofMillis(300));
        service.broadcastTitle();
        assertThat(player.lastTitle.title()).isEqualTo(Component.text("Next"));
        assertThat(player.lastTitle.subtitle()).isEqualTo(Component.empty());
        config.setTitleEnabled(false);
        player.lastTitle = null;
        service.broadcastTitle();
        assertThat(player.lastTitle).isNull();
    }

    private static void drain(PlayerMock player) {
        while (player.nextComponentMessage() != null) {
            continue;
        }
    }

    private static final class TitleReceiver extends PlayerMock {
        private Title lastTitle;

        private TitleReceiver(ServerMock server) {
            super(server, "Tester");
        }

        @Override
        public void showTitle(Title title) {
            lastTitle = title;
        }
    }
}
