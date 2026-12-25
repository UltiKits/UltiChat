package com.ultikits.plugins.chat.listener;

import com.ultikits.plugins.chat.UltiChat;
import com.ultikits.plugins.chat.config.AutoReplyConfig;
import com.ultikits.plugins.chat.config.ChatConfig;
import com.ultikits.plugins.chat.text.LegacyConfigText;
import com.ultikits.ultitools.annotations.Autowired;
import com.ultikits.ultitools.annotations.Scheduled;
import com.ultikits.ultitools.testkit.UltiToolsTest;
import com.ultikits.ultitools.testkit.config.ConfigOverride;
import com.ultikits.ultitools.testkit.time.TestTime;
import net.kyori.adventure.text.Component;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.ServerMock;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static com.ultikits.plugins.chat.listener.ChatListenerTest.event;
import static com.ultikits.plugins.chat.listener.ChatListenerTest.fire;
import static com.ultikits.plugins.chat.listener.ChatListenerTest.grant;
import static com.ultikits.plugins.chat.listener.ChatListenerTest.player;
import static org.assertj.core.api.Assertions.assertThat;

@UltiToolsTest(value = UltiChat.class, config = {
        @ConfigOverride(module = UltiChat.class, entity = ChatConfig.class, key = "anti-spam.enabled", value = "false"),
        @ConfigOverride(module = UltiChat.class, entity = AutoReplyConfig.class, key = "autoreply.cooldown", value = "5"),
        @ConfigOverride(module = UltiChat.class, entity = AutoReplyConfig.class, key = "autoreply.rules",
                value = "{rules-info: {keyword: rules}, greeting: {keyword: hello, response: ['&aHi {player}', '&bSecond line'], permission: test.reply, commands: ['replyprobe {player}']}, silent: {keyword: quiet, mode: exact}, gaps: {keyword: gaps, response: [~, 'First', ~, 'Last'], commands: [~, 'gapprobe {player}']}, "
                + "numbers: {keyword: numbers, response: ['First', 1, 1.0, 007, yes, 12345678901, '007', 'Last']}, "
                + "steps: {keyword: steps, response: 'Running', commands: ['stepprobe a', 12, true, 'stepprobe b']}}")
})
class AutoReplyListenerTest {
    @Autowired private AutoReplyConfig config;

    @BeforeEach
    @AfterEach
    void clearCooldowns() {
        AutoReplyListener.LAST_REPLY_TIME.clear();
    }

    @Test
    void permittedRuleSendsLiteralLegacyLinesAndDispatchesTheConsoleCommandOnATick(ServerMock server) {
        var sender = player(server, "Tester");
        grant(server, sender, "test.reply", true);
        var arguments = new ArrayList<String>();
        server.getCommandMap().register("test", new Command("replyprobe") {
            @Override
            public boolean execute(CommandSender source, String label, String[] args) {
                assertThat(source).isSameAs(server.getConsoleSender());
                arguments.addAll(List.of(args));
                return true;
            }
        });
        fire(server, sender, "hello everyone", sender);
        assertThat(sender.nextComponentMessage()).isEqualTo(LegacyConfigText.text("&aHi Tester"));
        assertThat(sender.nextComponentMessage()).isEqualTo(LegacyConfigText.text("&bSecond line"));
        assertThat(arguments).isEmpty();
        new TestTime(server).advanceTicks(1);
        assertThat(arguments).containsExactly("Tester");
    }

    @Test
    void ignoresNonMatchesMissingPermissionBypassDisabledAndCancelledEvents(ServerMock server) {
        var sender = player(server, "Tester");
        fire(server, sender, "unrelated", sender);
        fire(server, sender, "hello", sender);
        grant(server, sender, "test.reply", true);
        grant(server, sender, "ultichat.autoreply.bypass", true);
        fire(server, sender, "hello", sender);
        grant(server, sender, "ultichat.autoreply.bypass", false);
        config.setEnabled(false);
        fire(server, sender, "hello", sender);
        config.setEnabled(true);
        var cancelled = event(sender, "hello", Set.of(sender));
        cancelled.setCancelled(true);
        server.getPluginManager().callEvent(cancelled);
        assertThat(sender.nextComponentMessage()).isNull();
        assertThat(AutoReplyListener.LAST_REPLY_TIME).isEmpty();
        fire(server, sender, "quiet", sender);
        assertThat(sender.nextComponentMessage()).isNull();
        assertThat(AutoReplyListener.LAST_REPLY_TIME).containsKey(sender.getUniqueId());
    }

    @Test
    void itemsWithoutContentInAResponseOrCommandListAreSkipped(ServerMock server) {
        assertThat((List<?>) config.getRules().get("gaps").get("response")).as("control: the empty items are loaded")
                .hasSize(4).containsNull();
        var sender = player(server, "Tester");
        var arguments = new ArrayList<String>();
        server.getCommandMap().register("test", new Command("gapprobe") {
            @Override
            public boolean execute(CommandSender source, String label, String[] args) {
                arguments.addAll(List.of(args));
                return true;
            }
        });
        fire(server, sender, "gaps", sender);
        assertThat(sender.nextComponentMessage()).isEqualTo(LegacyConfigText.text("First"));
        assertThat(sender.nextComponentMessage()).isEqualTo(LegacyConfigText.text("Last"));
        assertThat(sender.nextComponentMessage()).isNull();
        new TestTime(server).advanceTicks(1);
        assertThat(arguments).containsExactly("Tester");
        assertThat(AutoReplyListener.LAST_REPLY_TIME).containsKey(sender.getUniqueId());
    }

    /** An unquoted number or yes/no is not a string in YAML; each is used as its text (UltiKits/UltiChat#109). */
    @Test
    void unquotedNumbersInAResponseListAreSentAsText(ServerMock server) {
        assertThat((List<?>) config.getRules().get("numbers").get("response")).as("control: loaded as numbers")
                .hasAtLeastOneElementOfType(Integer.class);
        var sender = player(server, "Tester");
        fire(server, sender, "numbers", sender);
        for (String line : List.of("First", "1", "1.0", "7", "true", "12345678901", "007", "Last")) {
            assertThat(sender.nextComponentMessage()).isEqualTo(LegacyConfigText.text(line));
        }
        assertThat(sender.nextComponentMessage()).isNull();
    }

    @Test
    void unquotedNumbersInACommandListAreRunAsText(ServerMock server) {
        var sender = player(server, "Tester");
        var ran = new ArrayList<String>();
        for (String name : List.of("stepprobe", "12", "true")) {
            server.getCommandMap().register("test", new Command(name) {
                @Override
                public boolean execute(CommandSender source, String label, String[] args) {
                    ran.add(name + String.join("", args));
                    return true;
                }
            });
        }
        fire(server, sender, "steps", sender);
        assertThat(sender.nextComponentMessage()).isEqualTo(LegacyConfigText.text("Running"));
        new TestTime(server).advanceTicks(1);
        assertThat(ran).containsExactly("stepprobea", "12", "true", "stepprobeb");
    }

    @Test
    void cooldownSurvivesReconnectAndDoesNotAffectOtherUuids(ServerMock server) {
        var first = player(server, "First");
        var second = player(server, "Second");
        fire(server, first, "rules", first);
        assertThat(first.nextComponentMessage()).isNotNull();
        assertThat(first.disconnect()).isTrue();
        assertThat(first.reconnect()).isTrue();
        while (first.nextComponentMessage() != null) {
            continue;
        }
        fire(server, first, "rules", first);
        assertThat(first.nextComponentMessage()).isNull();
        fire(server, second, "rules", second);
        assertThat(second.nextComponentMessage()).isNotNull();
    }

    @Test
    void expiredEntryIsRemovedOnReadAndOthersOnlyOnTheFixedSweep(ServerMock server) throws Exception {
        var sender = player(server, "Tester");
        UUID unrelated = UUID.randomUUID();
        long old = System.currentTimeMillis() - AutoReplyConfig.MAX_COOLDOWN_SECONDS * 1000L - 1000;
        AutoReplyListener.LAST_REPLY_TIME.putAll(Map.of(sender.getUniqueId(), old, unrelated, old));
        fire(server, sender, "unmatched", sender);
        assertThat(AutoReplyListener.LAST_REPLY_TIME).containsOnlyKeys(unrelated);
        var schedule = AutoReplyListener.class.getMethod("sweepExpiredEntries").getAnnotation(Scheduled.class);
        assertThat(schedule.period()).isEqualTo(1200);
        var time = new TestTime(server);
        long untilSweep = 1 + Math.floorMod(-org.bukkit.Bukkit.getCurrentTick(), schedule.period());
        time.advanceTicksFor(untilSweep, schedule);
        assertThat(AutoReplyListener.LAST_REPLY_TIME).isEmpty();
        AutoReplyListener.LAST_REPLY_TIME.put(unrelated, old);
        time.advanceTicksFor(1199, schedule);
        assertThat(AutoReplyListener.LAST_REPLY_TIME).containsOnlyKeys(unrelated);
        time.advanceTicksFor(1, schedule);
        assertThat(AutoReplyListener.LAST_REPLY_TIME).isEmpty();
    }
}
