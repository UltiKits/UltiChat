package com.ultikits.plugins.chat.listener;

import com.ultikits.plugins.chat.UltiChat;
import com.ultikits.plugins.chat.config.ChatConfig;
import com.ultikits.plugins.chat.text.LegacyConfigText;
import com.ultikits.ultitools.annotations.Autowired;
import com.ultikits.ultitools.testkit.UltiToolsTest;
import com.ultikits.ultitools.testkit.config.ConfigOverride;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.title.Title;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.ServerMock;
import org.mockbukkit.mockbukkit.entity.PlayerMock;

import static org.assertj.core.api.Assertions.assertThat;

@UltiToolsTest(value = UltiChat.class, config = {
        @ConfigOverride(module = UltiChat.class, entity = ChatConfig.class, key = "join-quit.join-message-format", value = "'&aJoined {player}'"),
        @ConfigOverride(module = UltiChat.class, entity = ChatConfig.class, key = "join-quit.quit-message-format", value = "'&cLeft %player_name%'"),
        @ConfigOverride(module = UltiChat.class, entity = ChatConfig.class, key = "join-quit.welcome-lines", value = "['&bHi {displayname}', '&7Online: %online_players%/%max_players%']"),
        @ConfigOverride(module = UltiChat.class, entity = ChatConfig.class, key = "join-quit.first-join-message", value = "'&eFirst join: {player}'"),
        @ConfigOverride(module = UltiChat.class, entity = ChatConfig.class, key = "join-quit.title.enabled", value = "true"),
        @ConfigOverride(module = UltiChat.class, entity = ChatConfig.class, key = "join-quit.title.main", value = "'&6Hello {player}'"),
        @ConfigOverride(module = UltiChat.class, entity = ChatConfig.class, key = "join-quit.title.sub", value = "'&bEnjoy your stay'")
})
class JoinQuitListenerTest {
    @Autowired private ChatConfig config;

    @Test
    void customJoinQuitAndWelcomeUseLegacyColorsAndResolvePlaceholdersOnce(ServerMock server) {
        var player = new TitleReceiver(server);
        server.addPlayer(player);
        player.displayName(Component.text("{player} %player_name%"));
        drain(player);
        var event = new PlayerJoinEvent(player, Component.text("vanilla"));
        server.getPluginManager().callEvent(event);
        assertThat(event.joinMessage()).isEqualTo(LegacyConfigText.text("&aJoined Tester"));
        assertThat(player.nextComponentMessage()).isEqualTo(LegacyConfigText.text("&bHi {player} %player_name%"));
        assertThat(player.nextComponentMessage()).isEqualTo(LegacyConfigText.text(
                "&7Online: " + server.getOnlinePlayers().size() + "/" + server.getMaxPlayers()));
        assertThat(player.lastTitle.title()).isEqualTo(LegacyConfigText.text("&6Hello Tester"));
        assertThat(player.lastTitle.subtitle()).isEqualTo(LegacyConfigText.text("&bEnjoy your stay"));

        var quit = new PlayerQuitEvent(player, Component.text("vanilla"), PlayerQuitEvent.QuitReason.DISCONNECTED);
        server.getPluginManager().callEvent(quit);
        assertThat(quit.quitMessage()).isEqualTo(LegacyConfigText.text("&cLeft Tester"));
    }

    @Test
    void disabledFeaturesDoNotReplaceVanillaAndReturningPlayerDoesNotBroadcast(ServerMock server) {
        var player = new TitleReceiver(server);
        server.addPlayer(player);
        drain(player);
        player.lastTitle = null;
        config.setJoinMessageEnabled(false);
        config.setQuitMessageEnabled(false);
        config.setWelcomeEnabled(false);
        config.setTitleEnabled(false);
        player.returning = true;
        var vanilla = Component.text("vanilla");
        var join = new PlayerJoinEvent(player, vanilla);
        var quit = new PlayerQuitEvent(player, vanilla, PlayerQuitEvent.QuitReason.DISCONNECTED);
        server.getPluginManager().callEvent(join);
        server.getPluginManager().callEvent(quit);
        assertThat(join.joinMessage()).isEqualTo(vanilla);
        assertThat(quit.quitMessage()).isEqualTo(vanilla);
        assertThat(player.nextComponentMessage()).isNull();
        assertThat(player.lastTitle).isNull();
        player.returning = false;
        server.getPluginManager().callEvent(join);
        assertThat(player.nextComponentMessage()).isEqualTo(LegacyConfigText.text("&eFirst join: Tester"));
        config.setJoinMessageEnabled(true);
        config.setQuitMessageEnabled(true);
        config.setWelcomeEnabled(true);
        config.setTitleEnabled(true);
    }

    private static void drain(PlayerMock player) {
        while (player.nextComponentMessage() != null) {
            continue;
        }
    }

    private static final class TitleReceiver extends PlayerMock {
        private Title lastTitle;
        private boolean returning;

        private TitleReceiver(ServerMock server) {
            super(server, "Tester");
        }

        @Override
        public void showTitle(Title title) {
            lastTitle = title;
        }

        @Override
        public boolean hasPlayedBefore() {
            return returning;
        }
    }
}
