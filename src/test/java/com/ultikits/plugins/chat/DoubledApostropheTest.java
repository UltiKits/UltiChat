package com.ultikits.plugins.chat;

import com.ultikits.plugins.chat.i18n.CatalogueText;
import com.ultikits.ultitools.annotations.Autowired;
import com.ultikits.ultitools.testkit.UltiToolsTest;
import com.ultikits.ultitools.testkit.text.MessageAssertions;
import com.ultikits.ultitools.text.Arg;
import com.ultikits.ultitools.text.Messages;
import org.bukkit.plugin.java.JavaPlugin;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.ServerMock;

import java.nio.file.Files;
import java.util.Locale;

import static org.assertj.core.api.Assertions.assertThat;

@UltiToolsTest(UltiChat.class)
class DoubledApostropheTest {
    @Autowired
    private Messages messages;

    @Test
    void legacyLanguageFileIsUntouchedAndDoesNotOverrideNewMessages(ServerMock server) throws Exception {
        var fixture = (JavaPlugin) server.getPluginManager().getPlugin("UltiTools");
        var old = fixture.getDataFolder().toPath().resolve("pluginConfig/UltiTools-Chat/lang/en.json");
        String original = "{\"channel_no_permission\":\"Old message: don''t enter {0}.\"}";
        Files.createDirectories(old.getParent());
        Files.writeString(old, original);
        assertThat(server.dispatchCommand(server.getConsoleSender(), "uchat reload")).isTrue();

        var player = server.addPlayer();
        player.setLocale(Locale.ENGLISH);
        while (player.nextComponentMessage() != null) {
            continue;
        }
        assertThat(server.dispatchCommand(player, "ch staff")).isTrue();
        new MessageAssertions(messages).assertMessage(player, messages.key("chat.channel.no.permission"),
                Arg.component("channel", net.kyori.adventure.text.Component.text("[Staff]", net.kyori.adventure.text.format.NamedTextColor.RED)));
        assertThat(Files.readString(old)).isEqualTo(original);
    }

    @Test
    void jarCataloguesHaveNoDoubledApostrophe() {
        for (String language : new String[]{"en", "zh"}) {
            var entries = CatalogueText.entries(language);
            assertThat(entries).as("control: the %s catalogue was read", language).containsKey("chat.autoreply.added");
            assertThat(entries.values()).as(language).noneMatch(text -> text.contains("''"));
        }
        assertThat(CatalogueText.text("en", "chat.autoreply.added")).contains("'<rule>'");
        assertThat(CatalogueText.text("en", "chat.channel.no.permission")).contains("don't");
    }
}
