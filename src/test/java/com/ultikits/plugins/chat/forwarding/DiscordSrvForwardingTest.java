package com.ultikits.plugins.chat.forwarding;

import com.ultikits.plugins.chat.UltiChat;
import com.ultikits.plugins.chat.config.ChannelConfig;
import com.ultikits.plugins.chat.config.ChatConfig;
import com.ultikits.plugins.chat.service.ChannelService;
import com.ultikits.plugins.chat.utils.InstalledDiscordSrv;
import com.ultikits.ultitools.annotations.Autowired;
import com.ultikits.ultitools.testkit.UltiToolsTest;
import com.ultikits.ultitools.testkit.config.ConfigOverride;
import io.papermc.paper.chat.ChatRenderer;
import io.papermc.paper.event.player.AsyncChatEvent;
import net.kyori.adventure.audience.Audience;
import net.kyori.adventure.chat.SignedMessage;
import net.kyori.adventure.text.Component;
import org.bukkit.entity.Player;
import org.bukkit.event.Cancellable;
import org.bukkit.event.Event;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.AsyncPlayerChatEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockbukkit.mockbukkit.ServerMock;
import org.mockbukkit.mockbukkit.entity.PlayerMock;

import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

import static com.ultikits.plugins.chat.utils.InstalledDiscordSrv.forwards;
import static org.assertj.core.api.Assertions.assertThat;

/** Which chat messages DiscordSRV may send on, through its real API and for both events it can listen to. */
@SuppressWarnings("deprecation") // AsyncPlayerChatEvent is what DiscordSRV listens to by default
@UltiToolsTest(value = UltiChat.class, config = {
        @ConfigOverride(module = UltiChat.class, entity = ChatConfig.class, key = "anti-spam.enabled", value = "false")
})
class DiscordSrvForwardingTest {
    /** DiscordSRV's UseModernPaperChatEvent, off and on. */
    enum Path { LEGACY, MODERN }

    /** The two events Paper calls for one message, the older one first, on one thread. */
    private record Said(AsyncPlayerChatEvent legacy, AsyncChatEvent modern) {
        Event trigger(Path path) {
            return path == Path.LEGACY ? legacy : modern;
        }
    }

    @Autowired private ChannelConfig config;
    @Autowired private ChannelService channels;
    private ServerMock server;
    private Map<String, Map<String, Object>> originalChannels;
    private InstalledDiscordSrv discordSrv;
    private PlayerMock speaker;

    @BeforeEach
    void installDiscordSrv(ServerMock server) {
        this.server = server;
        originalChannels = config.getChannels();
        discordSrv = InstalledDiscordSrv.enabled(server);
        speaker = server.addPlayer("Speaker");
        speaker.setOp(true);
    }

    @AfterEach
    void restore() {
        config.setEnabled(true);
        config.setChannels(originalChannels);
        for (Player online : Set.copyOf(server.getOnlinePlayers())) {
            ((PlayerMock) online).disconnect();
        }
        discordSrv.close();
    }

    @ParameterizedTest
    @EnumSource(Path.class)
    void aChannelWithAPermissionIsNotForwardedWhoeverSpeaks(Path path) {
        channels.setPlayerChannel(speaker.getUniqueId(), "staff");
        assertThat(speaker.hasPermission("ultichat.channel.staff")).isTrue();
        assertThat(forwards(speaker, say("allowed speaker").trigger(path))).isFalse();

        var other = server.addPlayer("Other");
        channels.setPlayerChannel(other.getUniqueId(), "staff");
        assertThat(other.hasPermission("ultichat.channel.staff")).isFalse();
        assertThat(forwards(other, say(other, "refused speaker").trigger(path))).isFalse();
    }

    @ParameterizedTest
    @EnumSource(Path.class)
    void aChannelWithoutAPermissionIsForwarded(Path path) {
        define("unset", null);
        for (String open : Set.of("global", "local", "unset")) {
            channels.setPlayerChannel(speaker.getUniqueId(), open);
            assertThat(forwards(speaker, say("hello").trigger(path))).as(open).isTrue();
        }
    }

    @ParameterizedTest
    @EnumSource(Path.class)
    void everythingIsForwardedWhileChannelsAreOff(Path path) {
        channels.setPlayerChannel(speaker.getUniqueId(), "staff");
        config.setEnabled(false);
        assertThat(forwards(speaker, say("hello").trigger(path))).isTrue();
        assertThat(forwards(speaker, null)).as("no event to look at").isTrue();
    }

    @ParameterizedTest
    @EnumSource(Path.class)
    void aChannelThatIsNoLongerDefinedIsNotForwarded(Path path) {
        channels.setPlayerChannel(speaker.getUniqueId(), "removed");
        assertThat(forwards(speaker, say("hello").trigger(path))).isFalse();
    }

    @Test
    void chatWhoseChannelIsUnknownIsNotForwarded() {
        assertThat(forwards(speaker, null)).as("DiscordSRV names no event").isFalse();
        assertThat(forwards(speaker, new AsyncPlayerChatEvent(false, speaker, "never dispatched", new HashSet<>()))).isFalse();
        assertThat(forwards(speaker, modernEvent(speaker, "never dispatched"))).isFalse();
    }

    @Test
    void anotherPluginsOwnChatIsLeftAlone() {
        channels.setPlayerChannel(speaker.getUniqueId(), "staff");
        assertThat(forwards(speaker, new PlayerQuitEvent(speaker, Component.empty(), PlayerQuitEvent.QuitReason.DISCONNECTED))).isTrue();
    }

    @ParameterizedTest
    @EnumSource(Path.class)
    void switchingRightAfterSpeakingChangesNothing(Path path) {
        channels.setPlayerChannel(speaker.getUniqueId(), "staff");
        var private1 = say("private");
        channels.setPlayerChannel(speaker.getUniqueId(), "global");
        var public1 = say("public");
        channels.setPlayerChannel(speaker.getUniqueId(), "staff");

        // DiscordSRV gets round to both only now, in either order.
        assertThat(forwards(speaker, public1.trigger(path))).isTrue();
        assertThat(forwards(speaker, private1.trigger(path))).isFalse();
    }

    @Test
    void discordSrvMayBeFasterThanTheRestOfTheChatEvent() {
        channels.setPlayerChannel(speaker.getUniqueId(), "staff");
        var legacy = legacyEvent(speaker, "private");
        server.getPluginManager().callEvent(legacy);
        assertThat(forwards(speaker, legacy)).as("before Paper calls AsyncChatEvent").isFalse();
        server.getPluginManager().callEvent(modernEvent(speaker, "private"));
        assertThat(forwards(speaker, legacy)).as("after it").isFalse();
    }

    /** A switch between Paper's two events must not send a message one way in the game and another way to Discord. */
    @Test
    void theGameUsesTheChannelTheForwardingDecisionUsed() {
        var staff = server.addPlayer("Staff");
        staff.setOp(true);
        channels.setPlayerChannel(staff.getUniqueId(), "staff");
        channels.setPlayerChannel(speaker.getUniqueId(), "staff");
        var global = server.addPlayer("Global");

        server.getPluginManager().callEvent(legacyEvent(speaker, "private"));
        channels.setPlayerChannel(speaker.getUniqueId(), "global");
        var modern = modernEvent(speaker, "private", staff, global);
        server.getPluginManager().callEvent(modern);
        assertThat(modern.viewers()).containsExactly(staff);

        // The next message is a new one, with the channel the player is in by now.
        var next = modernEvent(speaker, "public", staff, global);
        server.getPluginManager().callEvent(next);
        assertThat(next.viewers()).containsExactly(global);
    }

    @ParameterizedTest
    @EnumSource(Path.class)
    void quittingRightAfterSpeakingChangesNothing(Path path) {
        var open = say("public");
        channels.setPlayerChannel(speaker.getUniqueId(), "staff");
        var restricted = say("private");
        speaker.disconnect();
        assertThat(forwards(speaker, open.trigger(path))).isTrue();
        assertThat(forwards(speaker, restricted.trigger(path))).isFalse();
    }

    /** A second message can still wait behind the first one when its sender leaves. */
    @ParameterizedTest
    @EnumSource(Path.class)
    void aMessageHandledAfterItsSenderLeftKeepsTheirLastChannel(Path path) {
        var other = server.addPlayer("Other");
        channels.setPlayerChannel(speaker.getUniqueId(), "staff");
        speaker.disconnect();
        other.disconnect();
        assertThat(forwards(speaker, say("private").trigger(path))).isFalse();
        assertThat(forwards(other, say(other, "public").trigger(path))).isTrue();
    }

    @ParameterizedTest
    @EnumSource(Path.class)
    void aReloadAfterTheMessageDoesNotChangeItsDecision(Path path) {
        channels.setPlayerChannel(speaker.getUniqueId(), "staff");
        var restricted = say("private");
        channels.setPlayerChannel(speaker.getUniqueId(), "global");
        var open = say("public");

        define("staff", "");
        define("global", "test.global");
        assertThat(forwards(speaker, restricted.trigger(path))).isFalse();
        assertThat(forwards(speaker, open.trigger(path))).isTrue();
        config.setEnabled(false);
        assertThat(forwards(speaker, restricted.trigger(path))).isFalse();
    }

    /** With RespectChatPlugins: false DiscordSRV also sends on what another plugin cancelled. */
    @ParameterizedTest
    @EnumSource(Path.class)
    void aCancelledMessageFollowsTheSameRule(Path path) {
        var refuseAll = new Listener() { };
        server.getPluginManager().registerEvent(path == Path.LEGACY ? AsyncPlayerChatEvent.class : AsyncChatEvent.class,
                refuseAll, EventPriority.LOWEST, (listener, event) -> ((Cancellable) event).setCancelled(true),
                server.getPluginManager().getPlugin("UltiTools"));
        try {
            assertThat(forwards(speaker, say("public").trigger(path))).isTrue();
            channels.setPlayerChannel(speaker.getUniqueId(), "staff");
            assertThat(forwards(speaker, say("private").trigger(path))).isFalse();
        } finally {
            org.bukkit.event.HandlerList.unregisterAll(refuseAll);
        }
    }

    private void define(String name, String permission) {
        Map<String, Map<String, Object>> layout = new LinkedHashMap<>(config.getChannels());
        Map<String, Object> definition = new HashMap<>();
        if (permission != null) {
            definition.put("permission", permission);
        }
        layout.put(name, definition);
        config.setChannels(layout);
    }

    private Said say(String line) {
        return say(speaker, line);
    }

    private Said say(Player player, String line) {
        var legacy = legacyEvent(player, line);
        server.getPluginManager().callEvent(legacy);
        var modern = modernEvent(player, line);
        modern.setCancelled(legacy.isCancelled());
        server.getPluginManager().callEvent(modern);
        return new Said(legacy, modern);
    }

    private static AsyncPlayerChatEvent legacyEvent(Player player, String line) {
        return new AsyncPlayerChatEvent(false, player, line, new HashSet<>());
    }

    private static AsyncChatEvent modernEvent(Player player, String line, Audience... viewers) {
        var message = Component.text(line);
        return new AsyncChatEvent(false, player, new HashSet<>(Set.of(viewers)), ChatRenderer.defaultRenderer(),
                message, message, SignedMessage.system(line, message));
    }
}
