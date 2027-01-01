package com.ultikits.plugins.chat.listener;

import com.ultikits.plugins.chat.UltiChat;
import com.ultikits.plugins.chat.config.AnnouncementConfig;
import com.ultikits.plugins.chat.config.AutoReplyConfig;
import com.ultikits.plugins.chat.config.ChatConfig;
import com.ultikits.plugins.chat.service.AutoReplyService;
import com.ultikits.plugins.chat.text.LegacyConfigText;
import com.ultikits.plugins.chat.utils.ChatTestHelper;
import com.ultikits.ultitools.annotations.Autowired;
import com.ultikits.ultitools.annotations.Scheduled;
import com.ultikits.ultitools.scheduling.Scheduler;
import com.ultikits.ultitools.scheduling.TaskContext;
import com.ultikits.ultitools.testkit.UltiToolsTest;
import com.ultikits.ultitools.testkit.config.ConfigOverride;
import com.ultikits.ultitools.testkit.time.TestTime;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockbukkit.mockbukkit.ServerMock;
import org.mockbukkit.mockbukkit.entity.PlayerMock;
import org.mockito.ArgumentCaptor;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Stream;

import static com.ultikits.plugins.chat.listener.ChatListenerTest.event;
import static com.ultikits.plugins.chat.listener.ChatListenerTest.fire;
import static com.ultikits.plugins.chat.listener.ChatListenerTest.grant;
import static com.ultikits.plugins.chat.listener.ChatListenerTest.player;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@UltiToolsTest(value = UltiChat.class, config = {
        @ConfigOverride(module = UltiChat.class, entity = ChatConfig.class, key = "anti-spam.enabled", value = "false"),
        @ConfigOverride(module = UltiChat.class, entity = AnnouncementConfig.class, key = "announcements.chat.enabled", value = "false"),
        @ConfigOverride(module = UltiChat.class, entity = AutoReplyConfig.class, key = "autoreply.cooldown", value = "5"),
        @ConfigOverride(module = UltiChat.class, entity = AutoReplyConfig.class, key = "autoreply.rules",
                value = "{rules-info: {keyword: rules}, greeting: {keyword: hello, response: ['&aHi {player}', '&bSecond line'], permission: test.reply, commands: ['replyprobe {player}']}, silent: {keyword: quiet, mode: exact}, gaps: {keyword: gaps, response: [~, 'First', ~, 'Last'], commands: [~, 'gapprobe {player}']}, "
                + "numbers: {keyword: numbers, response: ['First', 1, 1.0, 007, yes, 12345678901, '007', 'Last']}, "
                + "steps: {keyword: steps, response: 'Running', commands: ['stepprobe a', 12, true, 'stepprobe b']}, "
                + "colonmiddle: {keyword: middlecolon, response: [First, {Note: hi}, [nested], Last], commands: ['probe a', {probe hi: there}, [probe c], 'probe b']}, "
                + "colonfirst: {keyword: firstcolon, response: [{Note: hi}, Last], commands: ['probe a']}, "
                + "colonwhole: {keyword: wholecolon, response: {Note: hi}, commands: {probe hi: there}}, "
                + "only: {keyword: onlycmd, commands: probe alone}, "
                + "single: {keyword: onevalue, response: Running, commands: '  probe {player}  '}, "
                + "singlelines: {keyword: twolines, response: Running, commands: \"probe a\\nprobe b\\n\"}, "
                + "singlenumber: {keyword: onenumber, response: 5, commands: 12}, "
                + "singleyes: {keyword: oneyes, response: Running, commands: yes}, "
                + "blank: {keyword: novalue, response: Running, commands: '   '}}")
})
class AutoReplyListenerTest {
    @Autowired private AutoReplyConfig config;
    @Autowired private AutoReplyService autoReplyService;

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
                sender.sendMessage(Component.text("command output"));
                arguments.addAll(List.of(args));
                return true;
            }
        });
        fire(server, sender, "hello everyone", sender);
        assertThat(AutoReplyListener.LAST_REPLY_TIME).containsKey(sender.getUniqueId());
        fire(server, sender, "hello again", sender);
        assertThat(sender.nextComponentMessage()).isNull();
        var time = new TestTime(server);
        time.advanceTicks(1);
        assertThat(sender.nextComponentMessage()).isNull();
        assertThat(arguments).isEmpty();
        time.advanceTicks(1);
        assertThat(sender.nextComponentMessage()).isEqualTo(LegacyConfigText.text("&aHi Tester"));
        assertThat(sender.nextComponentMessage()).isEqualTo(LegacyConfigText.text("&bSecond line"));
        assertThat(sender.nextComponentMessage()).isEqualTo(Component.text("command output"));
        assertThat(sender.nextComponentMessage()).isNull();
        assertThat(arguments).containsExactly("Tester");
    }

    @Test
    void commandOnlyRuleStillRuns(ServerMock server) {
        var sender = player(server, "Tester");
        assertThat(commandsRunBy(server, sender, "onlycmd")).containsExactly("probe alone");
        assertThat(received(sender)).isEmpty();
    }

    @Test
    void disconnectSkipsReplyButKeepsTheMatchedCommand(ServerMock server) {
        var sender = player(server, "Tester");
        var ran = new ArrayList<String>();
        server.getCommandMap().register("test", new Command("probe") {
            @Override
            public boolean execute(CommandSender source, String label, String[] args) {
                ran.addAll(List.of(args));
                return true;
            }
        });
        fire(server, sender, "onevalue", sender);
        assertThat(sender.disconnect()).isTrue();
        new TestTime(server).advanceTicks(2);
        assertThat(received(sender)).doesNotContain(LegacyConfigText.text("Running"));
        assertThat(ran).containsExactly("Tester");
    }

    @Test
    void failedSendStillRunsCommand(ServerMock server) throws Exception {
        var sender = mock(Player.class);
        var task = pendingReply(sender, "onevalue");
        var failure = new IllegalStateException("send failed");
        doThrow(failure).when(sender).sendMessage(LegacyConfigText.text("Running"));
        var console = server.getConsoleSender();
        try (var bukkit = mockStatic(Bukkit.class)) {
            bukkit.when(() -> Bukkit.getPlayer(sender.getUniqueId())).thenReturn(sender);
            bukkit.when(Bukkit::getConsoleSender).thenReturn(console);
            assertThatThrownBy(task::run).isSameAs(failure);
            bukkit.verify(() -> Bukkit.dispatchCommand(console, "probe Tester"));
        }
    }

    @Test
    void replacementSessionDoesNotReceivePendingReply(ServerMock server) throws Exception {
        var sender = mock(Player.class);
        var task = pendingReply(sender, "novalue");
        // Model a UUID-based online check that becomes true again after reconnect.
        when(sender.isOnline()).thenReturn(true);
        var replacement = new PlayerMock(server, sender.getName(), sender.getUniqueId());
        server.addPlayer(replacement);
        try {
            assertThat(Bukkit.getPlayer(sender.getUniqueId())).isSameAs(replacement);
            task.run();
            verify(sender, never()).sendMessage(LegacyConfigText.text("Running"));
            assertThat(received(replacement)).doesNotContain(LegacyConfigText.text("Running"));
        } finally {
            replacement.disconnect();
        }
    }

    private Runnable pendingReply(Player sender, String keyword) throws Exception {
        when(sender.getUniqueId()).thenReturn(UUID.randomUUID());
        when(sender.getName()).thenReturn("Tester");
        var scheduler = mock(Scheduler.class);
        var global = mock(TaskContext.class);
        when(scheduler.global()).thenReturn(global);
        var listener = new AutoReplyListener();
        ChatTestHelper.setField(listener, "config", config);
        ChatTestHelper.setField(listener, "autoReplyService", autoReplyService);
        ChatTestHelper.setField(listener, "scheduler", scheduler);
        listener.onPlayerChat(event(sender, keyword, Set.of(sender)));
        var task = ArgumentCaptor.forClass(Runnable.class);
        verify(global).runLater(eq(2L), task.capture());
        return task.getValue();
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
        new TestTime(server).advanceTicks(2);
        assertThat(sender.nextComponentMessage()).isNull();
        assertThat(AutoReplyListener.LAST_REPLY_TIME).isEmpty();
        fire(server, sender, "quiet", sender);
        new TestTime(server).advanceTicks(2);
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
        new TestTime(server).advanceTicks(2);
        assertThat(sender.nextComponentMessage()).isEqualTo(LegacyConfigText.text("First"));
        assertThat(sender.nextComponentMessage()).isEqualTo(LegacyConfigText.text("Last"));
        assertThat(sender.nextComponentMessage()).isNull();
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
        new TestTime(server).advanceTicks(2);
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
        new TestTime(server).advanceTicks(2);
        assertThat(sender.nextComponentMessage()).isEqualTo(LegacyConfigText.text("Running"));
        assertThat(ran).containsExactly("stepprobea", "12", "true", "stepprobeb");
    }

    /** Sends {@code message}, advances two ticks and returns every {@code probe}, {@code 12} or {@code true} command run. */
    private List<String> commandsRunBy(ServerMock server, PlayerMock sender, String message) {
        var ran = new ArrayList<String>();
        for (String name : List.of("probe", "12", "true")) {
            var command = new Command(name) {
                @Override
                public boolean execute(CommandSender source, String label, String[] args) {
                    assertThat(source).isSameAs(server.getConsoleSender());
                    ran.add(String.join(" ", name, String.join(" ", args)).strip());
                    return true;
                }
            };
            server.getCommandMap().getKnownCommands().put(name, command);
        }
        fire(server, sender, message, sender);
        new TestTime(server).advanceTicks(2);
        List.of("probe", "12", "true").forEach(server.getCommandMap().getKnownCommands()::remove);
        return ran;
    }

    private static List<Component> received(PlayerMock player) {
        var lines = new ArrayList<Component>();
        for (Component line = player.nextComponentMessage(); line != null; line = player.nextComponentMessage()) {
            lines.add(line);
        }
        return lines;
    }

    /** Unquoted {@code Note: hi} is a map in YAML, not text; it must not stop the items after it (UltiKits/UltiChat#116). */
    @ParameterizedTest
    @CsvSource({"middlecolon, First|Last, probe a|probe b", "firstcolon, Last, probe a"})
    void itemsThatAreNotTextAreSkippedAndTheRestIsSentAndRun(String message, String lines, String commands,
                                                           ServerMock server) {
        assertThat((List<?>) config.getRules().get("colonmiddle").get("commands")).as("control: loaded as a map")
                .hasAtLeastOneElementOfType(Map.class);
        var sender = player(server, "Tester");
        assertThat(commandsRunBy(server, sender, message)).containsExactly(commands.split("\\|"));
        assertThat(received(sender)).containsExactlyElementsOf(
                Stream.of(lines.split("\\|")).map(LegacyConfigText::text).toList());
        assertThat(AutoReplyListener.LAST_REPLY_TIME).containsKey(sender.getUniqueId());
        assertThat(commandsRunBy(server, sender, message)).as("on cooldown").isEmpty();
        assertThat(received(sender)).as("on cooldown").isEmpty();
    }

    @Test
    void aValueThatIsAMapIsNeitherSentNorRun(ServerMock server) {
        var sender = player(server, "Tester");
        assertThat(commandsRunBy(server, sender, "wholecolon")).isEmpty();
        assertThat(received(sender)).isEmpty();
        assertThat(AutoReplyListener.LAST_REPLY_TIME).containsKey(sender.getUniqueId());
    }

    /** A single value in {@code commands} runs as one command, as one in {@code response} is sent (UltiKits/UltiChat#117). */
    @ParameterizedTest
    @CsvSource({"onevalue, probe Tester, Running", "onenumber, 12, 5", "oneyes, true, Running"})
    void aSingleValueInCommandsRunsOnce(String message, String command, String line, ServerMock server) {
        var sender = player(server, "Tester");
        assertThat(commandsRunBy(server, sender, message)).containsExactly(command);
        assertThat(received(sender)).containsExactly(LegacyConfigText.text(line));
    }

    @Test
    void aSingleValueWithTwoLinesIsStillOneCommand(ServerMock server) {
        var dispatched = autoReplyService.getCommands(config.getRules().get("singlelines"));
        assertThat(dispatched).containsExactly("probe a\nprobe b");
    }

    @Test
    void aBlankSingleValueInCommandsRunsNothing(ServerMock server) {
        assertThat(autoReplyService.getCommands(config.getRules().get("blank"))).isEmpty();
        var sender = player(server, "Tester");
        assertThat(commandsRunBy(server, sender, "novalue")).isEmpty();
        assertThat(received(sender)).containsExactly(LegacyConfigText.text("Running"));
    }

    @Test
    void cooldownSurvivesReconnectAndDoesNotAffectOtherUuids(ServerMock server) {
        var first = player(server, "First");
        var second = player(server, "Second");
        fire(server, first, "rules", first);
        new TestTime(server).advanceTicks(2);
        assertThat(first.nextComponentMessage()).isNotNull();
        assertThat(first.disconnect()).isTrue();
        assertThat(first.reconnect()).isTrue();
        while (first.nextComponentMessage() != null) {
            continue;
        }
        fire(server, first, "rules", first);
        new TestTime(server).advanceTicks(2);
        assertThat(first.nextComponentMessage()).isNull();
        fire(server, second, "rules", second);
        new TestTime(server).advanceTicks(2);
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
