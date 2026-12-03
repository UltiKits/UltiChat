package com.ultikits.plugins.chat.listener;

import com.ultikits.plugins.chat.UltiChat;
import com.ultikits.plugins.chat.config.ChannelConfig;
import com.ultikits.plugins.chat.config.ChatConfig;
import com.ultikits.plugins.chat.service.AntiSpamService;
import com.ultikits.plugins.chat.service.ChannelService;
import com.ultikits.ultitools.annotations.Autowired;
import com.ultikits.ultitools.testkit.UltiToolsTest;
import com.ultikits.ultitools.testkit.config.ConfigOverride;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.ServerMock;
import org.mockbukkit.mockbukkit.entity.PlayerMock;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@UltiToolsTest(value = UltiChat.class, config = {
        @ConfigOverride(module = UltiChat.class, entity = ChannelConfig.class, key = "channels.default-channel", value = "local"),
        @ConfigOverride(module = UltiChat.class, entity = ChatConfig.class, key = "anti-spam.cooldown", value = "0")
})
class PlayerChannelListenerTest {
    @Autowired private ChannelService channels;
    @Autowired private ChannelConfig config;
    @Autowired private ChatConfig chat;
    @Autowired private AntiSpamService antiSpam;

    @AfterEach
    void disconnectPlayersAndRestoreDefault(ServerMock server) {
        for (var player : List.copyOf(server.getOnlinePlayers())) {
            ((PlayerMock) player).disconnect();
        }
        config.setDefaultChannel("local");
    }

    @Test
    void playersKeepTheConfiguredDefaultTheyWereAssignedOnJoin(ServerMock server) {
        var first = server.addPlayer();
        var second = server.addPlayer();
        config.setDefaultChannel("global");
        var third = server.addPlayer();
        assertThat(channels.getPlayerChannel(first.getUniqueId())).isEqualTo("local");
        assertThat(channels.getPlayerChannel(second.getUniqueId())).isEqualTo("local");
        assertThat(channels.getPlayerChannel(third.getUniqueId())).isEqualTo("global");
    }

    @Test
    void anUndefinedDefaultAssignsTheJoiningPlayerToGlobal(ServerMock server) {
        config.setDefaultChannel("lobby");
        var player = server.addPlayer();
        config.setDefaultChannel("local");
        assertThat(channels.getPlayerChannel(player.getUniqueId())).isEqualTo("global");
    }

    @Test
    void quitDropsOnlyTheDisconnectingPlayersAssignments(ServerMock server) {
        var first = server.addPlayer();
        var second = server.addPlayer();
        var third = server.addPlayer();
        config.setDefaultChannel("global");
        first.disconnect();
        second.disconnect();
        assertThat(channels.getPlayerChannel(first.getUniqueId())).isEqualTo("global");
        assertThat(channels.getPlayerChannel(second.getUniqueId())).isEqualTo("global");
        assertThat(channels.getPlayerChannel(third.getUniqueId())).isEqualTo("local");
    }

    @Test
    void recordedDuplicateHistorySurvivesQuitAndRejoin(ServerMock server) {
        var player = server.addPlayer();
        for (int count = 0; count < chat.getAntiSpamMaxDuplicate(); count++) {
            assertThat(antiSpam.checkSpam(player, "repeated text")).isNull();
            antiSpam.recordMessage(player.getUniqueId(), "repeated text");
        }
        assertThat(player.disconnect()).isTrue();
        assertThat(player.reconnect()).isTrue();
        assertThat(antiSpam.checkSpam(player, "repeated text")).isNotNull();
    }

    @Test
    void quitListenerHasNoAntiSpamCleanupDependency() {
        assertThat(Arrays.stream(PlayerChannelListener.class.getDeclaredFields()).map(Field::getType))
                .doesNotContain(AntiSpamService.class);
        assertThat(Arrays.stream(AntiSpamService.class.getDeclaredMethods()).map(Method::getName)).doesNotContain("cleanup");
    }
}
