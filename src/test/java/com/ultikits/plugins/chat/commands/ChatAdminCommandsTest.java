package com.ultikits.plugins.chat.commands;

import com.ultikits.plugins.chat.UltiChat;
import com.ultikits.plugins.chat.config.AutoReplyConfig;
import com.ultikits.plugins.chat.service.AutoReplyService;
import com.ultikits.plugins.chat.text.LegacyConfigText;
import com.ultikits.plugins.chat.utils.ChatTestHelper;
import com.ultikits.ultitools.abstracts.ReloadReport;
import com.ultikits.ultitools.abstracts.UltiToolsPlugin;
import com.ultikits.ultitools.annotations.Autowired;
import com.ultikits.ultitools.config.EntryPresence;
import com.ultikits.ultitools.interfaces.impl.logger.PluginLogger;
import com.ultikits.ultitools.testkit.UltiToolsTest;
import com.ultikits.ultitools.testkit.text.MessageAssertions;
import com.ultikits.ultitools.text.Arg;
import com.ultikits.ultitools.text.Messages;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockbukkit.mockbukkit.ServerMock;
import org.mockbukkit.mockbukkit.entity.PlayerMock;
import org.mockito.stubbing.Answer;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

@UltiToolsTest(UltiChat.class)
class ChatAdminCommandsTest {
    @Autowired private Messages messages;
    @Autowired private AutoReplyService replies;
    private PlayerMock operator;
    private Path rulesPath;
    private String originalRules;

    @BeforeEach
    void prepareOperator(ServerMock server) throws Exception {
        rulesPath = server.getPluginManager().getPlugin("UltiTools").getDataFolder().toPath()
                .resolve("pluginConfig/UltiTools-Chat/config/autoreply.yml");
        originalRules = Files.readString(rulesPath);
        operator = server.addPlayer();
        operator.setLocale(Locale.ENGLISH);
        operator.setOp(true);
        while (operator.nextComponentMessage() != null) {
            continue;
        }
    }

    @AfterEach
    void restoreRules(ServerMock server) throws Exception {
        Files.writeString(rulesPath, originalRules);
        assertThat(server.dispatchCommand(server.getConsoleSender(), "uchat reload")).isTrue();
    }

    @Test
    void commandsKeepSentencesAndPersistOnlyTheNamedRule(ServerMock server) {
        run(server, "autoreply add welcome Welcome to the server");
        reply("chat.autoreply.added", Arg.string("rule", "welcome"));
        run(server, "autoreply setkeyword welcome server information");
        reply("chat.autoreply.keyword.set", Arg.string("rule", "welcome"),
                Arg.component("keyword", LegacyConfigText.text("server information")));
        run(server, "reload");
        reply("chat.config.reloaded");
        assertThat(replies.getRules().get("welcome")).containsEntry("keyword", "server information")
                .containsEntry("response", "Welcome to the server");
        run(server, "autoreply remove welcome");
        reply("chat.autoreply.removed", Arg.string("rule", "welcome"));
        run(server, "reload");
        reply("chat.config.reloaded");
        assertThat(replies.getRules()).containsKeys("server-ip", "rules-info").doesNotContainKey("welcome");
    }

    @ParameterizedTest
    @ValueSource(strings = {"", " "})
    void aMissingKeywordOrReplyIsRefusedWithTheUsage(String rest, ServerMock server) throws Exception {
        String before = Files.readString(rulesPath);
        run(server, "autoreply setkeyword server-ip" + rest);
        reply("chat.autoreply.keyword.missing");
        reply("chat.help.admin.autoreply.setkeyword");
        run(server, "autoreply add silent" + rest);
        reply("chat.autoreply.response.missing");
        reply("chat.help.admin.autoreply.add");
        assertThat(operator.nextComponentMessage()).isNull();
        assertThat(replies.getRules().get("server-ip").get("keyword")).isEqualTo("server IP");
        assertThat(replies.getRules()).doesNotContainKey("silent");
        assertThat(Files.readString(rulesPath)).isEqualTo(before);
    }

    @Test
    void bareCommandShowsTheHelpOnly(ServerMock server) {
        run(server, "");
        reply("chat.help.admin.header");
        reply("chat.help.admin.reload");
        reply("chat.help.admin.autoreply.list");
        reply("chat.help.admin.autoreply.add");
        reply("chat.help.admin.autoreply.setkeyword");
        reply("chat.help.admin.autoreply.remove");
        assertThat(operator.nextComponentMessage()).isNull();
    }

    @Test
    void rejectsDottedDuplicateAndMissingNames(ServerMock server) {
        run(server, "autoreply add play.example hi");
        reply("chat.autoreply.invalid.name", Arg.string("rule", "play.example"));
        run(server, "autoreply add server-ip another answer");
        reply("chat.autoreply.exists", Arg.string("rule", "server-ip"));
        run(server, "autoreply setkeyword absent something");
        reply("chat.autoreply.not.found", Arg.string("rule", "absent"));
        run(server, "autoreply remove absent");
        reply("chat.autoreply.not.found", Arg.string("rule", "absent"));
        assertThat(replies.getRules()).doesNotContainKeys("play.example", "play", "absent");
    }

    @Test
    void listsLiteralMiniMessageLikeValuesWithoutReparsingThem(ServerMock server) {
        run(server, "autoreply add example <green>literal");
        reply("chat.autoreply.added", Arg.string("rule", "example"));
        run(server, "autoreply setkeyword example <response>");
        reply("chat.autoreply.keyword.set", Arg.string("rule", "example"),
                Arg.component("keyword", LegacyConfigText.text("<response>")));
        run(server, "autoreply list");
        reply("chat.autoreply.list.header");
        for (var entry : replies.getRules().entrySet()) {
            var rule = entry.getValue();
            reply("chat.autoreply.list.entry", Arg.string("rule", entry.getKey()),
                    Arg.component("keyword", LegacyConfigText.text(String.valueOf(rule.get("keyword")))),
                    Arg.string("mode", String.valueOf(rule.getOrDefault("mode", "contains"))),
                    Arg.component("response", LegacyConfigText.text(String.valueOf(rule.get("response")))));
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"foo: ~", "foo:"})
    void anEntryWithoutContentIsNamedAndTheOtherRulesAreStillListed(String entry, ServerMock server) throws Exception {
        Files.writeString(rulesPath, "autoreply:\n  enabled: true\n  cooldown: 10\n  rules:\n    " + entry
                + "\n    last:\n      keyword: later\n      response: Still listed\n");
        run(server, "reload");
        reply("chat.config.reloaded");
        assertThat(replies.getRules()).as("control: the entry is loaded without content").containsEntry("foo", null);

        run(server, "autoreply list");
        reply("chat.autoreply.list.header");
        reply("chat.autoreply.list.no.content", Arg.string("rule", "foo"));
        reply("chat.autoreply.list.entry", Arg.string("rule", "last"),
                Arg.component("keyword", LegacyConfigText.text("later")), Arg.string("mode", "contains"),
                Arg.component("response", LegacyConfigText.text("Still listed")));
        assertThat(operator.nextComponentMessage()).isNull();

        // Read after the reload, which writes the generated comments into the file
        String loaded = Files.readString(rulesPath);
        run(server, "autoreply add foo hi");
        reply("chat.autoreply.exists", Arg.string("rule", "foo"));
        run(server, "autoreply setkeyword foo hi");
        reply("chat.autoreply.not.found", Arg.string("rule", "foo"));
        assertThat(Files.readString(rulesPath)).isEqualTo(loaded);
        run(server, "autoreply remove foo");
        reply("chat.autoreply.removed", Arg.string("rule", "foo"));
        run(server, "reload");
        reply("chat.config.reloaded");
        assertThat(replies.getRules()).containsOnlyKeys("last");
    }

    @Test
    void handAddedRuleIsNotOverwrittenAndHandDeletedRuleIsNotRecreated(ServerMock server) throws Exception {
        Path path = rulesPath;
        var yaml = org.bukkit.configuration.file.YamlConfiguration.loadConfiguration(path.toFile());
        yaml.set("autoreply.rules.manual.keyword", "manual");
        yaml.set("autoreply.rules.manual.response", "added by hand");
        yaml.set("autoreply.rules.rules-info", null);
        yaml.save(path.toFile());
        String edited = Files.readString(path);
        run(server, "autoreply add manual replacement");
        reply("chat.autoreply.exists", Arg.string("rule", "manual"));
        run(server, "autoreply setkeyword rules-info replacement");
        reply("chat.autoreply.not.in.file", Arg.string("rule", "rules-info"));
        assertThat(Files.readString(path)).isEqualTo(edited);
    }

    @Test
    void partialReloadNamesAllReasonsWithoutParsingThemAsMarkup() throws Exception {
        var plugin = mock(UltiToolsPlugin.class);
        var report = new ReloadReport();
        report.partial("chat.yml: &aGREEN <red>{0}");
        report.partial("channels.yml: &Bblue");
        when(plugin.reloadWithReport()).thenReturn(report);

        commands(plugin, replies).onReload(operator);

        reply("chat.config.reload.partial", Arg.string("details", "chat.yml: &aGREEN <red>{0}; channels.yml: &Bblue"));
        assertThat(operator.nextComponentMessage()).isNull();
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "chat.yml: &aGREEN <red>{0}"})
    void failedReloadReportsLiteralCauseOrExceptionType(String cause) throws Exception {
        var plugin = mock(UltiToolsPlugin.class);
        when(plugin.reloadWithReport()).thenThrow(new IllegalStateException(cause.isEmpty() ? null : cause));

        commands(plugin, replies).onReload(operator);

        reply("chat.config.reload.failed", Arg.string("cause", cause.isEmpty() ? "IllegalStateException" : cause));
        assertThat(operator.nextComponentMessage()).isNull();
    }

    @ParameterizedTest
    @ValueSource(strings = {"add", "keyword", "remove"})
    void panelReplacementDuringSaveNeverReportsSuccess(String action) throws Exception {
        var config = spy(new AutoReplyConfig());
        config.setRules(initialRules());
        var replacement = new LinkedHashMap<String, Map<String, Object>>();
        replacement.put("from-panel", Map.of("keyword", "panel", "response", "From the panel"));
        interceptSave(config, invocation -> {
            config.setRules(replacement);
            return null;
        });

        runMutation(commands(mock(UltiToolsPlugin.class), withConfig(config)), action);

        reply("chat.autoreply.not.applied", Arg.string("rule", mutationTarget(action)));
        assertThat(operator.nextComponentMessage()).isNull();
        assertThat(config.getRules()).isSameAs(replacement).containsOnlyKeys("from-panel");
    }

    @ParameterizedTest
    @ValueSource(strings = {"add", "keyword", "remove"})
    void failedRuleSaveRollsBackAndLogsTheThrowableWithoutLeakingItToChat(String action) throws Exception {
        var config = spy(new AutoReplyConfig());
        config.setRules(initialRules());
        var failure = new IOException("private YAML path");
        interceptSave(config, invocation -> { throw failure; });
        var plugin = mock(UltiToolsPlugin.class);
        var logger = mock(PluginLogger.class);
        when(plugin.getLogger()).thenReturn(logger);

        runMutation(commands(plugin, withConfig(config)), action);

        String target = mutationTarget(action);
        reply("chat.autoreply.save.failed", Arg.string("rule", target));
        assertThat(operator.nextComponentMessage()).isNull();
        assertThat(config.getRules()).isEqualTo(initialRules());
        verify(logger).error(same(failure), contains("config/autoreply.yml"));
    }

    private ChatAdminCommands commands(UltiToolsPlugin plugin, AutoReplyService service) throws Exception {
        ChatAdminCommands commands = new ChatAdminCommands(plugin, service);
        ChatTestHelper.setField(commands, "messages", messages);
        return commands;
    }

    private static AutoReplyService withConfig(AutoReplyConfig config) throws Exception {
        AutoReplyService service = new AutoReplyService();
        ChatTestHelper.setField(service, "config", config);
        return service;
    }

    private static Map<String, Map<String, Object>> initialRules() {
        var rules = new LinkedHashMap<String, Map<String, Object>>();
        rules.put("existing", new LinkedHashMap<>(Map.of("keyword", "old", "response", "Old")));
        return rules;
    }

    private static void interceptSave(AutoReplyConfig config, Answer<?> answer) throws IOException {
        doAnswer(answer).when(config).saveOperatorMapEntry(anyString(), any(String[].class));
        doAnswer(answer).when(config).saveOperatorMapEntry(any(EntryPresence.class), anyString(), any(String[].class));
    }

    private static String mutationTarget(String action) {
        return action.equals("add") ? "greet" : "existing";
    }

    private void runMutation(ChatAdminCommands commands, String action) {
        String target = mutationTarget(action);
        switch (action) {
            case "add" -> commands.onAutoReplyAdd(operator, target, new String[]{"Hello"});
            case "keyword" -> commands.onAutoReplySetKeyword(operator, target, new String[]{"new", "keyword"});
            case "remove" -> commands.onAutoReplyRemove(operator, target);
            default -> throw new AssertionError(action);
        }
    }

    private void run(ServerMock server, String arguments) {
        assertThat(server.dispatchCommand(operator, "uchat " + arguments)).isTrue();
    }

    private void reply(String key, Arg... args) {
        new MessageAssertions(messages).assertMessage(operator, messages.key(key), args);
    }
}
