package com.ultikits.plugins.chat.listener;

import com.ultikits.plugins.chat.UltiChat;
import com.ultikits.plugins.chat.config.ChatConfig;
import com.ultikits.ultitools.annotations.Autowired;
import com.ultikits.ultitools.testkit.UltiToolsTest;
import com.ultikits.ultitools.testkit.config.ConfigOverride;
import com.ultikits.ultitools.testkit.text.MessageAssertions;
import com.ultikits.ultitools.text.Arg;
import com.ultikits.ultitools.text.Messages;
import io.papermc.paper.chat.ChatRenderer;
import io.papermc.paper.event.player.AsyncChatEvent;
import net.kyori.adventure.chat.SignedMessage;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.plugin.java.JavaPlugin;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.ServerMock;
import org.mockbukkit.mockbukkit.entity.PlayerMock;

import java.io.IOException;
import java.nio.file.Files;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

@UltiToolsTest(value = UltiChat.class, config = {
        @ConfigOverride(module = UltiChat.class, entity = ChatConfig.class, key = "anti-spam.cooldown", value = "0"),
        @ConfigOverride(module = UltiChat.class, entity = ChatConfig.class, key = "anti-spam.auto-mute.enabled", value = "true"),
        @ConfigOverride(module = UltiChat.class, entity = ChatConfig.class, key = "anti-spam.auto-mute.duration", value = "5")
})
class MessageCompatibilityTest {
    @Autowired
    private Messages messages;

    @Test
    void chineseAutomaticMuteNoticesRenderWithTheSameDuration(ServerMock server) {
        var player = sender(server, Locale.SIMPLIFIED_CHINESE);
        var assertions = new MessageAssertions(messages);
        assertThat(fire(server, player, "ALL CAPS FIRST")).isTrue();
        assertions.assertMessage(player, messages.key("chat.spam.caps"));
        assertThat(fire(server, player, "ALL CAPS SECOND")).isTrue();
        assertions.assertMessage(player, messages.key("chat.spam.caps"));
        assertThat(fire(server, player, "ALL CAPS THIRD")).isTrue();
        assertions.assertMessage(player, messages.key("chat.spam.auto.muted"), Arg.number("seconds", 5));
        assertThat(fire(server, player, "ordinary text")).isTrue();
        assertions.assertMessage(player, messages.key("chat.spam.auto.mute.remaining"), Arg.number("seconds", 5));
    }

    @Test
    void moduleReloadHonoursTheOverrideAndKeepsStockMessagesWithoutRewritingIt(ServerMock server) throws IOException {
        var framework = (JavaPlugin) server.getPluginManager().getPlugin("UltiTools");
        var file = framework.getDataFolder().toPath().resolve("pluginConfig/UltiTools-Chat/messages/en.yml");
        String custom = "chat.spam.caps: \"<red>My customized refusal\"\n";
        Files.createDirectories(file.getParent());
        Files.writeString(file, custom);
        assertThat(server.dispatchCommand(server.getConsoleSender(), "uchat reload")).isTrue();
        var player = sender(server, Locale.ENGLISH);
        assertThat(fire(server, player, "ALL CAPS FIRST")).isTrue();
        assertThat(PlainTextComponentSerializer.plainText().serialize(player.nextComponentMessage()))
                .isEqualTo("My customized refusal");
        assertThat(fire(server, player, "ALL CAPS SECOND")).isTrue();
        new MessageAssertions(messages).assertMessage(player, messages.key("chat.spam.caps"));
        assertThat(fire(server, player, "ALL CAPS THIRD")).isTrue();
        assertThat(PlainTextComponentSerializer.plainText().serialize(player.nextComponentMessage()))
                .isEqualTo("You have been muted for 5 seconds.");
        assertThat(fire(server, player, "ordinary text")).isTrue();
        assertThat(PlainTextComponentSerializer.plainText().serialize(player.nextComponentMessage()))
                .isEqualTo("You are muted for another 5 seconds.");
        assertThat(Files.readString(file)).isEqualTo(custom);
    }

    private static PlayerMock sender(ServerMock server, Locale locale) {
        var player = server.addPlayer();
        player.setLocale(locale);
        while (player.nextComponentMessage() != null) {
            continue;
        }
        return player;
    }

    private static boolean fire(ServerMock server, PlayerMock sender, String raw) {
        Component message = Component.text(raw);
        var event = new AsyncChatEvent(false, sender, new HashSet<>(Set.of(sender)), ChatRenderer.defaultRenderer(),
                message, message, SignedMessage.system(raw, message));
        server.getPluginManager().callEvent(event);
        return event.isCancelled();
    }
}
