package com.ultikits.plugins.chat;

import com.ultikits.plugins.chat.config.ChannelConfig;
import com.ultikits.plugins.chat.forwarding.SpokenChannelListener;
import com.ultikits.plugins.chat.forwarding.SpokenChannels;
import com.ultikits.plugins.chat.service.ChannelService;
import com.ultikits.plugins.chat.utils.ChatTestHelper;
import com.ultikits.plugins.chat.utils.DiscordSrvCopy;
import com.ultikits.plugins.chat.utils.InstalledDiscordSrv;
import com.ultikits.plugins.discordsrv.chat.DiscordSrvSubscriber;
import com.ultikits.ultitools.annotations.Autowired;
import com.ultikits.ultitools.testkit.UltiToolsTest;
import github.scarsz.discordsrv.DiscordSRV;
import github.scarsz.discordsrv.api.ListenerPriority;
import github.scarsz.discordsrv.api.Subscribe;
import github.scarsz.discordsrv.api.events.GameChatMessagePreProcessEvent;
import io.papermc.paper.chat.ChatRenderer;
import io.papermc.paper.event.player.AsyncChatEvent;
import net.kyori.adventure.chat.SignedMessage;
import net.kyori.adventure.text.Component;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.HandlerList;
import org.bukkit.event.player.AsyncPlayerChatEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.plugin.RegisteredListener;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockbukkit.mockbukkit.ServerMock;
import org.mockbukkit.mockbukkit.entity.PlayerMock;

import java.lang.ref.WeakReference;
import java.lang.reflect.Proxy;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Stream;

import static com.ultikits.plugins.chat.utils.InstalledDiscordSrv.forwards;
import static com.ultikits.plugins.chat.utils.InstalledDiscordSrv.subscribers;
import static org.assertj.core.api.Assertions.assertThat;

/** DiscordSRV absent, enabled later, stopped, replaced or too old; the module reloaded and unloaded. */
@SuppressWarnings("deprecation") // AsyncPlayerChatEvent is what DiscordSRV listens to by default
@ExtendWith(UltiChatWarningLog.class)
@UltiToolsTest(UltiChat.class)
class DiscordSrvLifecycleTest {
    @Autowired private UltiChat module;
    @Autowired private ChannelConfig config;
    @Autowired private ChannelService channels;
    @Autowired private SpokenChannels spokenChannels;
    private ServerMock server;
    private InstalledDiscordSrv discordSrv;
    private PlayerMock speaker;

    @BeforeEach
    void setUp(ServerMock server) {
        this.server = server;
        discordSrv = InstalledDiscordSrv.notYetEnabled(server);
        speaker = server.addPlayer("Speaker");
        channels.setPlayerChannel(speaker.getUniqueId(), "staff");
    }

    @AfterEach
    void tearDown() {
        config.setEnabled(true);
        speaker.disconnect();
        discordSrv.close();
        assertThat(subscribers()).isEmpty();
    }

    /** One listener on AsyncPlayerChatEvent is enough to change how Paper handles every message. */
    @Test
    void withoutDiscordSrvNoLegacyListenerIsRegistered() {
        assertThat(module.registerSelf()).isTrue();
        assertThat(AsyncPlayerChatEvent.getHandlerList().getRegisteredListeners()).isEmpty();
        assertThat(recorders()).isZero();
        assertThat(subscribers()).isEmpty();
    }

    @Test
    void discordSrvEnabledAfterTheModuleIsConnectedOnce() {
        discordSrv.enable();
        assertConnectedOnce();
        discordSrv.announceEnabledAgain();
        assertThat(server.dispatchCommand(server.getConsoleSender(), "uchat reload")).isTrue();
        assertThat(server.dispatchCommand(server.getConsoleSender(), "uchat reload")).isTrue();
        assertConnectedOnce();
    }

    @Test
    void unloadingTheModuleDisconnectsAndLoadingItFindsDiscordSrvAlreadyEnabled() throws Exception {
        discordSrv.enable();
        var unload = UltiChat.class.getDeclaredMethod("onUnregister");
        unload.setAccessible(true);
        unload.invoke(module);
        assertThat(recorders()).isZero();
        assertThat(subscribers()).isEmpty();
        unload.invoke(module);

        assertThat(module.registerSelf()).isTrue();
        assertConnectedOnce();
    }

    @Test
    void messagesStillQueuedWhileDiscordSrvStopsAreChecked() {
        discordSrv.enable();
        var queued = say();
        discordSrv.disable();
        assertThat(forwards(speaker, queued)).isFalse();

        server.getScheduler().performOneTick();
        assertThat(recorders()).isZero();
        assertThat(subscribers()).isEmpty();
    }

    @Test
    void discordSrvEnabledAgainIsConnectedOnce() {
        discordSrv.enable();
        discordSrv.disable();
        discordSrv.enable();
        server.getScheduler().performOneTick();
        assertConnectedOnce();

        discordSrv.disable();
        server.getScheduler().performOneTick();
        discordSrv.enable();
        assertConnectedOnce();
    }

    /** A module loaded while players are online starts without their channels. */
    @Test
    void playersOnlineWhenTheModuleConnectsAreForwardedOneSecondLater() {
        channels.removePlayer(speaker.getUniqueId());
        discordSrv.enable();
        assertThat(forwards(speaker, say())).isFalse();
        server.getScheduler().performTicks(21);
        assertThat(forwards(speaker, say())).isTrue();
    }

    /** A reloaded DiscordSRV is a second set of classes; the subscription has to follow it. */
    @Test
    void aReplacedDiscordSrvIsConnectedToo() throws Exception {
        discordSrv.enable();
        try (var replacement = DiscordSrvCopy.current(); var next = DiscordSrvCopy.current()) {
            discordSrv.replaceWith(replacement);
            server.getScheduler().performOneTick();
            assertThat(subscribers()).isEmpty();
            assertConnectedOnce(replacement);

            discordSrv.replaceWith(next);
            server.getScheduler().performOneTick();
            assertThat(replacement.subscribers()).isEmpty();
            assertConnectedOnce(next);
        }
    }

    @Test
    void aDiscordSrvThatNamesNoChatEventForwardsNoPlayerChat(UltiChatWarningLog logs) throws Exception {
        discordSrv.enable();
        int start = logs.size();
        try (var old = DiscordSrvCopy.withoutTriggeringEvents()) {
            discordSrv.replaceWith(old);
            assertThat(logs.since(start)).singleElement().asString().contains("DiscordSRV 1.25.1", "1.26.0");
            channels.setPlayerChannel(speaker.getUniqueId(), "global");
            server.getScheduler().performTicks(21);
            assertThat(old.forwards(speaker, say())).isFalse();
            config.setEnabled(false);
            assertThat(old.forwards(speaker, say())).isTrue();
        }
    }

    @Test
    void aDiscordSrvWithoutTheApiIsReportedAndLeavesChatAlone(UltiChatWarningLog logs) throws Exception {
        discordSrv.enable();
        int start = logs.size();
        try (var other = DiscordSrvCopy.withoutTheApi()) {
            discordSrv.replaceWith(other);
            assertThat(logs.since(start)).singleElement().asString().contains("DiscordSRV 2.0.0", "ClassNotFoundException");
            assertThat(recorders()).isZero();
        }
    }

    @Test
    void anotherSubscriberCannotLetARefusedMessageThrough() {
        discordSrv.enable();
        var addon = new Addon();
        DiscordSRV.api.subscribe(addon);
        try {
            assertThat(forwards(speaker, say())).isFalse();
            assertThat(addon.sawItCancelled).isTrue();
        } finally {
            DiscordSRV.api.unsubscribe(addon);
        }
    }

    public static final class Addon {
        private volatile boolean sawItCancelled;

        @Subscribe(priority = ListenerPriority.HIGHEST)
        public void allow(GameChatMessagePreProcessEvent event) {
            sawItCancelled = event.isCancelled();
            event.setCancelled(false);
        }
    }

    @Test
    void aFailedCheckRefusesTheMessage() {
        var failing = new DiscordSrvSubscriber(trigger -> {
            throw new IllegalStateException("deliberate");
        });
        try {
            var event = new GameChatMessagePreProcessEvent("global", null, speaker, null);
            assertThat(DiscordSRV.api.callEvent(event).isCancelled()).isTrue();
        } finally {
            failing.run();
        }
    }

    @Test
    void nothingIsKeptOfPastMessagesAndPlayers() throws Exception {
        discordSrv.enable();
        var recorder = Arrays.stream(PlayerQuitEvent.getHandlerList().getRegisteredListeners())
                .map(RegisteredListener::getListener).filter(SpokenChannelListener.class::isInstance)
                .map(SpokenChannelListener.class::cast).findFirst().orElseThrow();
        List<WeakReference<?>> past = passThrough(recorder);
        for (int round = 0; round < 50 && past.stream().anyMatch(entry -> entry.get() != null); round++) {
            System.gc();
            Thread.sleep(10);
        }
        assertThat(past).allSatisfy(entry -> assertThat((Object) entry.get()).isNull());
        assertThat((Map<?, ?>) ChatTestHelper.getField(spokenChannels, "messages")).isEmpty();

        channels.setPlayerChannel(speaker.getUniqueId(), "global");
        server.getScheduler().performTicks(21);
        assertThat((Map<?, ?>) ChatTestHelper.getField(spokenChannels, "heldSince")).isEmpty();
    }

    /** Straight to the listener: the mock server itself keeps every event it was asked to call, and Mockito its last mock. */
    private static List<WeakReference<?>> passThrough(SpokenChannelListener recorder) {
        var id = UUID.randomUUID();
        var player = (Player) Proxy.newProxyInstance(Player.class.getClassLoader(), new Class<?>[]{Player.class},
                (proxy, method, arguments) -> switch (method.getName()) {
                    case "getUniqueId" -> id;
                    case "hashCode" -> id.hashCode();
                    case "equals" -> proxy == arguments[0];
                    default -> throw new UnsupportedOperationException(method.toString());
                });
        var legacy = new AsyncPlayerChatEvent(false, player, "hello", new HashSet<>());
        var line = Component.text("hello");
        var modern = new AsyncChatEvent(false, player, new HashSet<>(), ChatRenderer.defaultRenderer(), line, line,
                SignedMessage.system("hello", line));
        recorder.onLegacyChat(legacy);
        recorder.onChat(modern);
        recorder.onChatHandled(modern);
        recorder.onQuit(new PlayerQuitEvent(player, Component.empty(), PlayerQuitEvent.QuitReason.DISCONNECTED));
        return List.of(new WeakReference<>(legacy), new WeakReference<>(modern), new WeakReference<>(player));
    }

    private void assertConnectedOnce() {
        assertThat(subscribers()).hasSize(1);
        assertThat(recorders()).isEqualTo(4);
        assertThat(forwards(speaker, say())).isFalse();
    }

    private void assertConnectedOnce(DiscordSrvCopy copy) throws Exception {
        assertThat(copy.subscribers()).hasSize(1);
        assertThat(recorders()).isEqualTo(4);
        assertThat(copy.forwards(speaker, say())).isFalse();
        channels.setPlayerChannel(speaker.getUniqueId(), "global");
        server.getScheduler().performTicks(21);
        assertThat(copy.forwards(speaker, say())).isTrue();
        channels.setPlayerChannel(speaker.getUniqueId(), "staff");
    }

    private Event say() {
        var event = new AsyncPlayerChatEvent(false, speaker, "hello", new HashSet<>());
        server.getPluginManager().callEvent(event);
        return event;
    }

    private static long recorders() {
        return Stream.of(AsyncPlayerChatEvent.getHandlerList(), AsyncChatEvent.getHandlerList(),
                        PlayerQuitEvent.getHandlerList())
                .map(HandlerList::getRegisteredListeners).flatMap(Arrays::stream)
                .filter(entry -> entry.getListener() instanceof SpokenChannelListener).count();
    }
}
