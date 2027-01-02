package com.ultikits.plugins.chat.config;

import com.ultikits.plugins.chat.UltiChat;
import com.ultikits.plugins.chat.service.AnnouncementService;
import com.ultikits.plugins.chat.service.ChannelService;
import com.ultikits.ultitools.annotations.Autowired;
import com.ultikits.ultitools.testkit.UltiToolsTest;
import com.ultikits.ultitools.testkit.config.ConfigOverride;
import com.ultikits.ultitools.testkit.text.MessageAssertions;
import com.ultikits.ultitools.text.Arg;
import com.ultikits.ultitools.text.Messages;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import net.kyori.adventure.translation.GlobalTranslator;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.event.player.PlayerJoinEvent;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.ServerMock;
import org.mockbukkit.mockbukkit.entity.PlayerMock;

import java.io.IOException;
import java.nio.file.Files;
import java.util.Locale;

import static org.assertj.core.api.Assertions.assertThat;

@UltiToolsTest(value = UltiChat.class, config = {
        @ConfigOverride(module = UltiChat.class, entity = AnnouncementConfig.class, key = "announcements.chat.messages",
                value = "['欢迎！输入 /help 获取帮助。', '请遵守服务器规则！']")
})
class BuiltInConfigTextTest {
    @Autowired
    private AnnouncementService announcements;
    @Autowired private ChannelService channels;
    @Autowired private Messages messages;

    @Test
    void historicalAnnouncementsAndChannelLabelsFollowTheReader(ServerMock server) {
        var english = server.addPlayer("English");
        var chinese = server.addPlayer("Chinese");
        english.setLocale(Locale.ENGLISH);
        chinese.setLocale(Locale.SIMPLIFIED_CHINESE);
        drain(english);
        drain(chinese);

        announcements.broadcastChat();
        assertThat(plain(english.nextComponentMessage(), english.locale()))
                .isEqualTo("[Announcement] Welcome! Type /help for assistance.");
        assertThat(plain(chinese.nextComponentMessage(), chinese.locale()))
                .isEqualTo("[公告] 欢迎！输入 /help 获取帮助。");
        assertThat(server.dispatchCommand(english, "ch global")).isTrue();
        assertThat(server.dispatchCommand(chinese, "ch global")).isTrue();
        assertThat(drain(english)).contains("[Global]");
        assertThat(drain(chinese)).contains("[全局]");
    }

    @Test
    void builtinJoinComponentCanBeRenderedInBothLanguages(ServerMock server) {
        var player = server.addPlayer("Joining");
        var join = new PlayerJoinEvent(player, Component.text("vanilla"));
        server.getPluginManager().callEvent(join);
        assertThat(plain(join.joinMessage(), Locale.ENGLISH)).isEqualTo("[+] Joining joined the server");
        assertThat(plain(join.joinMessage(), Locale.SIMPLIFIED_CHINESE)).isEqualTo("[+] Joining 加入了服务器");
    }

    @Test
    void removedChannelMovesOnlyItsMembersAndNotifiesEachOnceInTheirLanguage(ServerMock server) {
        var player = server.addPlayer("Chinese");
        var unchanged = server.addPlayer("Unchanged");
        player.setLocale(Locale.SIMPLIFIED_CHINESE);
        drain(player);
        drain(unchanged);
        channels.setPlayerChannel(player.getUniqueId(), "gone");
        channels.setPlayerChannel(unchanged.getUniqueId(), "local");

        channels.moveFromRemovedChannels();

        assertThat(channels.getPlayerChannel(player.getUniqueId())).isEqualTo("global");
        assertThat(channels.getPlayerChannel(unchanged.getUniqueId())).isEqualTo("local");
        new MessageAssertions(messages).assertMessage(player, messages.key("chat.channel.removed.moved"),
                Arg.string("channel", "gone"), Arg.component("display", messages.render(
                        messages.key("chat.defaults.channel.global"), player)));
        channels.moveFromRemovedChannels();
        assertThat(player.nextComponentMessage()).isNull();
        assertThat(unchanged.nextComponentMessage()).isNull();
    }

    @Test
    void reloadDoesNotRewriteCustomOrHistoricalValues(ServerMock server) throws IOException {
        var framework = server.getPluginManager().getPlugin("UltiTools");
        var file = framework.getDataFolder().toPath().resolve("pluginConfig/UltiTools-Chat/config/chat.yml");
        String original = Files.readString(file);
        var yaml = YamlConfiguration.loadConfiguration(file.toFile());
        yaml.set("join-quit.join-message-format", "&bCustom {player}");
        yaml.set("join-quit.quit-message-format", "&c[-] &e%player_name% &7离开了服务器");
        try {
            yaml.save(file.toFile());
            assertThat(server.dispatchCommand(server.getConsoleSender(), "uchat reload")).isTrue();
            var saved = YamlConfiguration.loadConfiguration(file.toFile());
            assertThat(saved.getString("join-quit.join-message-format")).isEqualTo("&bCustom {player}");
            assertThat(saved.getString("join-quit.quit-message-format")).isEqualTo("&c[-] &e%player_name% &7离开了服务器");
        } finally {
            Files.writeString(file, original);
            assertThat(server.dispatchCommand(server.getConsoleSender(), "uchat reload")).isTrue();
        }
    }

    private static String drain(PlayerMock player) {
        StringBuilder rendered = new StringBuilder();
        for (Component component; (component = player.nextComponentMessage()) != null;) {
            rendered.append(plain(component, player.locale())).append('\n');
        }
        return rendered.toString();
    }

    private static String plain(Component component, Locale locale) {
        return PlainTextComponentSerializer.plainText().serialize(GlobalTranslator.render(component, locale));
    }
}
