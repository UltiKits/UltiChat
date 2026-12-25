package com.ultikits.plugins.chat.listener;

import com.ultikits.plugins.chat.UltiChat;
import com.ultikits.plugins.chat.config.ChannelConfig;
import com.ultikits.plugins.chat.config.ChatConfig;
import com.ultikits.plugins.chat.forwarding.SpokenChannels;
import com.ultikits.plugins.chat.service.ChannelService;
import com.ultikits.plugins.chat.utils.ChatTestHelper;
import com.ultikits.ultitools.annotations.Autowired;
import com.ultikits.ultitools.scheduling.Scheduler;
import com.ultikits.ultitools.scheduling.TaskContext;
import com.ultikits.ultitools.testkit.UltiToolsTest;
import com.ultikits.ultitools.testkit.config.ConfigOverride;
import com.ultikits.ultitools.testkit.text.MessageAssertions;
import com.ultikits.ultitools.text.Messages;
import io.papermc.paper.chat.ChatRenderer;
import io.papermc.paper.event.player.AsyncChatEvent;
import me.clip.placeholderapi.PlaceholderAPI;
import net.kyori.adventure.audience.Audience;
import net.kyori.adventure.chat.SignedMessage;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestMethodOrder;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockbukkit.mockbukkit.MockBukkit;
import org.mockbukkit.mockbukkit.ServerMock;
import org.mockbukkit.mockbukkit.entity.PlayerMock;
import org.mockito.MockedStatic;

import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.when;

@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
@UltiToolsTest(value = UltiChat.class, config = {
        @ConfigOverride(module = UltiChat.class, entity = ChatConfig.class, key = "anti-spam.cooldown", value = "0"),
        @ConfigOverride(module = UltiChat.class, entity = ChatConfig.class, key = "chat.format", value = "'&7{player}: &f{message}'")
})
class ChatListenerTest {
    @Autowired private ChatConfig chat;
    @Autowired private ChannelConfig channels;
    @Autowired private ChannelService channelService;
    @Autowired private Messages messages;
    @Autowired private SpokenChannels spokenChannels;

    @AfterEach
    void disconnectPlayers(ServerMock server) {
        for (Player online : Set.copyOf(server.getOnlinePlayers())) {
            ((PlayerMock) online).disconnect();
        }
    }

    @Test
    void alreadyCancelledMessagesDoNotCountTowardDuplicateRefusal(ServerMock server) {
        var player = player(server, "Sender");
        var cancelled = event(player, "ordinary text", Set.of(player));
        cancelled.setCancelled(true);
        server.getPluginManager().callEvent(cancelled);
        for (int count = 0; count < chat.getAntiSpamMaxDuplicate(); count++) {
            assertThat(fire(server, player, "ordinary text", player).isCancelled()).isFalse();
        }
        assertThat(fire(server, player, "ordinary text", player).isCancelled()).isTrue();
        new MessageAssertions(messages).assertMessage(player, messages.key("chat.spam.duplicate"));
    }

    @Test
    void reconnectDoesNotResetTheSameUuidAndBypassStillPrecedesAllChecks(ServerMock server) {
        var player = player(server, "Sender");
        for (int count = 0; count < chat.getAntiSpamMaxDuplicate(); count++) {
            assertThat(fire(server, player, "repeated text", player).isCancelled()).isFalse();
        }
        assertThat(player.disconnect()).isTrue();
        assertThat(player.reconnect()).isTrue();
        assertThat(fire(server, player, "repeated text", player).isCancelled()).isTrue();
        grant(server, player, "ultichat.spam.bypass", true);
        assertThat(fire(server, player, "ALL CAPS MESSAGE", player).isCancelled()).isFalse();
        grant(server, player, "ultichat.spam.bypass", false);
        assertThat(fire(server, player, "ALL CAPS MESSAGE", player).isCancelled()).isTrue();
    }

    @Test
    void emojiPermissionAndChannelRecipientFilteringAreIndependent(ServerMock server) {
        var sender = player(server, "Sender");
        var receiver = player(server, "Receiver");
        channelService.setPlayerChannel(receiver.getUniqueId(), "local");
        grant(server, sender, "ultichat.emoji", false);
        var denied = fire(server, sender, ":heart:", sender, receiver);
        assertThat(denied.viewers()).containsExactly(sender);
        assertThat(denied.message()).isEqualTo(Component.text(":heart:"));

        boolean enabled = channels.isEnabled();
        try {
            channels.setEnabled(false);
            grant(server, sender, "ultichat.emoji", true);
            var allowed = fire(server, sender, ":heart:", sender, receiver);
            assertThat(allowed.viewers()).containsExactlyInAnyOrder(sender, receiver);
            assertThat(allowed.message()).isEqualTo(Component.text("❤"));
        } finally {
            channels.setEnabled(enabled);
        }
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void queuedChatKeepsItsOriginalChannel(boolean quit, ServerMock server) throws Exception {
        var sender = player(server, "Sender");
        var staff = player(server, "Anna");
        var global = player(server, "Ann");
        grant(server, sender, "ultichat.channel.staff", true);
        grant(server, staff, "ultichat.channel.staff", true);
        channelService.setPlayerChannel(sender.getUniqueId(), "staff");
        channelService.setPlayerChannel(staff.getUniqueId(), "staff");
        var component = Component.text("staff notes");
        var event = new AsyncChatEvent(true, sender, new HashSet<>(Set.of(sender, staff, global)),
                ChatRenderer.defaultRenderer(), component, component, SignedMessage.system("staff notes", component));

        var scheduler = mock(Scheduler.class);
        var context = mock(TaskContext.class);
        when(scheduler.global()).thenReturn(context);
        var queued = new CompletableFuture<Supplier<Object>>();
        var done = new CompletableFuture<Object>();
        when(context.supply(any())).thenAnswer(call -> {
            queued.complete(call.getArgument(0));
            return done;
        });
        var listener = new ChatListener(chat, channels, null, channelService, null);
        ChatTestHelper.setField(listener, "scheduler", scheduler);
        ChatTestHelper.setField(listener, "spokenChannels", spokenChannels);
        grant(server, sender, "ultichat.spam.bypass", true);
        grant(server, sender, "ultichat.emoji", false);

        var dispatch = CompletableFuture.runAsync(() -> listener.onChat(event));
        try {
            var task = queued.get(5, TimeUnit.SECONDS);
            if (quit) {
                channelService.removePlayer(sender.getUniqueId());
            } else {
                channelService.setPlayerChannel(sender.getUniqueId(), "global");
            }
            done.complete(task.get());
        } finally {
            done.cancel(false);
        }
        dispatch.get(5, TimeUnit.SECONDS);
        assertThat(event.viewers()).containsExactlyInAnyOrder(sender, staff);
        assertThat(plain(render(event, sender, staff))).isEqualTo("[Staff] Sender: staff notes");
    }

    @Test
    void knownHistoricalChannelFormatFallsBackWithoutErasingIt(ServerMock server) {
        var sender = player(server, "Sender");
        var viewer = player(server, "Viewer");
        viewer.setLocale(Locale.SIMPLIFIED_CHINESE);
        Map<String, Object> global = channels.getChannels().get("global");
        String oldFormat = "{display}&f: {message}";
        global.put("format", oldFormat);
        try {
            var event = fire(server, sender, "hello", sender, viewer);
            assertThat(plain(render(event, sender, sender))).isEqualTo("[Global] Sender: hello");
            assertThat(plain(render(event, sender, viewer))).isEqualTo("[全局] Sender: hello");
            assertThat(global).containsEntry("format", oldFormat);

            global.put("format", "{display}&f: {message}!");
            var custom = fire(server, sender, "hello", viewer);
            assertThat(plain(render(custom, sender, viewer))).isEqualTo("[全局]: hello!");
        } finally {
            global.remove("format");
        }
    }

    @Test
    void formatRendersLiteralPercentAndNicknameSlots(ServerMock server) {
        var sender = player(server, "Sender");
        sender.displayName(Component.text("Nickname {message} %placeholder% %2$s 100%"));
        String original = chat.getChatFormat();
        try {
            chat.setChatFormat("&a100% {displayname}: &7{message}%");
            var event = fire(server, sender, "hello", sender);
            assertThat(LegacyComponentSerializer.legacySection().serialize(render(event, sender, sender)))
                    .isEqualTo("§f[Global] §a100% Nickname {message} %placeholder% %2$s 100%: §7hello%");

            chat.setChatFormatEnabled(false);
            assertThat(fire(server, sender, "hello", sender).renderer()).isSameAs(ChatRenderer.defaultRenderer());
        } finally {
            chat.setChatFormat(original);
            chat.setChatFormatEnabled(true);
        }
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void mentionsOnlyCompleteNames(boolean shorterFirst, ServerMock server) {
        var sender = player(server, "Sender");
        var first = player(server, shorterFirst ? "Ann" : "Anna");
        var second = player(server, shorterFirst ? "Anna" : "Ann");
        var ann = shorterFirst ? first : second;
        var anna = shorterFirst ? second : first;
        var numbered = player(server, "Ann_2");

        var event = fire(server, sender, "hi @Anna, @Ann_2! @Anna. @Ann_23 @Ann3 @anna", sender);
        assertThat(ann.getHeardSounds()).isEmpty();
        assertThat(anna.getHeardSounds()).hasSize(1);
        assertThat(numbered.getHeardSounds()).hasSize(1);
        assertThat(LegacyComponentSerializer.legacySection().serialize(event.message()))
                .isEqualTo("hi §e@Anna§r, §e@Ann_2§r! §e@Anna§r. @Ann_23 @Ann3 @anna");
    }

    @ParameterizedTest
    @ValueSource(strings = {".Steve", "*Steve", "Steve*", "St.eve", "$1\\E", "史蒂夫"})
    void mentionsTheRealNameWhateverCharactersItHas(String name, ServerMock server) {
        var sender = player(server, "Sender");
        var plainSteve = player(server, "Steve");
        var special = player(server, name);

        var event = fire(server, sender, "hi @" + name + ", @" + name + "! @" + name + "_2 @Steve.", sender);
        assertThat(LegacyComponentSerializer.legacySection().serialize(event.message()))
                .startsWith("hi §e@" + name + "§r, §e@" + name + "§r! ")
                .endsWith("_2 §e@Steve§r.");
        assertThat(special.getHeardSounds()).hasSize(1);
        assertThat(plainSteve.getHeardSounds()).hasSize(1);
    }

    @Test
    void aPrefixedNameAndThePlainNameAreDifferentPlayers(ServerMock server) {
        var sender = player(server, "Sender");
        var plainSteve = player(server, "Steve");
        var prefixed = player(server, ".Steve");

        var event = fire(server, sender, "@.Steve. @.Steve_2 @.steve @", sender);
        assertThat(LegacyComponentSerializer.legacySection().serialize(event.message()))
                .isEqualTo("§e@.Steve§r. @.Steve_2 @.steve @");
        assertThat(prefixed.getHeardSounds()).hasSize(1);
        assertThat(plainSteve.getHeardSounds()).isEmpty();
    }

    @Test
    void anIgnoredSelfMentionStaysLiteral(ServerMock server) {
        var sender = player(server, "$1\\E");
        var event = fire(server, sender, "hi @$1\\E!", sender);
        assertThat(plain(event.message())).isEqualTo("hi @$1\\E!");
        assertThat(sender.getHeardSounds()).isEmpty();
    }

    @ParameterizedTest
    @CsvSource({
            "Hidden, Seen",
            "Ann, Anna",
            "Anna, Ann",
            "Steve, .Steve",
            ".Steve, Steve",
            "Steve, Steve.x",
            "Steve.x, Steve",
            "史蒂夫, Steve",
            "$1\\E, Steve"
    })
    void mentioningAHiddenPlayerLooksLikeMentioningAnOfflineOne(String hiddenName, String seenName, ServerMock server) {
        var sender = player(server, "Sender");
        var seen = player(server, seenName);
        var hidden = player(server, hiddenName);
        sender.hidePlayer(server.getPluginManager().getPlugin("UltiTools"), hidden);
        grant(server, sender, "ultichat.color", true);
        String line = "&ahi @" + hiddenName + ", @" + seenName + "! @" + hiddenName + ". @Offline @" + hiddenName + "_2";

        var whileHidden = fire(server, sender, line, sender, seen, hidden);
        var hiddenLines = Stream.of(sender, seen, hidden).map(viewer -> render(whileHidden, sender, viewer)).toList();
        int seenSounds = seen.getHeardSounds().size();
        assertThat(hidden.getHeardSounds()).hasSize(1);
        assertThat(sender.getHeardSounds()).isEmpty();

        hidden.disconnect();
        var whileOffline = fire(server, sender, line, sender, seen, hidden);
        assertThat(whileHidden.message()).isEqualTo(whileOffline.message());
        assertThat(hiddenLines).isEqualTo(Stream.of(sender, seen, hidden)
                .map(viewer -> render(whileOffline, sender, viewer)).toList());
        assertThat(seenSounds).isEqualTo(1);
        assertThat(seen.getHeardSounds()).hasSize(2);
        assertThat(LegacyComponentSerializer.legacySection().serialize(whileHidden.message())).contains("§e@" + seenName);
    }

    @Test
    void hiddenVisibleAndOfflineNamesInOneMessage(ServerMock server) {
        var sender = player(server, "Sender");
        var admin = player(server, "Admin");
        var seen = player(server, "Seen");
        var hidden = player(server, "Hidden");
        sender.hidePlayer(server.getPluginManager().getPlugin("UltiTools"), hidden);

        var event = fire(server, sender, "@Hidden @Seen @Offline", sender);
        assertThat(LegacyComponentSerializer.legacySection().serialize(event.message()))
                .isEqualTo("@Hidden §e@Seen§r @Offline");
        assertThat(hidden.getHeardSounds()).hasSize(1);
        assertThat(seen.getHeardSounds()).hasSize(1);

        var alone = fire(server, sender, "@Hidden", sender);
        assertThat(alone.message()).isEqualTo(Component.text("@Hidden"));
        assertThat(hidden.getHeardSounds()).hasSize(2);

        var byAdmin = fire(server, admin, "@Hidden @Seen @Offline", admin);
        assertThat(LegacyComponentSerializer.legacySection().serialize(byAdmin.message()))
                .isEqualTo("§e@Hidden§r §e@Seen§r @Offline");
        assertThat(hidden.getHeardSounds()).hasSize(3);
        assertThat(seen.getHeardSounds()).hasSize(2);
    }

    @Test
    void aHiddenSenderKeepsTheSelfMentionSetting(ServerMock server) {
        var sender = player(server, "Sender");
        var other = player(server, "Other");
        other.hidePlayer(server.getPluginManager().getPlugin("UltiTools"), sender);
        boolean selfMention = chat.isSelfMention();
        try {
            chat.setSelfMention(false);
            assertThat(fire(server, sender, "@Sender hi", sender).message()).isEqualTo(Component.text("@Sender hi"));
            assertThat(sender.getHeardSounds()).isEmpty();
            chat.setSelfMention(true);
            assertThat(LegacyComponentSerializer.legacySection().serialize(fire(server, sender, "@Sender hi", sender).message()))
                    .isEqualTo("§e@Sender§r hi");
            assertThat(sender.getHeardSounds()).hasSize(1);
        } finally {
            chat.setSelfMention(selfMention);
        }
    }

    @Test
    void doesNotRescanMentionFormatting(ServerMock server) {
        var sender = player(server, "Sender");
        var ann = player(server, "Ann");
        var anna = player(server, "Anna");
        String original = chat.getMentionFormat();
        try {
            chat.setMentionFormat("@Anna ${player}");
            var event = fire(server, sender, "hi @Ann!", sender);
            assertThat(plain(event.message())).isEqualTo("hi @Anna $Ann!");
            assertThat(ann.getHeardSounds()).hasSize(1);
            assertThat(anna.getHeardSounds()).isEmpty();
        } finally {
            chat.setMentionFormat(original);
        }
    }

    @Test
    void mentionConfigRespectsSilenceFallbackAndSelfMention(ServerMock server) {
        var sender = player(server, "Sender");
        var mentioned = player(server, "Mentioned");
        String sound = chat.getMentionSound();
        boolean selfMention = chat.isSelfMention();
        try {
            chat.setSelfMention(false);
            chat.setMentionSound("NOT_A_SOUND");
            var highlighted = fire(server, sender, "@Mentioned hello", sender, mentioned);
            mentioned.assertSoundHeard(Sound.ENTITY_EXPERIENCE_ORB_PICKUP);
            assertThat(LegacyComponentSerializer.legacySection().serialize(highlighted.message())).contains("§e@Mentioned");
            assertThat(fire(server, sender, "@Sender hi", sender).message()).isEqualTo(Component.text("@Sender hi"));
            assertThat(sender.getHeardSounds()).isEmpty();

            chat.setSelfMention(true);
            chat.setMentionSound("");
            assertThat(LegacyComponentSerializer.legacySection().serialize(fire(server, sender, "@Sender hi", sender).message()))
                    .contains("§e@Sender");
            assertThat(sender.getHeardSounds()).isEmpty();

            chat.setMentionsEnabled(false);
            assertThat(fire(server, sender, "@Sender hi", sender).message()).isEqualTo(Component.text("@Sender hi"));
        } finally {
            chat.setMentionSound(sound);
            chat.setSelfMention(selfMention);
            chat.setMentionsEnabled(true);
        }
    }

    static PlayerMock player(ServerMock server, String name) {
        var player = server.addPlayer(name);
        player.setLocale(Locale.ENGLISH);
        while (player.nextComponentMessage() != null) {
            continue;
        }
        return player;
    }

    @Test
    void rendersSenderWorldWithoutPlaceholderApi(ServerMock server) {
        var sender = player(server, "Sender");
        String original = chat.getChatFormat();
        try {
            String shipped = new ChatConfig().getChatFormat();
            for (String format : java.util.List.of(shipped, shipped.replace("{world}", "%player_world%"))) {
                chat.setChatFormat(format);
                var event = fire(server, sender, "hello {world}", sender);
                assertThat(plain(render(event, sender, sender)))
                        .isEqualTo("[Global] [" + sender.getWorld().getName() + "] Sender: hello {world}");
            }
        } finally {
            chat.setChatFormat(original);
        }
    }

    @Test
    @Order(Integer.MAX_VALUE - 1)
    void preservesPlaceholderClosingDelimiters(ServerMock server) {
        String original = chat.getChatFormat();
        try {
            chat.setChatFormat("%example_prefix%1$shop %example_prefix%2$shop %1$s: %2$s");
            assertLiteralExpansion(server, "[Global] Sale: 1$shop Sale: 2$shop Sender: hello");
        } finally {
            chat.setChatFormat(original);
        }
    }

    @Test
    @Order(Integer.MAX_VALUE - 1)
    void keepsExpansionSlotsLiteralInGlobalFormat(ServerMock server) {
        String original = chat.getChatFormat();
        try {
            chat.setChatFormat("%example_text% {player}: {message}");
            assertLiteralExpansion(server, "[Global] %1$s / %2$s Sender: hello");
        } finally {
            chat.setChatFormat(original);
        }
    }

    @Test
    @Order(Integer.MAX_VALUE - 1)
    void keepsExpansionSlotsLiteralInChannelFormat(ServerMock server) {
        var global = channels.getChannels().get("global");
        try {
            global.put("format", "%example_text% %1$s: %2$s");
            assertLiteralExpansion(server, "%1$s / %2$s Sender: hello");
        } finally {
            global.remove("format");
        }
    }

    private static PlayerMock placeholderSender(ServerMock server, MockedStatic<PlaceholderAPI> placeholders) {
        // The mock plugin persists across tests. UltiTools checks registrations during player join.
        placeholders.when(() -> PlaceholderAPI.isRegistered(anyString())).thenReturn(true);
        placeholders.when(() -> PlaceholderAPI.setPlaceholders(any(Player.class), anyString()))
                .thenAnswer(call -> call.getArgument(1));
        if (server.getPluginManager().getPlugin("PlaceholderAPI") == null) {
            MockBukkit.createMockPlugin("PlaceholderAPI");
        }
        return player(server, "Sender");
    }

    private void assertLiteralExpansion(ServerMock server, String expected) {
        try (var placeholders = mockStatic(PlaceholderAPI.class)) {
            var sender = placeholderSender(server, placeholders);
            placeholders.when(() -> PlaceholderAPI.setPlaceholders(eq(sender), anyString()))
                    .thenAnswer(call -> call.<String>getArgument(1).replace("%example_text%", "%1$s / %2$s")
                            .replace("%example_prefix%", "Sale: "));
            var event = fire(server, sender, "hello", sender);
            assertThat(plain(render(event, sender, sender))).isEqualTo(expected);
        }
    }

    @Test
    @Order(Integer.MAX_VALUE)
    void expandsTheTemplateButNotTheNicknameOrMessageWithPlaceholderApiInstalled(ServerMock server) {
        String original = chat.getChatFormat();
        try (var placeholders = mockStatic(PlaceholderAPI.class)) {
            var sender = placeholderSender(server, placeholders);
            sender.displayName(Component.text("Nick %x% {message}"));
            placeholders.when(() -> PlaceholderAPI.setPlaceholders(eq(sender), anyString()))
                    .thenAnswer(call -> call.<String>getArgument(1).replace("%x%", "expanded").replace("%player_world%", "custom"));
            chat.setChatFormat("{world} %player_world% %x% {displayname}: {message}");
            var event = fire(server, sender, "body %x% {message}", sender);
            assertThat(event.isCancelled()).isFalse();
            assertThat(plain(render(event, sender, sender)))
                    .isEqualTo("[Global] " + sender.getWorld().getName() + " custom expanded Nick %x% {message}: body %x% {message}");
        } finally {
            chat.setChatFormat(original);
        }
    }

    static void grant(ServerMock server, Player player, String permission, boolean allowed) {
        player.addAttachment(server.getPluginManager().getPlugin("UltiTools"), permission, allowed);
    }

    static AsyncChatEvent fire(ServerMock server, Player player, String line, Audience... viewers) {
        var event = event(player, line, Set.of(viewers));
        server.getPluginManager().callEvent(event);
        return event;
    }

    static AsyncChatEvent event(Player player, String line, Set<Audience> viewers) {
        var component = Component.text(line);
        return new AsyncChatEvent(false, player, new HashSet<>(viewers), ChatRenderer.defaultRenderer(), component,
                component, SignedMessage.system(line, component));
    }

    private static Component render(AsyncChatEvent event, Player player, Audience viewer) {
        return event.renderer().render(player, player.displayName(), event.message(), viewer);
    }

    private static String plain(Component text) {
        return PlainTextComponentSerializer.plainText().serialize(text);
    }
}
