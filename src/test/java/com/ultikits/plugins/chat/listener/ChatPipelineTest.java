package com.ultikits.plugins.chat.listener;

import com.ultikits.plugins.chat.UltiChat;
import com.ultikits.plugins.chat.config.AutoReplyConfig;
import com.ultikits.plugins.chat.config.ChatConfig;
import com.ultikits.plugins.chat.config.ChannelConfig;
import com.ultikits.ultitools.annotations.Autowired;
import com.ultikits.ultitools.testkit.UltiToolsTest;
import com.ultikits.ultitools.testkit.config.ConfigOverride;
import com.ultikits.ultitools.testkit.text.MessageAssertions;
import com.ultikits.ultitools.testkit.time.TestTime;
import com.ultikits.ultitools.text.Messages;
import io.papermc.paper.chat.ChatRenderer;
import io.papermc.paper.event.player.AsyncChatEvent;
import net.kyori.adventure.audience.Audience;
import net.kyori.adventure.chat.SignedMessage;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Sound;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.ServerMock;
import org.mockbukkit.mockbukkit.entity.PlayerMock;

import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

@UltiToolsTest(value = UltiChat.class, config = {
        @ConfigOverride(module = UltiChat.class, entity = ChatConfig.class, key = "chat.format", value = "'&7{player}: &f{message}'"),
        @ConfigOverride(module = UltiChat.class, entity = ChatConfig.class, key = "mentions.sound", value = "CLICK"),
        @ConfigOverride(module = UltiChat.class, entity = ChannelConfig.class, key = "channels.enabled", value = "false"),
        @ConfigOverride(module = UltiChat.class, entity = ChatConfig.class, key = "anti-spam.cooldown", value = "60")
})
class ChatPipelineTest {
    @Autowired
    private Messages messages;

    @Autowired
    private ChatConfig chatConfig;

    @Autowired
    private AutoReplyConfig autoReplyConfig;

    @Test
    void playsTheConfiguredLegacyClickAliasInsteadOfTheDefaultSound(ServerMock server) {
        PlayerMock sender = server.addPlayer("Origin");
        PlayerMock mentioned = server.addPlayer("Mentioned");
        fire(server, sender, "Hi @Mentioned", Set.of(mentioned));
        mentioned.assertSoundHeard(Sound.UI_BUTTON_CLICK);
        assertThat(mentioned.getHeardSounds()).hasSize(1);
    }

    @Test
    void everyHistoricalSoundAliasTargetsARegisteredSound() {
        assertThat(MentionSounds.aliases()).hasSize(338).allSatisfy((alias, target) -> {
            assertThat(MentionSounds.registry().get(target)).as("native sound for %s", alias).isNotNull();
            assertThat(MentionSounds.resolve(alias)).isEqualTo(MentionSounds.registry().get(target));
        });
    }

    @Test
    void playerTextIsLiteralUnlessTheyHaveTheExistingColourPermission(ServerMock server) {
        PlayerMock sender = server.addPlayer("Plain");
        PlayerMock coloured = server.addPlayer("Coloured");
        coloured.setOp(true);
        String raw = "&a<red>message %1$s {displayname}";

        var plain = fire(server, sender, raw, Set.of(sender));
        assertThat(plain.message()).isEqualTo(Component.text(raw));
        assertThat(LegacyComponentSerializer.legacySection().serialize(render(plain, sender))).contains(raw);

        var styled = fire(server, coloured, raw, Set.of(coloured));
        assertThat(LegacyComponentSerializer.legacySection().serialize(styled.message()))
                .isEqualTo("§a<red>message %1$s {displayname}");
    }

    @Test
    void preservesLegacyColourCarryFromTheNicknameToTheRestOfTheFormat(ServerMock server) {
        chatConfig.setChatFormat("{displayname}: {message}");
        var sender = server.addPlayer("Nickname");
        sender.displayName(Component.text("&cRed"));
        var event = fire(server, sender, "hello", Set.of(sender));
        assertThat(LegacyComponentSerializer.legacySection().serialize(render(event, sender)))
                .isEqualTo("\u00a7cRed: hello");
    }

    @Test
    void matchingKeepsTheOriginalLegacyColourAndResetCodes(ServerMock server) {
        var sender = server.addPlayer("Reply");
        new TestTime(server).advanceTicks(2); // Drain the initial announcement before testing chat.
        sender.addAttachment(server.getPluginManager().getPlugin("UltiTools"), "ultichat.color", true);
        autoReplyConfig.setRules(java.util.Map.of("exact", java.util.Map.of(
                "keyword", "\u00a7a\u00a7ahello\u00a7r", "mode", "exact", "response", "Matched the complete message")));
        while (sender.nextComponentMessage() != null) {
            continue;
        }
        fire(server, sender, "&a&ahello&r", Set.of(sender));
        new TestTime(server).advanceTicks(2);
        assertThat(sender.nextComponentMessage()).isNotNull()
                .extracting(PlainTextComponentSerializer.plainText()::serialize)
                .isEqualTo("Matched the complete message");
    }

    @Test
    void cooldownReplyUsesTheReceiversLanguageAndStyle(ServerMock server) {
        PlayerMock sender = server.addPlayer("Cooling");
        sender.setLocale(Locale.SIMPLIFIED_CHINESE);
        while (sender.nextComponentMessage() != null) {
            continue;
        }
        assertThat(fire(server, sender, "first", Set.of(sender)).isCancelled()).isFalse();
        assertThat(fire(server, sender, "second", Set.of(sender)).isCancelled()).isTrue();
        new MessageAssertions(messages).assertMessage(sender, messages.key("chat.spam.cooldown"));
    }

    private static AsyncChatEvent fire(ServerMock server, PlayerMock sender, String raw, Set<Audience> viewers) {
        Component message = Component.text(raw);
        var event = new AsyncChatEvent(false, sender, new HashSet<>(viewers), ChatRenderer.defaultRenderer(),
                message, message, SignedMessage.system(raw, message));
        server.getPluginManager().callEvent(event);
        return event;
    }

    private static Component render(AsyncChatEvent event, PlayerMock sender) {
        return event.renderer().render(sender, sender.displayName(), event.message(), sender);
    }
}
