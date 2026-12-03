package com.ultikits.plugins.chat.listener;

import com.ultikits.plugins.chat.UltiChat;
import com.ultikits.plugins.chat.config.ChatConfig;
import com.ultikits.plugins.chat.service.AntiSpamService;
import com.ultikits.plugins.chat.utils.ChatTestHelper;
import com.ultikits.ultitools.annotations.Autowired;
import com.ultikits.ultitools.testkit.UltiToolsTest;
import com.ultikits.ultitools.testkit.config.ConfigOverride;
import com.ultikits.ultitools.testkit.text.MessageAssertions;
import com.ultikits.ultitools.text.Arg;
import com.ultikits.ultitools.text.Messages;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.ServerMock;
import org.mockbukkit.mockbukkit.entity.PlayerMock;

import java.util.function.LongSupplier;
import java.util.concurrent.atomic.AtomicLong;

import static com.ultikits.plugins.chat.listener.ChatListenerTest.fire;
import static com.ultikits.plugins.chat.listener.ChatListenerTest.grant;
import static com.ultikits.plugins.chat.listener.ChatListenerTest.player;
import static org.assertj.core.api.Assertions.assertThat;

@UltiToolsTest(value = UltiChat.class, config = {
        @ConfigOverride(module = UltiChat.class, entity = ChatConfig.class, key = "anti-spam.auto-mute.enabled", value = "true"),
        @ConfigOverride(module = UltiChat.class, entity = ChatConfig.class, key = "anti-spam.auto-mute.duration", value = "5"),
        @ConfigOverride(module = UltiChat.class, entity = ChatConfig.class, key = "anti-spam.cooldown", value = "0")
})
class AutoMuteListenerTest {
    @Autowired private AntiSpamService service;
    @Autowired private Messages messages;

    @Test
    void realChatRegistrationRefusesThresholdAndNextMessageBeforeAnyAutoReply(ServerMock server) {
        var player = player(server, "Offender");
        triggerMute(server, player);
        assertThat(fire(server, player, "rules", player).isCancelled()).isTrue();
        new MessageAssertions(messages).assertMessage(player, messages.key("chat.spam.auto.mute.remaining"), Arg.number("seconds", 5));
        assertThat(player.nextComponentMessage()).isNull();
    }

    @Test
    void reconnectAndBypassDoNotEraseTheExistingDeadline(ServerMock server) throws Exception {
        var now = new AtomicLong(10_000);
        ChatTestHelper.setField(service, "clock", (LongSupplier) now::get);
        var player = player(server, "Offender");
        grant(server, player, "ultichat.spam.bypass", true);
        assertThat(fire(server, player, "IGNORED CAPS", player).isCancelled()).isFalse();
        grant(server, player, "ultichat.spam.bypass", false);
        triggerMute(server, player);
        assertThat(player.disconnect()).isTrue();
        assertThat(player.reconnect()).isTrue();
        grant(server, player, "ultichat.spam.bypass", true);
        assertThat(fire(server, player, "allowed during bypass", player).isCancelled()).isFalse();
        grant(server, player, "ultichat.spam.bypass", false);
        assertThat(fire(server, player, "still muted after bypass", player).isCancelled()).isTrue();
        now.addAndGet(5000);
        assertThat(fire(server, player, "allowed when the mute expires", player).isCancelled()).isFalse();
    }

    private void triggerMute(ServerMock server, PlayerMock player) {
        for (String line : new String[]{"FIRST CAPS", "SECOND CAPS"}) {
            assertThat(fire(server, player, line, player).isCancelled()).isTrue();
            new MessageAssertions(messages).assertMessage(player, messages.key("chat.spam.caps"));
        }
        assertThat(fire(server, player, "THIRD CAPS", player).isCancelled()).isTrue();
        new MessageAssertions(messages).assertMessage(player, messages.key("chat.spam.auto.muted"), Arg.number("seconds", 5));
    }
}
