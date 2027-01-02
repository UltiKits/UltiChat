package com.ultikits.plugins.chat.commands;

import com.ultikits.plugins.chat.UltiChat;
import com.ultikits.ultitools.annotations.Autowired;
import com.ultikits.ultitools.testkit.UltiToolsTest;
import com.ultikits.ultitools.testkit.text.MessageAssertions;
import com.ultikits.ultitools.text.Messages;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.ServerMock;

import java.util.Locale;

import static org.assertj.core.api.Assertions.assertThat;

@UltiToolsTest(UltiChat.class)
class CommandTextLanguageTest {
    @Autowired private Messages messages;

    @Test
    void helpUsesEachPlayersLanguageOnTheSameServer(ServerMock server) {
        var chinese = server.addPlayer("Chinese");
        var english = server.addPlayer("English");
        chinese.setOp(true);
        english.setOp(true);
        chinese.setLocale(Locale.SIMPLIFIED_CHINESE);
        english.setLocale(Locale.ENGLISH);
        for (var player : new org.mockbukkit.mockbukkit.entity.PlayerMock[]{chinese, english}) {
            while (player.nextComponentMessage() != null) {
                continue;
            }
            assertThat(server.dispatchCommand(player, "ch help")).isTrue();
            var text = new MessageAssertions(messages);
            text.assertMessage(player, messages.key("chat.help.channel.header"));
            text.assertMessage(player, messages.key("chat.help.channel.open"));
            text.assertMessage(player, messages.key("chat.help.channel.list"));
            text.assertMessage(player, messages.key("chat.help.channel.switch"));
            assertThat(server.dispatchCommand(player, "uchat help")).isTrue();
            text.assertMessage(player, messages.key("chat.help.admin.header"));
            text.assertMessage(player, messages.key("chat.help.admin.reload"));
            text.assertMessage(player, messages.key("chat.help.admin.autoreply.list"));
            text.assertMessage(player, messages.key("chat.help.admin.autoreply.add"));
            text.assertMessage(player, messages.key("chat.help.admin.autoreply.setkeyword"));
            text.assertMessage(player, messages.key("chat.help.admin.autoreply.remove"));
        }
        assertThat(messages.render(messages.key("chat.help.admin.header"), chinese))
                .isNotEqualTo(messages.render(messages.key("chat.help.admin.header"), english));
    }
}
