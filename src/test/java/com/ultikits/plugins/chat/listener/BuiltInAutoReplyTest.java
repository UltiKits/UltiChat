package com.ultikits.plugins.chat.listener;

import com.ultikits.plugins.chat.UltiChat;
import com.ultikits.plugins.chat.config.AutoReplyConfig;
import com.ultikits.plugins.chat.config.ChatConfig;
import com.ultikits.ultitools.annotations.Autowired;
import com.ultikits.ultitools.testkit.UltiToolsTest;
import com.ultikits.ultitools.testkit.config.ConfigOverride;
import com.ultikits.ultitools.testkit.text.MessageAssertions;
import com.ultikits.ultitools.testkit.time.TestTime;
import com.ultikits.ultitools.text.LocaleResolver;
import com.ultikits.ultitools.text.Messages;
import io.papermc.paper.chat.ChatRenderer;
import io.papermc.paper.event.player.AsyncChatEvent;
import net.kyori.adventure.chat.SignedMessage;
import net.kyori.adventure.text.Component;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.java.JavaPlugin;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockbukkit.mockbukkit.ServerMock;
import org.mockbukkit.mockbukkit.entity.PlayerMock;

import java.io.IOException;
import java.nio.file.Files;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

@UltiToolsTest(value = UltiChat.class, config = {
        @ConfigOverride(module = UltiChat.class, entity = ChatConfig.class, key = "anti-spam.enabled", value = "false"),
        @ConfigOverride(module = UltiChat.class, entity = AutoReplyConfig.class, key = "autoreply.cooldown", value = "0")
})
class BuiltInAutoReplyTest {
    @Autowired
    private AutoReplyConfig rules;
    @Autowired
    private Messages messages;
    @Autowired
    private LocaleResolver locales;

    @AfterEach
    void clearCooldowns() {
        AutoReplyListener.LAST_REPLY_TIME.clear();
    }

    @ParameterizedTest
    @ValueSource(strings = {"server IP", "服务器IP", "rules", "规则"})
    void bothKeywordsReplyInEachRecipientsLanguage(String keyword, ServerMock server) {
        assertThat(locales.forced()).isEmpty();
        String replyKey = keyword.equals("rules") || keyword.equals("规则")
                ? "chat.defaults.autoreply.rules.info" : "chat.defaults.autoreply.server.ip";
        for (Locale language : Set.of(Locale.ENGLISH, Locale.SIMPLIFIED_CHINESE)) {
            var player = sender(server, language);
            chat(server, player, keyword);
            String expected = switch (keyword) {
                case "rules", "规则" -> language.equals(Locale.ENGLISH)
                        ? "Please check /rules for server rules." : "请输入 /rules 查看服务器规则。";
                default -> language.equals(Locale.ENGLISH)
                        ? "Server address: play.example.com" : "服务器地址：play.example.com";
            };
            assertThat(messages.render(messages.key(replyKey), player)).isEqualTo(Component.text(expected));
            new MessageAssertions(messages).assertMessage(player, messages.key(replyKey));
        }
    }

    @Test
    void fixedChineseOnlyMatchesChineseKeywords(ServerMock server) throws IOException {
        var plugin = (JavaPlugin) server.getPluginManager().getPlugin("UltiTools");
        var path = plugin.getDataFolder().toPath().resolve("config.yml");
        String original = Files.readString(path);
        try {
            plugin.getConfig().set("language", "zh");
            plugin.getConfig().set("fallback-language", "en");
            plugin.getConfig().save(path.toFile());
            assertThat(server.dispatchCommand(server.getConsoleSender(), "ul reload")).isTrue();
            assertThat(locales.forced()).contains(Locale.CHINESE);
            var player = sender(server, Locale.ENGLISH);
            chat(server, player, "rules");
            assertThat(player.nextComponentMessage()).isNull();
            chat(server, player, "规则");
            assertThat(player.nextComponentMessage()).isEqualTo(Component.text("请输入 /rules 查看服务器规则。"));
        } finally {
            Files.writeString(path, original);
            assertThat(server.dispatchCommand(server.getConsoleSender(), "ul reload")).isTrue();
        }
    }

    @Test
    void mixedHistoricalValuesAndMissingValuesAreStillBuiltIn(ServerMock server) {
        var original = rules.getRules();
        var serverIp = new LinkedHashMap<>(original.get("server-ip"));
        serverIp.put("keyword", "服务器IP");
        serverIp.put("response", "Server address: play.example.com");
        var rulesInfo = new LinkedHashMap<>(original.get("rules-info"));
        rulesInfo.remove("keyword");
        rulesInfo.remove("response");
        var historical = new LinkedHashMap<>(original);
        historical.put("server-ip", serverIp);
        historical.put("rules-info", rulesInfo);
        rules.setRules(historical);
        try {
            var player = sender(server, Locale.SIMPLIFIED_CHINESE);
            chat(server, player, "server IP");
            assertThat(player.nextComponentMessage()).isEqualTo(Component.text("服务器地址：play.example.com"));
            chat(server, player, "rules");
            assertThat(player.nextComponentMessage()).isEqualTo(Component.text("请输入 /rules 查看服务器规则。"));
            assertThat(serverIp).containsEntry("keyword", "服务器IP").containsEntry("response", "Server address: play.example.com");
            assertThat(rulesInfo).doesNotContainKeys("keyword", "response");
        } finally {
            rules.setRules(original);
        }
    }

    @Test
    void oneEditedValueMakesTheWholeRuleCustomAndReloadKeepsBothValues(ServerMock server) throws IOException {
        var plugin = server.getPluginManager().getPlugin("UltiTools");
        var file = plugin.getDataFolder().toPath().resolve("pluginConfig/UltiTools-Chat/config/autoreply.yml").toFile();
        String original = Files.readString(file.toPath());
        var yaml = YamlConfiguration.loadConfiguration(file);
        String rule = "autoreply.rules.rules-info";
        yaml.set(rule + ".keyword", "rules");
        yaml.set(rule + ".response", "&aCustom reply for {player}");
        try {
            yaml.save(file);
            assertThat(server.dispatchCommand(server.getConsoleSender(), "uchat reload")).isTrue();
            var player = sender(server, Locale.SIMPLIFIED_CHINESE);
            chat(server, player, "规则");
            assertThat(player.nextComponentMessage()).isNull();
            chat(server, player, "rules");
            assertThat(player.nextComponentMessage()).isEqualTo(Component.text("Custom reply for " + player.getName(),
                    net.kyori.adventure.text.format.NamedTextColor.GREEN));
            var reread = YamlConfiguration.loadConfiguration(file);
            assertThat(reread.getString(rule + ".keyword")).isEqualTo("rules");
            assertThat(reread.getString(rule + ".response")).isEqualTo("&aCustom reply for {player}");
        } finally {
            Files.writeString(file.toPath(), original);
            assertThat(server.dispatchCommand(server.getConsoleSender(), "uchat reload")).isTrue();
        }
    }

    private static PlayerMock sender(ServerMock server, Locale locale) {
        var player = server.addPlayer();
        player.setLocale(locale);
        new TestTime(server).advanceTicks(2); // Drain the initial announcement before testing chat.
        while (player.nextComponentMessage() != null) {
            continue;
        }
        return player;
    }

    private static void chat(ServerMock server, PlayerMock player, String content) {
        Component message = Component.text(content);
        var event = new AsyncChatEvent(false, player, new HashSet<>(Set.of(player)), ChatRenderer.defaultRenderer(),
                message, message, SignedMessage.system(content, message));
        server.getPluginManager().callEvent(event);
        assertThat(event.isCancelled()).isFalse();
        new TestTime(server).advanceTicks(2);
    }
}
