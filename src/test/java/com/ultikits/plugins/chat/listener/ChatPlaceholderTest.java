package com.ultikits.plugins.chat.listener;

import com.ultikits.plugins.chat.UltiChat;
import com.ultikits.plugins.chat.config.ChatConfig;
import com.ultikits.ultitools.testkit.UltiToolsTest;
import com.ultikits.ultitools.testkit.config.ConfigOverride;
import me.clip.placeholderapi.PlaceholderAPIPlugin;
import me.clip.placeholderapi.expansion.PlaceholderExpansion;
import me.clip.placeholderapi.expansion.manager.LocalExpansionManager;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.MockBukkit;
import org.mockbukkit.mockbukkit.ServerMock;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.when;

@UltiToolsTest(value = UltiChat.class, config = @ConfigOverride(module = UltiChat.class, entity = ChatConfig.class,
        key = "chat.format", value = "'{player}[%player_world%]: {message}[%player_world%]'"))
class ChatPlaceholderTest {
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
            var event = ChatListenerTest.fire(server, sender, "hello", sender);
            var line = event.renderer().render(sender, sender.displayName(), event.message(), sender);
            assertThat(PlainTextComponentSerializer.plainText().serialize(line))
                    .isEqualTo("[Global] Sender[overworld]: hello[overworld]");
        }
    }
}
