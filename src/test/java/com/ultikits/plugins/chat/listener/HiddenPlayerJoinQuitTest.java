package com.ultikits.plugins.chat.listener;

import com.ultikits.plugins.chat.UltiChat;
import com.ultikits.plugins.chat.config.ChatConfig;
import com.ultikits.plugins.chat.text.LegacyConfigText;
import com.ultikits.ultitools.annotations.Autowired;
import com.ultikits.ultitools.testkit.UltiToolsTest;
import com.ultikits.ultitools.testkit.config.ConfigOverride;
import net.kyori.adventure.text.Component;
import org.bukkit.event.Event;
import org.bukkit.event.EventPriority;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockbukkit.mockbukkit.ServerMock;
import org.mockbukkit.mockbukkit.entity.PlayerMock;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

import static org.assertj.core.api.Assertions.assertThat;

/** Join and quit texts while another plugin hides players or clears the event message. */
@UltiToolsTest(value = UltiChat.class, config = {
        @ConfigOverride(module = UltiChat.class, entity = ChatConfig.class, key = "join-quit.join-message-format", value = "'Joined {player}'"),
        @ConfigOverride(module = UltiChat.class, entity = ChatConfig.class, key = "join-quit.quit-message-format", value = "'Left {player}'"),
        @ConfigOverride(module = UltiChat.class, entity = ChatConfig.class, key = "join-quit.first-join-message", value = "'First {player}'")
})
class HiddenPlayerJoinQuitTest {
    private static final Component VANILLA = Component.text("vanilla");
    private static final Component FIRST_JOIN = LegacyConfigText.text("First Joining");

    @Autowired private ChatConfig config;
    private final Listener vanish = new Listener() { };

    @BeforeEach
    void onlyTheTextUnderTest() {
        config.setJoinMessageEnabled(true);
        config.setWelcomeEnabled(false);
        config.setTitleEnabled(false);
    }

    @AfterEach
    void removeTheVanishListener() {
        HandlerList.unregisterAll(vanish);
    }

    @ParameterizedTest
    @EnumSource(value = EventPriority.class, names = "MONITOR", mode = EnumSource.Mode.EXCLUDE)
    void clearedJoinMessageStaysClearedAndSuppressesTheFirstJoinBroadcast(EventPriority priority, ServerMock server) {
        var watcher = server.addPlayer("Watcher");
        var joining = joining(server, false);
        on(server, PlayerJoinEvent.class, priority, event -> event.joinMessage(null));

        assertThat(join(server, joining).joinMessage()).isNull();
        assertThat(received(watcher)).isEmpty();
    }

    @ParameterizedTest
    @EnumSource(value = EventPriority.class, names = "MONITOR", mode = EnumSource.Mode.EXCLUDE)
    void clearedQuitMessageStaysCleared(EventPriority priority, ServerMock server) {
        var leaving = joining(server, true);
        on(server, PlayerQuitEvent.class, priority, event -> event.quitMessage(null));

        assertThat(quit(server, leaving).quitMessage()).isNull();
    }

    @Test
    void untouchedMessagesAreReplacedAndTheFirstJoinIsBroadcastBeforeTheEventEnds(ServerMock server) {
        var watcher = server.addPlayer("Watcher");
        var joining = joining(server, false);

        assertThat(join(server, joining).joinMessage()).isEqualTo(LegacyConfigText.text("Joined Joining"));
        // The server sends the join message after the event, so this broadcast still comes first.
        assertThat(received(watcher)).containsExactly(FIRST_JOIN);
        assertThat(quit(server, joining).quitMessage()).isEqualTo(LegacyConfigText.text("Left Joining"));
    }

    @Test
    void joinMessageSwitchedOffInUltiChatKeepsTheFirstJoinBroadcast(ServerMock server) {
        config.setJoinMessageEnabled(false);
        var watcher = server.addPlayer("Watcher");
        var joining = joining(server, false);

        assertThat(join(server, joining).joinMessage()).isEqualTo(VANILLA);
        assertThat(received(watcher)).containsExactly(FIRST_JOIN);
    }

    private PlayerMock joining(ServerMock server, boolean playedBefore) {
        var player = new PlayerMock(server, "Joining") {
            @Override
            public boolean hasPlayedBefore() {
                return playedBefore;
            }
        };
        server.addPlayer(player);
        server.getOnlinePlayers().forEach(HiddenPlayerJoinQuitTest::received);
        return player;
    }

    private <E extends Event> void on(ServerMock server, Class<E> type, EventPriority priority, Consumer<E> action) {
        var plugin = server.getPluginManager().getPlugin("UltiTools");
        server.getPluginManager().registerEvent(type, vanish, priority,
                (listener, event) -> action.accept(type.cast(event)), plugin);
    }

    private static PlayerJoinEvent join(ServerMock server, PlayerMock player) {
        var event = new PlayerJoinEvent(player, VANILLA);
        server.getPluginManager().callEvent(event);
        return event;
    }

    private static PlayerQuitEvent quit(ServerMock server, PlayerMock player) {
        var event = new PlayerQuitEvent(player, VANILLA, PlayerQuitEvent.QuitReason.DISCONNECTED);
        server.getPluginManager().callEvent(event);
        return event;
    }

    private static List<Component> received(PlayerMock player) {
        var messages = new ArrayList<Component>();
        for (Component next = player.nextComponentMessage(); next != null; next = player.nextComponentMessage()) {
            messages.add(next);
        }
        return messages;
    }
}
