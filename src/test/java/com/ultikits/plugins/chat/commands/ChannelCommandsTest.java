package com.ultikits.plugins.chat.commands;

import com.ultikits.plugins.chat.UltiChat;
import com.ultikits.plugins.chat.service.ChannelService;
import com.ultikits.plugins.chat.text.LegacyConfigText;
import com.ultikits.ultitools.annotations.Autowired;
import com.ultikits.ultitools.testkit.UltiToolsTest;
import com.ultikits.ultitools.testkit.beans.BeanOverrides;
import com.ultikits.ultitools.testkit.beans.ConfigureTestBeans;
import com.ultikits.ultitools.testkit.text.MessageAssertions;
import com.ultikits.ultitools.text.Arg;
import com.ultikits.ultitools.text.Messages;
import net.kyori.adventure.audience.Audience;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockbukkit.mockbukkit.ServerMock;
import org.mockbukkit.mockbukkit.entity.PlayerMock;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@UltiToolsTest(UltiChat.class)
class ChannelCommandsTest {
    @Autowired
    private ChannelCommands commands;
    @Autowired
    private ChannelService service;
    @Autowired
    private Messages messages;
    private Channels channels;
    private PlayerMock player;

    @ConfigureTestBeans
    static void useControlledChannels(BeanOverrides beans) {
        beans.replace(UltiChat.class, ChannelService.class, new Channels());
    }

    @BeforeEach
    void setUp(ServerMock server) {
        channels = (Channels) service;
        channels.available = List.of("global", "local");
        channels.current = "global";
        channels.lastSwitchedPlayer = null;
        channels.lastRequestedDefinition = null;
        channels.queryCount = 0;
        player = server.addPlayer();
        channels.lastSwitchedPlayer = null;
        player.setLocale(Locale.ENGLISH);
        while (player.nextComponentMessage() != null) {
            continue;
        }
    }

    @Test
    void listsEveryChannelAndTheCurrentChannelWithLiteralArguments(ServerMock server) {
        channels.available = List.of("global", "staff");
        channels.current = "staff";
        assertThat(server.dispatchCommand(player, "ch list")).isTrue();
        reply("chat.channel.list.header");
        reply("chat.channel.list.entry", display("&f[Global]"), Arg.string("channel", "global"));
        reply("chat.channel.list.entry", display("&cStaff {1}"), Arg.string("channel", "staff"));
        reply("chat.channel.current", display("&cStaff {1}"));
        assertThat(player.nextComponentMessage()).isNull();
    }

    @Test
    void emptyListSendsOnlyTheHeader(ServerMock server) {
        channels.available = List.of();
        assertThat(server.dispatchCommand(player, "channel list")).isTrue();
        reply("chat.channel.list.header");
        assertThat(player.nextComponentMessage()).isNull();
    }

    @Test
    void switchesToAValidChannel(ServerMock server) {
        assertThat(server.dispatchCommand(player, "ch local")).isTrue();
        assertThat(channels.current).isEqualTo("local");
        assertThat(channels.lastSwitchedPlayer).isEqualTo(player.getUniqueId());
        reply("chat.channel.switched", display("&a[Local]"));
    }

    @Test
    void missingChannelIsRefused(ServerMock server) {
        assertThat(server.dispatchCommand(player, "ch nonexistent")).isTrue();
        reply("chat.channel.not.found", Arg.string("channel", "nonexistent"));
        assertThat(channels.lastSwitchedPlayer).isNull();
    }

    @Test
    void nonPermittedChannelIsRefused(ServerMock server) {
        assertThat(server.dispatchCommand(player, "ch staff")).isTrue();
        reply("chat.channel.no.permission", Arg.string("channel", "staff"));
        assertThat(channels.lastSwitchedPlayer).isNull();
    }

    @ParameterizedTest
    @ValueSource(strings = {"list", "LIST"})
    void listIsNeverUsedAsAChannelName(String reservedName) {
        commands.onSwitch(player, reservedName);
        assertThat(channels.lastRequestedDefinition).isNull();
        assertThat(player.nextComponentMessage()).isNull();
    }

    @ParameterizedTest
    @ValueSource(strings = {"ch list", "channel global"})
    void consoleCannotListOrSwitchChannels(String command, ServerMock server) {
        var console = server.getConsoleSender();
        assertThat(server.dispatchCommand(console, command)).isTrue();
        assertThat(PlainTextComponentSerializer.plainText().serialize(console.nextComponentMessage()))
                .isEqualTo(PlainTextComponentSerializer.plainText().serialize(
                        messages.render(messages.key("chat.player.only"), console)));
        assertThat(channels.queryCount).isZero();
        assertThat(channels.lastSwitchedPlayer).isNull();
    }

    @Test
    void bareCommandOnTheConsoleShowsTheHelpOnly(ServerMock server) {
        var console = server.getConsoleSender();
        while (console.nextComponentMessage() != null) {
            continue;
        }
        assertThat(server.dispatchCommand(console, "ch")).isTrue();
        assertThat(PlainTextComponentSerializer.plainText().serialize(console.nextComponentMessage()))
                .isEqualTo(PlainTextComponentSerializer.plainText().serialize(
                        messages.render(messages.key("chat.help.channel.header"), console)));
        for (int line = 0; line < 2; line++) {
            assertThat(console.nextComponentMessage()).isNotNull();
        }
        assertThat(console.nextComponentMessage()).isNull();
    }

    @Test
    void helpSendsThreeChannelInstructions() {
        commands.handleHelp(player);
        reply("chat.help.channel.header");
        reply("chat.help.channel.list");
        reply("chat.help.channel.switch");
        assertThat(player.nextComponentMessage()).isNull();
    }

    @Test
    void suggestionsReturnExactlyTheAvailableChannels() throws Exception {
        var suggest = ChannelCommands.class.getDeclaredMethod("getName", Player.class);
        suggest.setAccessible(true);
        channels.available = List.of("global", "local", "staff");
        assertThat(suggest.invoke(commands, player)).isEqualTo(List.of("global", "local", "staff"));
        channels.available = List.of();
        assertThat(suggest.invoke(commands, player)).isEqualTo(List.of());
    }

    private static Arg display(String text) {
        return Arg.component("display", LegacyConfigText.text(text));
    }

    private void reply(String key, Arg... args) {
        new MessageAssertions(messages).assertMessage(player, messages.key(key), args);
    }

    static final class Channels extends ChannelService {
        private final Map<String, String> displays = Map.of("global", "&f[Global]", "local", "&a[Local]", "staff", "&cStaff {1}");
        private List<String> available = List.of("global", "local");
        private String current = "global";
        private UUID lastSwitchedPlayer;
        private String lastRequestedDefinition;
        private int queryCount;

        @Override
        public List<String> getAvailableChannels(Player player) {
            queryCount++;
            return available;
        }

        @Override
        public Map<String, Object> getChannelDef(String name) {
            lastRequestedDefinition = name;
            return displays.containsKey(name) ? Map.of("display-name", displays.get(name)) : null;
        }

        @Override
        public boolean hasChannelPermission(Player player, String name) {
            return !"staff".equals(name);
        }

        @Override
        public String channelFor(Player player) {
            return "global";
        }

        @Override
        public String getPlayerChannel(UUID playerId) {
            return current;
        }

        @Override
        public void setPlayerChannel(UUID playerId, String name) {
            lastSwitchedPlayer = playerId;
            current = name;
        }

        @Override
        public String getChannelDisplayName(String name, Audience recipient) {
            return LegacyConfigText.sectionTemplate(displays.get(name));
        }
    }
}
