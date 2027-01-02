package com.ultikits.plugins.chat.listener;

import com.ultikits.plugins.chat.UltiChat;
import com.ultikits.plugins.chat.config.ChannelConfig;
import com.ultikits.plugins.chat.config.ChatConfig;
import com.ultikits.plugins.chat.service.ChannelService;
import com.ultikits.plugins.chat.text.LegacyConfigText;
import com.ultikits.ultitools.annotations.Autowired;
import com.ultikits.ultitools.testkit.UltiToolsTest;
import com.ultikits.ultitools.testkit.config.ConfigOverride;
import com.ultikits.ultitools.testkit.text.MessageAssertions;
import com.ultikits.ultitools.testkit.time.TestTime;
import com.ultikits.ultitools.text.Arg;
import com.ultikits.ultitools.text.Messages;
import io.papermc.paper.chat.ChatRenderer;
import io.papermc.paper.event.player.AsyncChatEvent;
import net.kyori.adventure.chat.SignedMessage;
import net.kyori.adventure.text.Component;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.ServerMock;
import org.mockbukkit.mockbukkit.entity.PlayerMock;

import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

import static com.ultikits.plugins.chat.listener.ChatListenerTest.fire;
import static com.ultikits.plugins.chat.listener.ChatListenerTest.grant;
import static com.ultikits.plugins.chat.listener.ChatListenerTest.player;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** A player keeps no access to a channel whose permission was removed (UltiKits/UltiChat#105). */
@UltiToolsTest(value = UltiChat.class, config =
        @ConfigOverride(module = UltiChat.class, entity = ChatConfig.class, key = "anti-spam.cooldown", value = "60"))
class ChannelPermissionLossTest {
    private static final String STAFF = "ultichat.channel.staff";

    @Autowired private ChannelConfig config;
    @Autowired private ChannelService channels;
    @Autowired private Messages messages;
    private Map<String, Map<String, Object>> originalChannels;
    private String originalDefault;

    @BeforeEach
    void rememberConfiguration() {
        originalChannels = config.getChannels();
        originalDefault = config.getDefaultChannel();
    }

    @AfterEach
    void restore(ServerMock server) {
        config.setChannels(originalChannels);
        config.setDefaultChannel(originalDefault);
        for (Player online : Set.copyOf(server.getOnlinePlayers())) {
            ((PlayerMock) online).disconnect();
        }
    }

    @Test
    void aSenderWithoutThePermissionIsMovedOnceAndTheMessageGoesNowhere(ServerMock server) {
        var sender = staffMember(server, "Sender");
        var staff = staffMember(server, "Staff");
        var global = player(server, "Global");
        drain(server);
        assertThat(fire(server, staff, "control", sender, staff, global).viewers())
                .containsExactlyInAnyOrder(sender, staff);

        grant(server, sender, STAFF, false);
        assertThat(fire(server, sender, "private", sender, staff, global).isCancelled()).isTrue();
        assertMoved(sender, "chat.channel.permission.lost.not.sent", "staff", "global");
        assertThat(staff.nextComponentMessage()).isNull();
        assertThat(global.nextComponentMessage()).isNull();

        // Sending again goes to the default channel at once: the refused message started no cooldown.
        var second = fire(server, sender, "private", sender, staff, global);
        assertThat(second.isCancelled()).isFalse();
        assertThat(second.viewers()).containsExactlyInAnyOrder(sender, global);
        assertThat(sender.nextComponentMessage()).isNull();
    }

    @Test
    void aRecipientWithoutThePermissionIsMovedOnceAndReceivesNothing(ServerMock server) {
        var sender = staffMember(server, "Sender");
        var recipient = staffMember(server, "Recipient");
        drain(server);
        assertThat(fire(server, sender, "control", sender, recipient).viewers()).contains(recipient);
        grant(server, recipient, STAFF, false);
        grant(server, sender, "ultichat.spam.bypass", true);

        for (int count = 0; count < 2; count++) {
            assertThat(fire(server, sender, "private", sender, recipient).viewers()).containsExactly(sender);
        }
        assertMoved(recipient, "chat.channel.permission.lost", "staff", "global");
        assertThat(sender.nextComponentMessage()).isNull();
    }

    @Test
    void regainingThePermissionDoesNotMoveThePlayerBack(ServerMock server) {
        var player = staffMember(server, "Player");
        var staff = staffMember(server, "Staff");
        drain(server);
        grant(server, player, STAFF, false);
        fire(server, staff, "private", player, staff);
        assertMoved(player, "chat.channel.permission.lost", "staff", "global");

        grant(server, player, STAFF, true);
        assertThat(fire(server, player, "hello", player, staff).viewers()).containsExactly(player);
        assertThat(channels.getPlayerChannel(player.getUniqueId())).isEqualTo("global");
        assertThat(player.nextComponentMessage()).isNull();
    }

    @Test
    void aDefaultChannelThePlayerMayNotUseIsPassedOver(ServerMock server) {
        var sender = staffMember(server, "Sender");
        grant(server, sender, STAFF, false);
        define("vip", "test.vip", "staff", STAFF, "local", "", "global", "");
        config.setDefaultChannel("vip");
        assertThat(fire(server, sender, "private", sender).isCancelled()).isTrue();
        assertMoved(sender, "chat.channel.permission.lost.not.sent", "staff", "global");

        define("vip", "test.vip", "staff", STAFF, "global", "test.global", "local", "");
        channels.setPlayerChannel(sender.getUniqueId(), "staff");
        assertThat(fire(server, sender, "private", sender).isCancelled()).isTrue();
        assertMoved(sender, "chat.channel.permission.lost.not.sent", "staff", "local");

        // With the permission the configured default is used.
        grant(server, sender, "test.vip", true);
        channels.setPlayerChannel(sender.getUniqueId(), "staff");
        assertThat(fire(server, sender, "private", sender).isCancelled()).isTrue();
        assertMoved(sender, "chat.channel.permission.lost.not.sent", "staff", "vip");
    }

    @Test
    void joiningWithADefaultChannelThePlayerMayNotUse(ServerMock server) {
        config.setDefaultChannel("staff");
        assertThat(channels.getPlayerChannel(player(server, "Guest").getUniqueId())).isEqualTo("global");
        define("staff", STAFF);
        assertThat(channels.getPlayerChannel(player(server, "Nowhere").getUniqueId())).isEqualTo("staff");
    }

    @Test
    void aRemovedChannelLeadsToAChannelThePlayerMayUse(ServerMock server) {
        var guest = player(server, "Guest");
        var staff = staffMember(server, "Staff");
        drain(server);
        channels.setPlayerChannel(guest.getUniqueId(), "old");
        channels.setPlayerChannel(staff.getUniqueId(), "old");
        config.setDefaultChannel("staff");

        channels.moveFromRemovedChannels();
        assertMoved(guest, "chat.channel.removed.moved", "old", "global");
        assertMoved(staff, "chat.channel.removed.moved", "old", "staff");
        assertThat(fire(server, guest, "hello", guest, staff).isCancelled()).as("the next message is sent").isFalse();
        assertThat(guest.nextComponentMessage()).isNull();
    }

    @Test
    void aRemovedChannelWithNoUsableChannelLeft(ServerMock server) {
        var guest = player(server, "Guest");
        channels.setPlayerChannel(guest.getUniqueId(), "old");
        define("staff", STAFF);
        config.setDefaultChannel("staff");

        channels.moveFromRemovedChannels();
        new MessageAssertions(messages).assertMessage(guest, messages.key("chat.channel.removed.none.usable"),
                Arg.string("channel", "old"));
        channels.moveFromRemovedChannels();
        assertThat(guest.nextComponentMessage()).as("told once").isNull();
        assertThat(fire(server, guest, "hello", guest).isCancelled()).isTrue();
        new MessageAssertions(messages).assertMessage(guest, messages.key("chat.channel.no.permission"),
                Arg.component("channel", name("staff", guest)));
    }

    @Test
    void anUndefinedDefaultChannelFollowsTheRuleForNewPlayers(ServerMock server) {
        var sender = staffMember(server, "Sender");
        grant(server, sender, STAFF, false);
        config.setDefaultChannel("lobby");
        assertThat(fire(server, sender, "private", sender).isCancelled()).isTrue();
        assertMoved(sender, "chat.channel.permission.lost.not.sent", "staff", "global");

        define("staff", STAFF);
        channels.setPlayerChannel(sender.getUniqueId(), "staff");
        assertThat(fire(server, sender, "private", sender).isCancelled()).isTrue();
        assertMoved(sender, "chat.channel.permission.lost.not.sent", "staff", "lobby");
        assertThat(fire(server, sender, "hello", sender).isCancelled()).as("an undefined channel has no permission").isFalse();
    }

    @Test
    void withNoUsableChannelEveryMessageIsRefusedAndNothingIsReceived(ServerMock server) {
        var sender = staffMember(server, "Sender");
        var staff = staffMember(server, "Staff");
        drain(server);
        define("staff", STAFF);
        config.setDefaultChannel("staff");
        grant(server, sender, STAFF, false);
        for (int count = 0; count < 2; count++) {
            assertThat(fire(server, sender, "private", sender, staff).isCancelled()).isTrue();
            new MessageAssertions(messages).assertMessage(sender, messages.key("chat.channel.no.permission"),
                    Arg.component("channel", name("staff", sender)));
        }
        assertThat(fire(server, staff, "private", sender, staff).viewers()).containsExactly(staff);
        assertThat(sender.nextComponentMessage()).isNull();
        assertThat(channels.getPlayerChannel(sender.getUniqueId())).isEqualTo("staff");
    }

    @Test
    void aPlayerWithoutATrackedAssignmentIsMovedToo(ServerMock server) {
        var sender = player(server, "Sender");
        channels.removePlayer(sender.getUniqueId());
        config.setDefaultChannel("staff");
        assertThat(fire(server, sender, "private", sender).isCancelled()).isTrue();
        assertMoved(sender, "chat.channel.permission.lost.not.sent", "staff", "global");
        assertThat(fire(server, sender, "hello", sender).isCancelled()).isFalse();
    }

    @Test
    void anAsynchronousMessageIsCheckedOnTheServerThread(ServerMock server) throws Exception {
        var sender = staffMember(server, "Sender");
        var staff = staffMember(server, "Staff");
        var time = new TestTime(server);
        time.advanceTicks(1); // the announcement due on the first tick
        drain(server);
        grant(server, sender, STAFF, false);
        var component = Component.text("private");
        var event = new AsyncChatEvent(true, sender, new HashSet<>(Set.of(sender, staff)),
                ChatRenderer.defaultRenderer(), component, component, SignedMessage.system("private", component));
        var dispatch = CompletableFuture.runAsync(() -> server.getPluginManager().callEvent(event));
        assertThatThrownBy(() -> dispatch.get(300, TimeUnit.MILLISECONDS)).as("waits for the server thread")
                .isInstanceOf(TimeoutException.class);
        assertThat(channels.getPlayerChannel(sender.getUniqueId())).as("nothing moves off the server thread").isEqualTo("staff");
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
        while (!dispatch.isDone() && System.nanoTime() < deadline) {
            time.advanceTicks(1);
            Thread.sleep(1);
        }
        dispatch.get(1, TimeUnit.SECONDS);
        assertThat(event.isCancelled()).isTrue();
        assertMoved(sender, "chat.channel.permission.lost.not.sent", "staff", "global");
    }

    @Test
    void aSwitchMadeWhileTheMessageWaitedIsKept(ServerMock server) {
        var sender = staffMember(server, "Sender");
        grant(server, sender, STAFF, false);
        channels.setPlayerChannel(sender.getUniqueId(), "local");
        assertThat(channels.refuseSending(sender, "staff")).isTrue();
        assertMoved(sender, "chat.channel.permission.lost.not.sent", "staff", "local");
    }

    @Test
    void aSenderWhoQuitWhileTheMessageWaitedGetsNoNewAssignment(ServerMock server) {
        var sender = staffMember(server, "Sender");
        grant(server, sender, STAFF, false);
        sender.disconnect();
        assertThat(channels.refuseSending(sender, "staff")).isTrue();
        config.setDefaultChannel("local");
        assertThat(channels.getPlayerChannel(sender.getUniqueId())).as("no assignment is tracked").isEqualTo("local");
    }

    private PlayerMock staffMember(ServerMock server, String name) {
        var player = player(server, name);
        grant(server, player, STAFF, true);
        channels.setPlayerChannel(player.getUniqueId(), "staff");
        return player;
    }

    /** Drops the first-join broadcasts of the players who joined later. */
    private static void drain(ServerMock server) {
        for (Player online : server.getOnlinePlayers()) {
            while (((PlayerMock) online).nextComponentMessage() != null) {
                continue;
            }
        }
    }

    /** Defines exactly these channels, in this order: name, permission, name, permission... */
    private void define(String... namesAndPermissions) {
        var defined = new LinkedHashMap<String, Map<String, Object>>();
        for (int at = 0; at < namesAndPermissions.length; at += 2) {
            defined.put(namesAndPermissions[at], new LinkedHashMap<>(Map.of("permission", namesAndPermissions[at + 1],
                    "display-name", "&b[The " + namesAndPermissions[at] + "]")));
        }
        config.setChannels(defined);
    }

    /** What players see as the name of a channel; a removed one has only its id. */
    private Component name(String channel, PlayerMock player) {
        return LegacyConfigText.sectionText(channels.getChannelDisplayName(channel, player));
    }

    private void assertMoved(PlayerMock player, String key, String from, String to) {
        new MessageAssertions(messages).assertMessage(player, messages.key(key), Arg.component("channel", name(from, player)),
                Arg.component("display", name(to, player)));
        assertThat(player.nextComponentMessage()).as("told once").isNull();
        assertThat(channels.getPlayerChannel(player.getUniqueId())).isEqualTo(to);
    }
}
