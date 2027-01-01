package com.ultikits.plugins.chat.listener;

import com.ultikits.plugins.chat.UltiChat;
import com.ultikits.plugins.chat.config.AutoReplyConfig;
import com.ultikits.plugins.chat.config.ChannelConfig;
import com.ultikits.plugins.chat.config.ChatConfig;
import com.ultikits.plugins.chat.config.EmojiConfig;
import com.ultikits.ultitools.annotations.Autowired;
import com.ultikits.ultitools.testkit.UltiToolsTest;
import com.ultikits.ultitools.testkit.config.ConfigOverride;
import com.ultikits.ultitools.testkit.time.TestTime;
import io.papermc.paper.event.player.AsyncChatEvent;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TextComponent;
import net.kyori.adventure.text.format.Style;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockbukkit.mockbukkit.ServerMock;
import org.mockbukkit.mockbukkit.entity.PlayerMock;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

import static com.ultikits.plugins.chat.listener.ChatListenerTest.fire;
import static com.ultikits.plugins.chat.listener.ChatListenerTest.grant;
import static org.assertj.core.api.Assertions.assertThat;

/** Colours in an emoji mapping belong to the server owner; codes a player types need ultichat.color (#107). */
@UltiToolsTest(value = UltiChat.class, config = {
        @ConfigOverride(module = UltiChat.class, entity = ChatConfig.class, key = "anti-spam.enabled", value = "false"),
        @ConfigOverride(module = UltiChat.class, entity = ChannelConfig.class, key = "channels.enabled", value = "false"),
        @ConfigOverride(module = UltiChat.class, entity = ChatConfig.class, key = "chat.format", value = "'&7{player}: &b{message}&6!'")
})
class EmojiColourTest {
    @Autowired private EmojiConfig emojis;
    @Autowired private ChatConfig chat;
    @Autowired private AutoReplyConfig autoReply;

    private Map<String, String> shipped;
    private PlayerMock sender;

    @BeforeEach
    void join(ServerMock server) {
        shipped = emojis.getMappings();
        sender = server.addPlayer("Sender");
        grant(server, sender, "ultichat.emoji", true);
        grant(server, sender, "ultichat.color", false);
    }

    @AfterEach
    void leave() {
        emojis.setMappings(shipped);
        sender.disconnect();
    }

    @ParameterizedTest
    @CsvSource({"&c❤&r", "&c❤", "§c❤", "&C❤"})
    void aMappingColoursOnlyTheEmojiWithoutTheColourPermission(String mapping, ServerMock server) {
        map(":heart:", mapping);
        var event = fire(server, sender, "I :heart: x", sender);
        assertThat(runs(event.message())).isEqualTo("[]I [red]❤[] x");
        assertThat(runs(render(event))).isEqualTo("[gray]Sender: [aqua]I [red]❤[aqua] x[gold]!");
    }

    @Test
    void aMappingMayUseTheHexNotationAColourHolderMayType(ServerMock server) {
        map(":heart:", "&x&F&f&0&0&1&0&l❤");
        assertThat(runs(render(fire(server, sender, "I :heart: x", sender))))
                .isEqualTo("[gray]Sender: [aqua]I [#ff0010+bold]❤[aqua] x[gold]!");
    }

    @ParameterizedTest
    @ValueSource(strings = {"&c❤&r", "&c:heart", "&a&lhi &x&f&f&0&0&0&0z", "§chi"})
    void codesAPlayerTypesStayText(String typed, ServerMock server) {
        map(":heart:", "&c❤&r");
        var event = fire(server, sender, typed + " :heart: " + typed, sender);
        assertThat(runs(render(event)))
                .isEqualTo("[gray]Sender: [aqua]" + typed + " [red]❤[aqua] " + typed + "[gold]!");
    }

    @Test
    void typedTextAndAMappingDoNotJoinIntoACode(ServerMock server) {
        map(":c:", "cat", ":amp:", "x&", ":sec:", "x§", ":red:", "&cR&", ":hex:", "&cH§x§f§f§0§0§0");
        assertThat(runs(render(fire(server, sender, "&:c: §:c: :amp:c :sec:c", sender))))
                .isEqualTo("[gray]Sender: [aqua]&cat §cat x&c x§c[gold]!");
        assertThat(runs(render(fire(server, sender, ":red:a &:red:", sender))))
                .isEqualTo("[gray]Sender: [red]R&[aqua]a &[red]R&[gold]!");
        assertThat(plain(fire(server, sender, ":hex:§0z", sender).message())).endsWith("§0z");
    }

    @Test
    void aMappingInsideAnotherKeepsBothColoursApart(ServerMock server) {
        map(":pair:", "&c<:star:>", ":star:", "&e&l★");
        assertThat(runs(render(fire(server, sender, "a :pair: b", sender))))
                .isEqualTo("[gray]Sender: [aqua]a [red]<[yellow+bold]★[red]>[aqua] b[gold]!");
    }

    @Test
    void neighbouringEmojiAndMentionsKeepTheirOwnColours(ServerMock server) {
        map(":heart:", "&c❤", ":bold:", "&lB");
        var ann = server.addPlayer("Ann");
        try {
            String format = chat.getMentionFormat();
            chat.setMentionFormat("&e@{player}");
            try {
                assertThat(runs(render(fire(server, sender, ":heart::bold: @Ann:heart: x", sender))))
                        .isEqualTo("[gray]Sender: [red]❤[aqua+bold]B[aqua] [yellow]@Ann[red]❤[yellow] x[gold]!");
            } finally {
                chat.setMentionFormat(format);
            }
        } finally {
            ann.disconnect();
        }
    }

    @Test
    void aShortcodeOfPlainLettersDoesNotDamageAnotherEmoji(ServerMock server) {
        map(":heart:", "&c❤", "section", "S", "e", "3");
        assertThat(runs(render(fire(server, sender, "§ :heart: me", sender))))
                .isEqualTo("[gray]Sender: [aqua]§ [red]❤[aqua] m3[gold]!");
    }

    @Test
    void aColourHolderGetsTheirOwnColourBackAfterTheEmoji(ServerMock server) {
        grant(server, sender, "ultichat.color", true);
        map(":heart:", "&c❤&r", ":c:", "cat", ":star:", "★");
        assertThat(runs(render(fire(server, sender, "&a&lI :heart: x &:c: :star:", sender))))
                .isEqualTo("[gray]Sender: [green+bold]I [red]❤[green+bold] x [red]at ★[gold]!");
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "😀 :heart: you|[aqua]😀 [red]❤[aqua] you",
            ":wave: :heart: you|[aqua]👋 [red]❤[aqua] you",
            ":heart:😀 hi all|[red]❤[aqua]😀 hi all",
            ":heart::wave: hi|[red]❤[aqua]👋 hi"})
    void aCharacterOutsideTheBasicPlaneIsText(String typed, String expected, ServerMock server) {
        map(":heart:", "&c❤", ":wave:", "👋");
        assertThat(runs(render(fire(server, sender, typed, sender)))).isEqualTo("[gray]Sender: " + expected + "[gold]!");
    }

    @Test
    void aColourHolderMayMixTheirColourWithSuchACharacter(ServerMock server) {
        grant(server, sender, "ultichat.color", true);
        map(":heart:", "&c❤");
        assertThat(runs(render(fire(server, sender, "&a😀 :heart: x", sender))))
                .isEqualTo("[gray]Sender: [green]😀 [red]❤[green] x[gold]!");
    }

    @Test
    void anIncompleteHexPrefixInAMappingStaysAsWritten(ServerMock server) {
        map(":r:", "R&x", ":red:", "&cR&x");
        assertThat(runs(render(fire(server, sender, ":r: :red: y", sender))))
                .isEqualTo("[gray]Sender: [aqua]R&x [red]R&x[aqua] y[gold]!");
    }

    @Test
    void autoReplyReadsTheSameColouredTextWithAndWithoutThePermission(ServerMock server) {
        map(":heart:", "&c❤");
        var rules = autoReply.getRules();
        int cooldown = autoReply.getCooldown();
        try {
            autoReply.setCooldown(0);
            autoReply.setRules(Map.of("exact", Map.of("keyword", "I §c❤ x §c❤", "mode", "exact", "response", "Matched")));
            new TestTime(server).advanceTicks(2); // Let the initial announcement arrive before clearing messages.
            for (boolean permission : new boolean[]{false, true}) {
                grant(server, sender, "ultichat.color", permission);
                while (sender.nextComponentMessage() != null) {
                    continue;
                }
                fire(server, sender, "I :heart: x :heart:", sender);
                new TestTime(server).advanceTicks(2);
                assertThat(sender.nextComponentMessage()).as("permission %s", permission).isNotNull()
                        .extracting(EmojiColourTest::plain).isEqualTo("Matched");
            }
        } finally {
            autoReply.setRules(rules);
            autoReply.setCooldown(cooldown);
        }
    }

    /** The changelog's advice for 4.0.4: in a keyword, write the colour code of a mapping with a section sign. */
    @ParameterizedTest
    @CsvSource({
            "exact, &c❤, :heart:, false", "contains, &c❤, I :heart: you, false", "regex, &c❤, I :heart: you, false",
            "exact, §c❤, :heart:, true", "contains, §c❤, I :heart: you, true", "regex, §c❤, I :heart: you, true",
            "exact, I §c❤ you, I :heart: you, true", "contains, I §c❤, I :heart: you, true", "regex, I §c❤, I :heart: you, true",
            "exact, ❤, :heart:, false", "contains, ❤, I :heart: you, true", "regex, ❤, I :heart: you, true",
            "contains, ❤ you, I :heart: you, true", "contains, I ❤, I :heart: you, false", "regex, I ❤, I :heart: you, false"})
    void aKeywordInTheFileMatchesTheTranslatedCode(String mode, String keyword, String typed, boolean matches,
                                                   ServerMock server) throws Exception {
        var config = server.getPluginManager().getPlugin("UltiTools").getDataFolder().toPath()
                .resolve("pluginConfig/UltiTools-Chat/config");
        Path rules = config.resolve("autoreply.yml");
        Path mappings = config.resolve("emojis.yml");
        String oldRules = Files.readString(rules);
        String oldMappings = Files.readString(mappings);
        try {
            Files.writeString(rules, "autoreply:\n  enabled: true\n  cooldown: 0\n  rules:\n    heart:\n      keyword: \""
                    + keyword + "\"\n      mode: " + mode + "\n      response: Matched\n");
            Files.writeString(mappings, "emojis:\n  enabled: true\n  mappings:\n    \":heart:\": \"&c❤\"\n");
            reload(server);
            assertThat(autoReply.getRules().get("heart")).as("control: the rule is loaded").containsEntry("keyword", keyword);
            new TestTime(server).advanceTicks(2); // Let the initial announcement arrive before clearing messages.
            for (boolean permission : new boolean[]{false, true}) {
                grant(server, sender, "ultichat.color", permission);
                while (sender.nextComponentMessage() != null) {
                    continue;
                }
                fire(server, sender, typed, sender);
                new TestTime(server).advanceTicks(2);
                Component reply = sender.nextComponentMessage();
                assertThat(reply == null ? null : plain(reply)).as("permission %s", permission)
                        .isEqualTo(matches ? "Matched" : null);
            }
        } finally {
            Files.writeString(rules, oldRules);
            Files.writeString(mappings, oldMappings);
            reload(server);
        }
    }

    @Test
    void anAmpersandBeforeACodeLetterIsReadAsACodeUnlessASpaceFollows(ServerMock server) {
        map(":rd:", "R&D", ":spaced:", "R & D", ":qa:", "Q&A", ":pt:", "P&T");
        assertThat(runs(render(fire(server, sender, ":rd: :spaced: :qa: :pt:", sender))))
                .isEqualTo("[gray]Sender: [aqua]R R & D Q P&T[gold]!");
    }

    private static void reload(ServerMock server) {
        assertThat(server.dispatchCommand(server.getConsoleSender(), "uchat reload")).isTrue();
    }

    private void map(String... pairs) {
        Map<String, String> mappings = new LinkedHashMap<>();
        for (int i = 0; i < pairs.length; i += 2) {
            mappings.put(pairs[i], pairs[i + 1]);
        }
        emojis.setMappings(mappings);
    }

    private Component render(AsyncChatEvent event) {
        return event.renderer().render(sender, sender.displayName(), event.message(), sender);
    }

    private static String plain(Component text) {
        return PlainTextComponentSerializer.plainText().serialize(text);
    }

    /** The visible text, with the effective colour and decorations written before each change of style. */
    private static String runs(Component text) {
        StringBuilder out = new StringBuilder();
        append(out, text, Style.empty(), new String[1]);
        return out.toString();
    }

    private static void append(StringBuilder out, Component part, Style inherited, String[] last) {
        Style style = part.style().merge(inherited, Style.Merge.Strategy.IF_ABSENT_ON_TARGET);
        String content = ((TextComponent) part).content();
        if (!content.isEmpty()) {
            String name = style.color() == null ? "" : style.color().toString().toLowerCase(java.util.Locale.ROOT);
            for (var decoration : style.decorations().entrySet()) {
                if (decoration.getValue() == TextDecoration.State.TRUE) {
                    name += "+" + decoration.getKey();
                }
            }
            if (!name.equals(last[0])) {
                out.append('[').append(name).append(']');
                last[0] = name;
            }
            out.append(content);
        }
        for (Component child : part.children()) {
            append(out, child, style, last);
        }
    }
}
