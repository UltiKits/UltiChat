package com.ultikits.plugins.chat.listener;

import com.ultikits.plugins.chat.UltiChat;
import com.ultikits.plugins.chat.config.ChannelConfig;
import com.ultikits.plugins.chat.config.ChatConfig;
import com.ultikits.ultitools.annotations.Autowired;
import com.ultikits.ultitools.testkit.UltiToolsTest;
import com.ultikits.ultitools.testkit.config.ConfigOverride;
import me.clip.placeholderapi.PlaceholderAPIPlugin;
import me.clip.placeholderapi.expansion.PlaceholderExpansion;
import me.clip.placeholderapi.expansion.manager.LocalExpansionManager;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.MockBukkit;
import org.mockbukkit.mockbukkit.ServerMock;
import org.mockbukkit.mockbukkit.entity.PlayerMock;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.when;

@UltiToolsTest(value = UltiChat.class, config = {
        @ConfigOverride(module = UltiChat.class, entity = ChatConfig.class, key = "anti-spam.cooldown", value = "0"),
        @ConfigOverride(module = UltiChat.class, entity = ChatConfig.class,
                key = "chat.format", value = "'{player}[%player_world%]: {message}[%player_world%]'")
})
class ChatPlaceholderTest {
    @Autowired private ChannelConfig channels;

    @Test
    void expandsPlaceholdersNextToChatSlots(ServerMock server) {
        var sender = ChatListenerTest.player(server, "Sender");
        MockBukkit.createMockPlugin("PlaceholderAPI");
        var papi = mock(PlaceholderAPIPlugin.class);
        var manager = mock(LocalExpansionManager.class);
        var expansion = mock(PlaceholderExpansion.class);
        when(papi.getLocalExpansionManager()).thenReturn(manager);
        when(manager.getExpansion("player")).thenReturn(expansion);
        when(expansion.onRequest(sender, "world")).thenReturn("overworld");
        try (var api = mockStatic(PlaceholderAPIPlugin.class)) {
            api.when(PlaceholderAPIPlugin::getInstance).thenReturn(papi);
            assertThat(render(server, sender, "hello")).isEqualTo("[Global] Sender[overworld]: hello[overworld]");

            var global = channels.getChannels().get("global");
            try {
                global.put("format", "%1$s[%player_world%]: %2$s[%player_world%]");
                assertThat(render(server, sender, "slots")).isEqualTo("Sender[overworld]: slots[overworld]");
                global.put("format", "{player}[%player_world%]: %2$s[%player_world%]");
                assertThat(render(server, sender, "mixed")).isEqualTo("Sender[overworld]: mixed[overworld]");
            } finally {
                global.remove("format");
            }
        }
    }

    private static String render(ServerMock server, PlayerMock sender, String message) {
        var event = ChatListenerTest.fire(server, sender, message, sender);
        var line = event.renderer().render(sender, sender.displayName(), event.message(), sender);
        return PlainTextComponentSerializer.plainText().serialize(line);
    }
}
