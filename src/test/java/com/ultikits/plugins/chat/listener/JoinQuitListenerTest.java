package com.ultikits.plugins.chat.listener;

import com.ultikits.plugins.chat.UltiChat;
import com.ultikits.plugins.chat.config.ChatConfig;
import com.ultikits.plugins.chat.text.LegacyConfigText;
import com.ultikits.ultitools.annotations.Autowired;
import com.ultikits.ultitools.testkit.UltiToolsTest;
import com.ultikits.ultitools.testkit.config.ConfigOverride;
import com.ultikits.ultitools.testkit.text.MessageAssertions;
import com.ultikits.ultitools.text.Arg;
import com.ultikits.ultitools.text.Messages;
import me.clip.placeholderapi.PlaceholderAPI;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.title.Title;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestMethodOrder;
import org.mockbukkit.mockbukkit.MockBukkit;
import org.mockbukkit.mockbukkit.ServerMock;
import org.mockbukkit.mockbukkit.entity.PlayerMock;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mockStatic;

@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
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
    @Autowired private Messages messages;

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

    @Test
    @Order(Integer.MAX_VALUE)
    void fillsModuleTokensBeforePlaceholderApiAndKeepsNicknamesLiteral(ServerMock server) {
        var player = new TitleReceiver(server);
        server.addPlayer(player);
        player.setLocale(Locale.ENGLISH);
        player.displayName(Component.text("Nick %x%"));
        drain(player);
        player.returning = true;
        player.lastTitle = null;
        String population = server.getOnlinePlayers().size() + "/" + server.getMaxPlayers();
        var inputs = new ArrayList<String>();
        MockBukkit.createMockPlugin("PlaceholderAPI");
        try (var placeholders = mockStatic(PlaceholderAPI.class)) {
            placeholders.when(() -> PlaceholderAPI.setPlaceholders(eq(player), anyString()))
                    .thenAnswer(call -> {
                        String text = call.getArgument(1);
                        inputs.add(text);
                        return text.replace("%x%", "expanded");
                    });
            config.setTitleEnabled(false);
            config.setJoinMessageFormat("%online_players%/%max_players% online: %x%");
            config.setWelcomeLines(List.of("&7Counts: %online_players%/%max_players% %x% {player}",
                    "{displayname} has %x%"));
            var join = new PlayerJoinEvent(player, Component.text("vanilla"));
            server.getPluginManager().callEvent(join);

            assertThat(join.joinMessage()).isEqualTo(Component.text(population + " online: expanded"));
            assertThat(player.nextComponentMessage()).isEqualTo(LegacyConfigText.text(
                    "&7Counts: " + population + " expanded Tester"));
            assertThat(player.nextComponentMessage()).isEqualTo(Component.text("Nick %x% has expanded"));
            assertThat(inputs.size()).as("PlaceholderAPI runs once per custom line").isEqualTo(3);
            assertThat(inputs).allSatisfy(text -> assertThat(text)
                    .doesNotContain("%online_players%", "%max_players%", "{player}", "Nick"));
            assertThat(inputs.get(1)).isEqualTo("&7Counts: " + population + " %x% Tester");

            config.setWelcomeLines(new ChatConfig().getWelcomeLines());
            server.getPluginManager().callEvent(join);
            var replies = new MessageAssertions(messages);
            replies.assertMessage(player, messages.key("chat.defaults.welcome.divider"));
            replies.assertMessage(player, messages.key("chat.defaults.welcome.greeting"), Arg.string("player", "Tester"));
            replies.assertMessage(player, messages.key("chat.defaults.welcome.population"),
                    Arg.string("online", String.valueOf(server.getOnlinePlayers().size())),
                    Arg.string("maximum", String.valueOf(server.getMaxPlayers())));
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
