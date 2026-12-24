package com.ultikits.plugins.chat.listener;

import com.ultikits.plugins.chat.UltiChat;
import com.ultikits.plugins.chat.config.ChatConfig;
import com.ultikits.plugins.chat.text.LegacyConfigText;
import com.ultikits.ultitools.annotations.Autowired;
import com.ultikits.ultitools.testkit.UltiToolsTest;
import com.ultikits.ultitools.testkit.config.ConfigOverride;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import net.kyori.adventure.title.Title;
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
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.mockbukkit.mockbukkit.ServerMock;
import org.mockbukkit.mockbukkit.entity.PlayerMock;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

/** Join and quit texts while another plugin hides players or clears the event message. */
@UltiToolsTest(value = UltiChat.class, config = {
        @ConfigOverride(module = UltiChat.class, entity = ChatConfig.class, key = "join-quit.join-message-format", value = "'Joined {player}'"),
        @ConfigOverride(module = UltiChat.class, entity = ChatConfig.class, key = "join-quit.quit-message-format", value = "'Left {player}'"),
        @ConfigOverride(module = UltiChat.class, entity = ChatConfig.class, key = "join-quit.first-join-message", value = "'First {player}'")
})
class HiddenPlayerJoinQuitTest {
    private static final PlainTextComponentSerializer PLAIN = PlainTextComponentSerializer.plainText();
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

    /** What Paper does not send besides {@code null}: the empty component, however a plugin sets it. */
    static Stream<Arguments> emptyTexts() {
        return Stream.of(EventPriority.LOWEST, EventPriority.NORMAL, EventPriority.HIGHEST)
                .flatMap(priority -> Stream.of(false, true).map(legacy -> Arguments.of(priority, legacy)));
    }

    @ParameterizedTest
    @MethodSource("emptyTexts")
    void emptiedJoinMessageCountsAsCleared(EventPriority priority, boolean legacy, ServerMock server) {
        var watcher = server.addPlayer("Watcher");
        var joining = joining(server, false);
        on(server, PlayerJoinEvent.class, priority, event -> emptyJoin(event, legacy));

        assertThat(join(server, joining).joinMessage()).isEqualTo(Component.empty());
        assertThat(received(watcher)).isEmpty();
    }

    @ParameterizedTest
    @MethodSource("emptyTexts")
    void emptiedQuitMessageCountsAsCleared(EventPriority priority, boolean legacy, ServerMock server) {
        var leaving = joining(server, true);
        on(server, PlayerQuitEvent.class, priority, event -> emptyQuit(event, legacy));

        assertThat(quit(server, leaving).quitMessage()).isEqualTo(Component.empty());
    }

    @Test
    void anEmptyJoinFormatInUltiChatKeepsTheFirstJoinBroadcast(ServerMock server) {
        String format = config.getJoinMessageFormat();
        config.setJoinMessageFormat("");
        try {
            var watcher = server.addPlayer("Watcher");
            var joining = joining(server, false);
            assertThat(join(server, joining).joinMessage()).isEqualTo(Component.empty());
            assertThat(received(watcher)).containsExactly(FIRST_JOIN);

            on(server, PlayerJoinEvent.class, EventPriority.HIGHEST, event -> event.joinMessage(null));
            join(server, joining);
            assertThat(received(watcher)).as("set to null by another plugin afterwards").isEmpty();
            HandlerList.unregisterAll(vanish);

            on(server, PlayerJoinEvent.class, EventPriority.NORMAL, event -> event.joinMessage(Component.empty()));
            join(server, joining);
            assertThat(received(watcher)).as("emptied by another plugin first").isEmpty();
        } finally {
            config.setJoinMessageFormat(format);
        }
    }

    @Test
    void aBlankButNotEmptyMessageIsReplacedAsBefore(ServerMock server) {
        var watcher = server.addPlayer("Watcher");
        var joining = joining(server, false);
        on(server, PlayerJoinEvent.class, EventPriority.NORMAL, event -> event.joinMessage(Component.text(" ")));
        on(server, PlayerQuitEvent.class, EventPriority.NORMAL, event -> event.quitMessage(Component.text(" ")));

        assertThat(join(server, joining).joinMessage()).isEqualTo(LegacyConfigText.text("Joined Joining"));
        assertThat(received(watcher)).containsExactly(FIRST_JOIN);
        assertThat(quit(server, joining).quitMessage()).isEqualTo(LegacyConfigText.text("Left Joining"));
    }

    @SuppressWarnings("deprecation")
    private static void emptyJoin(PlayerJoinEvent event, boolean legacy) {
        if (legacy) {
            event.setJoinMessage("");
        } else {
            event.joinMessage(Component.empty());
        }
    }

    @SuppressWarnings("deprecation")
    private static void emptyQuit(PlayerQuitEvent event, boolean legacy) {
        if (legacy) {
            event.setQuitMessage("");
        } else {
            event.quitMessage(Component.empty());
        }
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

    @ParameterizedTest
    @EnumSource(value = EventPriority.class, names = "MONITOR", mode = EnumSource.Mode.EXCLUDE)
    void everyWelcomeTextCountsOnlyThePlayersTheJoiningPlayerSees(EventPriority hiddenAt, ServerMock server) {
        welcomeCounting();
        server.addPlayer("Watcher");
        var hidden = server.addPlayer("Hidden");
        var joining = joining(server, true);
        int online = server.getOnlinePlayers().size();
        on(server, PlayerJoinEvent.class, hiddenAt, event -> event.getPlayer()
                .hidePlayer(server.getPluginManager().getPlugin("UltiTools"), hidden));

        join(server, joining);
        assertThat(received(joining)).containsExactly(
                Component.text("first Joining"), Component.text("online " + (online - 1)));
        assertThat(joining.title).isEqualTo("title " + (online - 1));
        assertThat(joining.subtitle).isEqualTo("subtitle " + (online - 1));

        config.setWelcomeLines(new ChatConfig().getWelcomeLines());
        joining.setLocale(Locale.ENGLISH);
        join(server, joining);
        var builtIn = received(joining).stream().map(PLAIN::serialize).toList();
        assertThat(builtIn).hasSize(4);
        assertThat(builtIn.get(1)).isEqualTo("Welcome, Joining!");
        assertThat(builtIn.get(2)).isEqualTo("Online: " + (online - 1) + "/" + server.getMaxPlayers());
        assertThat(builtIn.get(3)).isEqualTo(builtIn.get(0));
    }

    @Test
    void aJoiningPlayerWhoSeesTheHiddenPlayerCountsThem(ServerMock server) {
        welcomeCounting();
        var hidden = server.addPlayer("Hidden");
        var other = server.addPlayer("Watcher");
        var joining = joining(server, true);
        other.hidePlayer(server.getPluginManager().getPlugin("UltiTools"), hidden);

        join(server, joining);
        assertThat(received(joining)).contains(Component.text("online " + server.getOnlinePlayers().size()));
    }

    @Test
    void aPlayerWhoSeesNobodyElseCountsAsOne(ServerMock server) {
        welcomeCounting();
        server.addPlayer("Hidden");
        var joining = joining(server, true);
        on(server, PlayerJoinEvent.class, EventPriority.HIGHEST, event -> server.getOnlinePlayers().stream()
                .filter(online -> online != joining)
                .forEach(online -> joining.hidePlayer(server.getPluginManager().getPlugin("UltiTools"), online)));

        join(server, joining);
        assertThat(received(joining)).contains(Component.text("online 1"));
        assertThat(joining.title).isEqualTo("title 1");
    }

    @Test
    void welcomeLinesComeBeforeTheFirstJoinBroadcast(ServerMock server) {
        welcomeCounting();
        var joining = joining(server, false);

        join(server, joining);
        assertThat(received(joining)).containsExactly(Component.text("first Joining"),
                Component.text("online " + server.getOnlinePlayers().size()), FIRST_JOIN);
    }

    @Test
    void textsEveryPlayerReceivesStillCountEveryoneOnline(ServerMock server) {
        String joinFormat = config.getJoinMessageFormat();
        String quitFormat = config.getQuitMessageFormat();
        String firstJoin = config.getFirstJoinMessage();
        config.setJoinMessageFormat("join %online_players%");
        config.setQuitMessageFormat("quit %online_players%");
        config.setFirstJoinMessage("first %online_players%");
        try {
            var watcher = server.addPlayer("Watcher");
            var hidden = server.addPlayer("Hidden");
            var joining = joining(server, false);
            joining.hidePlayer(server.getPluginManager().getPlugin("UltiTools"), hidden);
            assertThat(joining.canSee(hidden)).isFalse();

            var texts = new ArrayList<Component>();
            texts.add(join(server, joining).joinMessage());
            texts.addAll(received(watcher));
            texts.add(quit(server, joining).quitMessage());
            int online = server.getOnlinePlayers().size();
            assertThat(texts).containsExactly(Component.text("join " + online),
                    Component.text("first " + online), Component.text("quit " + online));
        } finally {
            config.setJoinMessageFormat(joinFormat);
            config.setQuitMessageFormat(quitFormat);
            config.setFirstJoinMessage(firstJoin);
        }
    }

    private void welcomeCounting() {
        config.setWelcomeEnabled(true);
        config.setTitleEnabled(true);
        config.setWelcomeLines(List.of("first {player}", "online %online_players%"));
        config.setTitleMain("title %online_players%");
        config.setTitleSub("subtitle %online_players%");
    }

    private JoiningPlayer joining(ServerMock server, boolean playedBefore) {
        var player = new JoiningPlayer(server, playedBefore);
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

    private static final class JoiningPlayer extends PlayerMock {
        private final boolean playedBefore;
        private String title;
        private String subtitle;

        private JoiningPlayer(ServerMock server, boolean playedBefore) {
            super(server, "Joining");
            this.playedBefore = playedBefore;
        }

        @Override
        public boolean hasPlayedBefore() {
            return playedBefore;
        }

        @Override
        public void showTitle(Title shown) {
            title = PLAIN.serialize(shown.title());
            subtitle = PLAIN.serialize(shown.subtitle());
        }
    }
}
