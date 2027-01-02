package com.ultikits.plugins.chat;

import com.ultikits.plugins.chat.config.ChatConfig;
import com.ultikits.plugins.chat.service.AntiSpamService;
import com.ultikits.plugins.chat.service.AutoReplyService;
import com.ultikits.plugins.chat.service.ChannelService;
import com.ultikits.plugins.chat.text.ChatText;
import com.ultikits.plugins.chat.text.LegacyConfigText;
import com.ultikits.ultitools.UltiTools;
import com.ultikits.ultitools.annotations.Autowired;
import com.ultikits.ultitools.testkit.UltiToolsTest;
import com.ultikits.ultitools.testkit.config.ConfigOverride;
import com.ultikits.ultitools.testkit.text.MessageAssertions;
import com.ultikits.ultitools.text.Arg;
import com.ultikits.ultitools.text.LocaleResolver;
import com.ultikits.ultitools.text.Messages;
import com.ultikits.ultitools.text.internal.ConfiguredLocaleResolver;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.AfterAllCallback;
import org.junit.jupiter.api.extension.BeforeAllCallback;
import org.junit.jupiter.api.extension.BeforeEachCallback;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.extension.ExtensionContext;
import org.junit.jupiter.api.extension.ParameterContext;
import org.junit.jupiter.api.extension.ParameterResolver;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockbukkit.mockbukkit.ServerMock;
import org.mockbukkit.mockbukkit.entity.PlayerMock;

import java.io.File;
import java.io.IOException;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.logging.Handler;
import java.util.logging.Level;
import java.util.logging.LogManager;
import java.util.logging.LogRecord;
import java.util.logging.Logger;

import static org.assertj.core.api.Assertions.assertThat;

@ExtendWith(UltiChatWarningLog.class)
@UltiToolsTest(value = UltiChat.class, config = {
        @ConfigOverride(module = UltiChat.class, entity = ChatConfig.class, key = "anti-spam.cooldown", value = "0"),
        @ConfigOverride(module = UltiChat.class, entity = ChatConfig.class, key = "anti-spam.auto-mute.enabled", value = "true")
})
class UltiChatTest {
    @Autowired private UltiChat module;
    @Autowired private Messages messages;
    @Autowired private LocaleResolver locales;
    @Autowired private ChannelService channels;
    @Autowired private AntiSpamService antiSpam;
    @Autowired private AutoReplyService autoReplies;

    private final Map<Path, String> originalFiles = new LinkedHashMap<>();
    private PlayerMock operator;

    @BeforeEach
    void setUp(ServerMock server) throws IOException {
        forceLanguage("en");
        operator = server.addPlayer();
        operator.setOp(true);
        operator.setLocale(Locale.ENGLISH);
        while (operator.nextComponentMessage() != null) {
            continue;
        }
    }

    @AfterEach
    void restoreFiles(ServerMock server) throws IOException {
        operator.disconnect();
        for (var entry : originalFiles.entrySet()) {
            Files.writeString(entry.getKey(), entry.getValue());
        }
        if (!originalFiles.isEmpty()) {
            assertThat(server.dispatchCommand(server.getConsoleSender(), "uchat reload")).isTrue();
        }
    }

    private void forceLanguage(String code) throws IOException {
        var framework = UltiTools.getInstance();
        framework.getConfig().set("language", code);
        framework.getConfig().save(new File(framework.getDataFolder(), "config.yml"));
        ((ConfiguredLocaleResolver) locales).reload();
    }

    private File file(String name) {
        return module.operatorConfigFile("config/" + name + ".yml");
    }

    private void edit(String name, String key, Object value) throws IOException {
        File file = file(name);
        if (!originalFiles.containsKey(file.toPath())) {
            originalFiles.put(file.toPath(), Files.readString(file.toPath()));
        }
        var yaml = YamlConfiguration.loadConfiguration(file);
        yaml.set(key, value);
        yaml.save(file);
    }

    private void reload(ServerMock server) {
        assertThat(server.dispatchCommand(operator, "uchat reload")).isTrue();
        new MessageAssertions(messages).assertMessage(operator, messages.key("chat.config.reloaded"));
    }

    private List<String> reloadLogs(ServerMock server, UltiChatWarningLog logs) {
        int start = logs.size();
        reload(server);
        return logs.since(start);
    }

    private String warningReply() {
        var warning = operator.nextComponentMessage();
        assertThat(warning).as("a second, yellow warning message after reload success").isNotNull();
        assertThat(operator.nextComponentMessage()).isNull();
        return LegacyComponentSerializer.legacySection().serialize(warning);
    }

    private void rule(String name, String mode, String keyword) throws IOException {
        edit("autoreply", "autoreply.rules." + name, Map.of("keyword", keyword, "mode", mode, "response", "hi"));
    }

    private void channelLayout(String defaultChannel, Map<String, Map<String, Object>> definitions) throws IOException {
        edit("channels", "channels.default-channel", defaultChannel);
        edit("channels", "channels.channels", definitions);
    }

    private String formatWarning(String channel, String path) {
        return ChatText.log(messages, "chat.log.channel.format.missing.sender",
                Arg.string("file", path), Arg.string("channel", channel),
                Arg.string("format", "{display}&e: {message}"));
    }

    @Test
    void shippedConfigurationIsQuietAtStartupAndOnReload(ServerMock server, UltiChatWarningLog logs) {
        assertThat(logs.startup()).isEmpty();
        assertThat(reloadLogs(server, logs)).isEmpty();
        assertThat(operator.nextComponentMessage()).isNull();
    }

    @Test
    void removedKeyWarnsOnReloadAndRemovingOnlyThatKeyQuietsIt(ServerMock server, UltiChatWarningLog logs) throws IOException {
        edit("chat", "anti-spam.mute-duration", 30);
        assertThat(reloadLogs(server, logs)).singleElement().asString().contains("anti-spam.mute-duration");
        edit("chat", "anti-spam.mute-duration", null);
        assertThat(reloadLogs(server, logs)).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(ints = {1, 60, 600})
    void aPositiveDuplicateWindowWarnsWithItsValueAndHowToRestoreTheDefault(int seconds, ServerMock server,
                                                                            UltiChatWarningLog logs) throws IOException {
        edit("chat", "anti-spam.duplicate-window", seconds);
        assertThat(reloadLogs(server, logs)).singleElement().asString()
                .contains(file("chat").getPath(), "'anti-spam.duplicate-window'", "to " + seconds + " seconds",
                        "more permissive", "set it to 0");
        edit("chat", "anti-spam.duplicate-window", 0);
        assertThat(reloadLogs(server, logs)).isEmpty();
    }

    @Test
    void warningsFollowTheServerLanguageAndDoNotExpandConfiguredValues(ServerMock server, UltiChatWarningLog logs) throws IOException {
        forceLanguage("zh");
        edit("chat", "anti-spam.duplicate-window", 60);
        edit("channels", "channels.default-channel", "a{USED}b{CHANNEL}");
        edit("channels", "channels.channels.global.format", "{display}&e: {message}");
        assertThat(reloadLogs(server, logs)).containsExactly(
                ChatText.log(messages, "chat.log.duplicate.window.applied", Arg.string("file", file("chat").getPath()),
                        Arg.number("seconds", 60), Arg.number("default", 0)),
                formatWarning("global", file("channels").getPath()),
                ChatText.log(messages, "chat.log.default.channel.undefined", Arg.string("file", file("channels").getPath()),
                        Arg.string("channel", "a{USED}b{CHANNEL}"), Arg.string("used", "global")));
        assertThat(warningReply()).startsWith("§e").contains("回退", "config/channels.yml:channels.default-channel");
    }

    @Test
    void formattingWarningsNameOnlyOffendingChannelsAndTheMissingTokens(ServerMock server, UltiChatWarningLog logs) throws IOException {
        var layout = new LinkedHashMap<String, Map<String, Object>>();
        layout.put("global", Map.of());
        layout.put("a{FORMAT}b", Map.of("format", "{display}&e: {message}"));
        layout.put("players", Map.of("format", "{display} {player}: {message}"));
        layout.put("nicknames", Map.of("format", "{displayname} > {message}"));
        layout.put("noOverride", Map.of("range", -1));
        layout.put("historical", Map.of("format", "{display}&f: {message}"));
        layout.put("staff", Map.of("format", "&c[Staff] {player}"));
        layout.put("neither", Map.of("format", "{display} static text"));
        channelLayout("global", layout);

        var warnings = reloadLogs(server, logs);
        assertThat(warnings).hasSize(3);
        assertThat(warnings.get(0)).isEqualTo(formatWarning("a{FORMAT}b", file("channels").getPath()));
        assertThat(warnings.get(1)).contains("channel 'staff'", "no message text", "add {message}");
        assertThat(warnings.get(2)).contains("channel 'neither'", "add {player} or {displayname}", "add {message}");

        edit("channels", "channels.enabled", false);
        assertThat(reloadLogs(server, logs)).isEmpty();
        edit("channels", "channels.enabled", true);
        edit("chat", "chat.format-enabled", false);
        assertThat(reloadLogs(server, logs)).isEmpty();
    }

    @Test
    void warningInterpolationLeavesAFilePathWithTokensLiteral() {
        String path = "server{SECONDS}{DEFAULT}/config/chat.yml";
        assertThat(ChatText.log(messages, "chat.log.duplicate.window.applied", Arg.string("file", path),
                Arg.number("seconds", 60), Arg.number("default", 0))).contains(path, "to 60 seconds");
    }

    @Test
    void invalidSoundWarnsWithItsFallbackButSilenceAndTheDefaultAreQuiet(ServerMock server, UltiChatWarningLog logs) throws IOException {
        edit("chat", "mentions.sound", "NOT_A_SOUND");
        assertThat(reloadLogs(server, logs)).singleElement().asString().contains(file("chat").getPath(),
                "'mentions.sound'", "\"NOT_A_SOUND\"", "ENTITY_EXPERIENCE_ORB_PICKUP");
        assertThat(warningReply()).startsWith("§e").contains("fallback: config/chat.yml:mentions.sound");

        edit("chat", "mentions.sound", "");
        assertThat(reloadLogs(server, logs)).isEmpty();
        assertThat(operator.nextComponentMessage()).isNull();
        edit("chat", "mentions.sound", ChatConfig.DEFAULT_MENTION_SOUND);
        assertThat(reloadLogs(server, logs)).isEmpty();
        assertThat(operator.nextComponentMessage()).isNull();
    }

    @Test
    void invalidColourWarnsWithItsFallback(ServerMock server, UltiChatWarningLog logs) throws IOException {
        edit("announcements", "announcements.bossbar.color", "PURPLEISH");
        assertThat(reloadLogs(server, logs)).singleElement().asString().contains(file("announcements").getPath(),
                "'announcements.bossbar.color'", "\"PURPLEISH\"", "BLUE");
        assertThat(warningReply()).startsWith("§e").contains("fallback: config/announcements.yml:announcements.bossbar.color");
    }

    @Test
    void ruleWarningsNameTheBadModeAndRegexButNotAValidRegex(ServerMock server, UltiChatWarningLog logs) throws IOException {
        rule("&a{0}&R", "startswith", "hello");
        rule("broken", "regex", "[unclosed");
        rule("fine", "REGEX", "^hel+o$");
        var entries = reloadLogs(server, logs);
        assertThat(entries).hasSize(2);
        assertThat(entries.get(0)).contains(file("autoreply").getPath(), "'&a{0}&R'", "\"startswith\"", "as contains");
        assertThat(entries.get(1)).contains(file("autoreply").getPath(), "'broken'", "\"[unclosed\"");
        assertThat(warningReply()).startsWith("§e").contains("fallback: config/autoreply.yml:autoreply.rules.&a{0}&R.mode",
                "disabled: config/autoreply.yml:autoreply.rules.broken.keyword").doesNotContain("§a{0}");
    }

    /** Writes {@code rules} as the text of the rule set, so the framework reads what an operator typed. */
    private void rulesText(String rules) throws IOException {
        Path path = file("autoreply").toPath();
        originalFiles.putIfAbsent(path, Files.readString(path));
        Files.writeString(path, "autoreply:\n  enabled: true\n  cooldown: 10\n  rules:\n" + rules.indent(4));
    }

    /** UltiKits/UltiChat#116: the rule of the issue, which has no {@code mode}. */
    @Test
    void itemsThatAreNotTextAreNamedOnReloadUntilTheyAreQuoted(ServerMock server, UltiChatWarningLog logs) throws IOException {
        String rules = """
                greeting:
                  keyword: hello
                  response:
                    - Note: hi
                    - last
                  commands:
                    - say before
                    - say hi: there
                    - 12
                    - ~
                    - say after
                """;
        rulesText(rules);
        var entries = reloadLogs(server, logs);
        assertThat(entries).hasSize(2);
        assertThat(entries.get(0)).contains(file("autoreply").getPath(), "'greeting'", "'response'", "item 1 ",
                "- \"say hi: there\"");
        assertThat(entries.get(1)).contains(file("autoreply").getPath(), "'greeting'", "'commands'", "item 2 ",
                "- \"say hi: there\"");
        assertThat(warningReply()).startsWith("§e").contains(
                "ignored: config/autoreply.yml:autoreply.rules.greeting.response, #1",
                "ignored: config/autoreply.yml:autoreply.rules.greeting.commands, #2")
                .doesNotContain("fallback", "disabled");
        var rule = autoReplies.findMatch("hello").getValue();
        assertThat(autoReplies.getCommands(rule)).containsExactly("say before", "12", "say after");

        rulesText(rules.replace("Note: hi", "\"Note: hi\"").replace("say hi: there", "\"say hi: there\""));
        assertThat(reloadLogs(server, logs)).isEmpty();
        assertThat(operator.nextComponentMessage()).isNull();
        assertThat(autoReplies.getCommands(autoReplies.findMatch("hello").getValue()))
                .containsExactly("say before", "say hi: there", "12", "say after");
    }

    @Test
    void aValueThatIsAMapIsNamedOnReload(ServerMock server, UltiChatWarningLog logs) throws IOException {
        forceLanguage("zh");
        rulesText("""
                greeting:
                  keyword: hello
                  mode: exact
                  response:
                    Note: hi
                  commands:
                    say hi: there
                """);
        var entries = reloadLogs(server, logs);
        assertThat(entries).hasSize(2);
        assertThat(entries.get(0)).contains(file("autoreply").getPath(), "'greeting'", "'response'", "- \"say hi: there\"");
        assertThat(entries.get(1)).contains(file("autoreply").getPath(), "'greeting'", "'commands'", "- \"say hi: there\"");
        assertThat(warningReply()).startsWith("§e").contains("已忽略：config/autoreply.yml:autoreply.rules.greeting.response",
                "已忽略：config/autoreply.yml:autoreply.rules.greeting.commands").doesNotContain("#");
    }

    @Test
    void singleValuesAndABlankCommandAreQuiet(ServerMock server, UltiChatWarningLog logs) throws IOException {
        rulesText("""
                one: {keyword: hello, response: ok, commands: say hello}
                two: {keyword: bye, response: 5, commands: "  "}
                three: {keyword: empty, response: , commands: }
                """);
        assertThat(reloadLogs(server, logs)).isEmpty();
        assertThat(operator.nextComponentMessage()).isNull();
        assertThat(autoReplies.getCommands(autoReplies.findMatch("hello").getValue())).containsExactly("say hello");
    }

    @Test
    void rulesWithoutAKeywordOrReplyAreNamedAndDoNotAffectTheOthers(ServerMock server, UltiChatWarningLog logs) throws IOException {
        String rules = """
                blank: {keyword: "", response: blank}
                spaces: {keyword: "   ", response: spaces, mode: regex}
                none: {response: none}
                mute: {keyword: hello, response: ""}
                lines: {keyword: hello, response: ["", "  "]}
                works: {keyword: hello, response: ["", hi]}
                runs: {keyword: bye, response: "", commands: say bye}
                """;
        rulesText(rules);
        var entries = reloadLogs(server, logs);
        assertThat(entries).hasSize(5).allMatch(line -> line.contains(file("autoreply").getPath()));
        assertThat(entries.get(0)).contains("'blank'", "keyword");
        assertThat(entries.get(1)).contains("'spaces'", "keyword");
        assertThat(entries.get(2)).contains("'none'", "keyword");
        assertThat(entries.get(3)).contains("'mute'", "response");
        assertThat(entries.get(4)).contains("'lines'", "response");
        assertThat(warningReply()).contains("disabled: config/autoreply.yml:autoreply.rules.blank.keyword",
                "disabled: config/autoreply.yml:autoreply.rules.mute.response");
        assertThat(autoReplies.findMatch("good morning   all")).isNull();
        assertThat(autoReplies.findMatch("hello").getKey()).isEqualTo("works");
        assertThat(autoReplies.getResponse(autoReplies.findMatch("hello").getValue())).containsExactly("", "hi");
        var runs = autoReplies.findMatch("bye").getValue();
        assertThat(autoReplies.getResponse(runs)).isEmpty();
        assertThat(autoReplies.getCommands(runs)).containsExactly("say bye");
        // The framework adds its setting comments above; the operator's rules stay byte for byte.
        assertThat(Files.readString(file("autoreply").toPath())).endsWith(rules.indent(4));
    }

    @Test
    void combinedWarningsUseOneBoundedLineAndRemainderCount(ServerMock server) throws IOException {
        for (int index = 0; index < 7; index++) {
            rule("bad" + index, "unknown", "hello");
        }
        reload(server);
        assertThat(warningReply()).startsWith("§e").contains("bad0.mode", "bad4.mode", "and 2 more")
                .doesNotContain("bad5.mode", "bad6.mode", "\n", "\r");
    }

    @Test
    void longRuleNamesCannotMakeWarningUnboundedOrMultiline(ServerMock server) throws IOException {
        rule("&a{0}\n" + "x".repeat(1000), "unknown", "hello");
        reload(server);
        assertThat(warningReply()).startsWith("§e").hasSizeLessThan(300).contains("&a{0}", "...")
                .doesNotContain("\n", "\r");
    }

    @Test
    void anUndefinedDefaultNamesGlobalOrTheFirstOpenChannel(ServerMock server, UltiChatWarningLog logs) throws IOException {
        edit("channels", "channels.default-channel", "ghost");
        assertThat(reloadLogs(server, logs)).singleElement().asString().contains("\"ghost\"", "channel 'global'");
        assertThat(warningReply()).startsWith("§e").contains("fallback: config/channels.yml:channels.default-channel");
        var layout = new LinkedHashMap<String, Map<String, Object>>();
        layout.put("staff", Map.of("permission", "ultichat.channel.staff"));
        layout.put("local", Map.of("permission", ""));
        channelLayout("global", layout);
        channels.setPlayerChannel(operator.getUniqueId(), "local");
        assertThat(reloadLogs(server, logs)).singleElement().asString().contains("\"global\"", "channel 'local'")
                .doesNotContain("channel 'staff'");
        warningReply();
        edit("channels", "channels.default-channel", "local");
        assertThat(reloadLogs(server, logs)).isEmpty();
        edit("channels", "channels.enabled", false);
        edit("channels", "channels.default-channel", "ghost");
        assertThat(reloadLogs(server, logs)).isEmpty();
    }

    @Test
    void warnsWhenNoDefinedChannelIsOpenToEveryone(ServerMock server, UltiChatWarningLog logs) throws IOException {
        channelLayout("global", Map.of());
        assertThat(reloadLogs(server, logs)).singleElement().asString().contains("defines no channel", "\"global\"",
                "new players are all placed in the one undefined channel", "not filtered by range or world")
                .doesNotContain("every player shares");
        warningReply();
        channelLayout("global", Map.of("staff", Map.of("permission", "ultichat.channel.staff")));
        assertThat(reloadLogs(server, logs)).singleElement().asString()
                .contains("defines no channel that every player may join", "\"global\"").doesNotContain("channel 'staff'");
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void reloadMovesPlayersOutOfRemovedChannelsOnlyWhenChannelsAreEnabled(boolean enabled, ServerMock server) throws IOException {
        var player = server.addPlayer();
        while (player.nextComponentMessage() != null || operator.nextComponentMessage() != null) {
            continue;
        }
        channelLayout("global", Map.of("global", Map.of(), "retired", Map.of()));
        reload(server);
        channels.setPlayerChannel(player.getUniqueId(), "retired");
        edit("channels", "channels.channels.retired", null);
        edit("channels", "channels.enabled", enabled);
        reload(server);
        assertThat(channels.getPlayerChannel(player.getUniqueId())).isEqualTo(enabled ? "global" : "retired");
        if (enabled) {
            new MessageAssertions(messages).assertMessage(player, messages.key("chat.channel.removed.moved"),
                    Arg.string("channel", "retired"),
                    Arg.component("display", LegacyConfigText.sectionText(channels.getChannelDisplayName("global", player))));
        } else {
            assertThat(player.nextComponentMessage()).isNull();
        }
        player.disconnect();
    }

    @Test
    void autoMutePolicyIsPublishedAtStartupAndSurvivesThenClearsOnReload(ServerMock server) throws IOException {
        var expected = new AntiSpamService.Refusal("chat.spam.auto.muted", 30L);
        assertThat(antiSpam.checkSpam(operator, "FIRST CAPS").key()).isEqualTo("chat.spam.caps");
        assertThat(antiSpam.checkSpam(operator, "SECOND CAPS").key()).isEqualTo("chat.spam.caps");
        reload(server);
        assertThat(antiSpam.checkSpam(operator, "THIRD CAPS")).isEqualTo(expected);
        edit("chat", "anti-spam.auto-mute.enabled", false);
        reload(server);
        assertThat(antiSpam.checkSpam(operator, "allowed after disable")).isNull();
    }

    @Test
    void declaresNeitherFrameworkTemplateMethod() {
        assertThat(Arrays.stream(UltiChat.class.getDeclaredMethods()).filter(method -> method.getParameterCount() == 0)
                .map(Method::getName)).doesNotContain("unregisterSelf", "reloadSelf");
    }
}

@ExtendWith(UltiChatWarningLog.class)
@UltiToolsTest(value = UltiChat.class, config = {
        @ConfigOverride(module = UltiChat.class, file = "config/chat.yml", key = "anti-spam",
                value = "{enabled: true, mute-duration: 30, duplicate-window: 60}"),
        @ConfigOverride(module = UltiChat.class, entity = ChatConfig.class, key = "mentions.sound", value = "NOT_A_SOUND"),
        @ConfigOverride(module = UltiChat.class, file = "config/channels.yml", key = "channels.default-channel", value = "ghost"),
        @ConfigOverride(module = UltiChat.class, file = "config/channels.yml", key = "channels.channels",
                value = "{global: {format: '{display}&e: {message}'}}"),
        @ConfigOverride(module = UltiChat.class, file = "config/autoreply.yml", key = "autoreply.rules",
                value = "{greeting: {keyword: hello, response: ok, commands: [say before, {say hi: there}]}}")
})
class UltiChatStartupWarningsTest {
    @Test
    void startupNamesLegacyKeysAndUnusableValuesInTheActualModuleLog(UltiChatWarningLog logs) {
        var warnings = logs.startup();
        assertThat(warnings).hasSize(6);
        assertThat(warnings.get(0)).contains("anti-spam.mute-duration");
        assertThat(warnings.get(1)).contains("anti-spam.duplicate-window", "60");
        assertThat(warnings.get(2)).contains("config/channels.yml", "global", "{display}&e: {message}");
        assertThat(warnings.get(3)).contains("channels.default-channel", "ghost", "global");
        assertThat(warnings.get(4)).contains("mentions.sound", "NOT_A_SOUND", "ENTITY_EXPERIENCE_ORB_PICKUP");
        assertThat(warnings.get(5)).contains("config/autoreply.yml", "'greeting'", "'commands'", "item 2 ");
    }
}

final class UltiChatWarningLog extends Handler implements BeforeAllCallback, BeforeEachCallback, AfterAllCallback, ParameterResolver {
    private static final String PREFIX = "[UltiTools-Chat] ";
    private final List<String> lines = new CopyOnWriteArrayList<>();
    private final Logger logger = Logger.getLogger("");
    private final Runnable attachAfterMockBukkitReloadsJul = () -> logger.addHandler(this);
    private int startupSize = -1;

    @Override
    public void beforeAll(ExtensionContext context) {
        LogManager.getLogManager().addConfigurationListener(attachAfterMockBukkitReloadsJul);
    }

    @Override
    public void beforeEach(ExtensionContext context) {
        if (startupSize < 0) {
            startupSize = size();
        }
    }

    @Override
    public void afterAll(ExtensionContext context) {
        LogManager.getLogManager().removeConfigurationListener(attachAfterMockBukkitReloadsJul);
        logger.removeHandler(this);
    }

    @Override
    public boolean supportsParameter(ParameterContext parameter, ExtensionContext context) {
        return parameter.getParameter().getType() == UltiChatWarningLog.class;
    }

    @Override
    public UltiChatWarningLog resolveParameter(ParameterContext parameter, ExtensionContext context) {
        return this;
    }

    List<String> startup() {
        return List.copyOf(lines.subList(0, startupSize));
    }

    int size() {
        return lines.size();
    }

    List<String> since(int start) {
        return List.copyOf(lines.subList(start, size()));
    }

    @Override
    public void publish(LogRecord record) {
        if (record.getLevel() == Level.WARNING && record.getMessage().startsWith(PREFIX)) {
            lines.add(record.getMessage().substring(PREFIX.length()));
        }
    }

    @Override public void flush() { }
    @Override public void close() { }
}
