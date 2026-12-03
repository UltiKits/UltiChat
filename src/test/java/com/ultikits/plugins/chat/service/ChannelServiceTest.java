package com.ultikits.plugins.chat.service;

import com.ultikits.plugins.chat.UltiChat;
import com.ultikits.plugins.chat.config.ChannelConfig;
import com.ultikits.plugins.chat.utils.ChatTestHelper;
import com.ultikits.ultitools.annotations.Autowired;
import com.ultikits.ultitools.testkit.UltiToolsTest;
import com.ultikits.ultitools.testkit.config.ConfigOverride;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.*;

import java.util.*;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

@UltiToolsTest(value = UltiChat.class, config = @ConfigOverride(module = UltiChat.class,
        file = "config/channels.yml", key = "channels.channels", value = """
        {global: {display-name: '&f[Global]', format: '{display}&f: {message}', permission: '', range: -1, cross-world: true},
         local: {display-name: '&a[Local]', format: '{display}&7: {message}', permission: '', range: 100, cross-world: false},
         staff: {display-name: '&c[Staff]', format: '&c[Staff] &f{player}&7: {message}', permission: 'ultichat.channel.staff', range: -1, cross-world: true}}
        """))
@DisplayName("ChannelService Tests")
class ChannelServiceTest {

    @Autowired private ChannelConfig config;
    @Autowired private ChannelService service;
    private String originalDefault;
    private Map<String, Map<String, Object>> originalChannels;

    @BeforeEach
    void rememberConfiguration() {
        originalDefault = config.getDefaultChannel();
        originalChannels = config.getChannels();
    }

    @AfterEach
    void restoreConfiguration() {
        config.setDefaultChannel(originalDefault);
        config.setChannels(originalChannels);
    }

    private Map<String, Map<String, Object>> copyChannels() {
        var copy = new LinkedHashMap<String, Map<String, Object>>();
        originalChannels.forEach((name, settings) -> copy.put(name, new LinkedHashMap<>(settings)));
        return copy;
    }

    // ==================== getPlayerChannel Tests ====================

    @Nested
    @DisplayName("getPlayerChannel Tests")
    class GetPlayerChannelTests {

        @Test
        @DisplayName("Should return default channel for unassigned player")
        void shouldReturnDefaultForUnassigned() {
            UUID playerId = UUID.randomUUID();
            assertThat(service.getPlayerChannel(playerId)).isEqualTo("global");
        }

        @Test
        @DisplayName("Should return assigned channel for player")
        void shouldReturnAssignedChannel() {
            UUID playerId = UUID.randomUUID();
            service.setPlayerChannel(playerId, "staff");
            assertThat(service.getPlayerChannel(playerId)).isEqualTo("staff");
        }

        @Test
        @DisplayName("Should return default after player removed")
        void shouldReturnDefaultAfterRemoval() {
            UUID playerId = UUID.randomUUID();
            service.setPlayerChannel(playerId, "staff");
            service.removePlayer(playerId);
            assertThat(service.getPlayerChannel(playerId)).isEqualTo("global");
        }
    }

    // ==================== default channel that names no defined channel (UltiKits/UltiChat#44) ====================

    @Nested
    @DisplayName("A default channel that names no defined channel (UltiKits/UltiChat#44)")
    class UndefinedDefaultChannelTests {

        @Test
        @DisplayName("a new player lands in global when the default names nothing and global is defined")
        void fallsBackToGlobal() {
            config.setDefaultChannel("lobby");

            assertThat(service.getPlayerChannel(UUID.randomUUID())).isEqualTo("global");
        }

        @Test
        @DisplayName("a new player lands in the first defined channel in file order when global is not defined either")
        void fallsBackToTheFirstDefinedChannel() {
            Map<String, Map<String, Object>> defined = new LinkedHashMap<>();
            defined.put("staff", new HashMap<String, Object>());
            defined.put("local", new HashMap<String, Object>());
            config.setChannels(defined);
            config.setDefaultChannel("global");

            assertThat(service.getPlayerChannel(UUID.randomUUID())).isEqualTo("staff");
        }

        private Map<String, Object> gated(String permission) {
            Map<String, Object> def = new HashMap<>();
            def.put("permission", permission);
            return def;
        }

        @Test
        @DisplayName("the fallback skips a channel that needs a permission: staff first in file order is not where new players land")
        void fallbackSkipsAChannelThatNeedsAPermission() {
            Map<String, Map<String, Object>> defined = new LinkedHashMap<>();
            defined.put("staff", gated("ultichat.channel.staff"));
            defined.put("survival", gated(""));
            defined.put("local", new HashMap<String, Object>());
            config.setChannels(defined);
            config.setDefaultChannel("global");

            assertThat(service.getPlayerChannel(UUID.randomUUID())).isEqualTo("survival");
        }

        @Test
        @DisplayName("a global channel that needs a permission is not the fallback either")
        void aGatedGlobalIsNotTheFallback() {
            Map<String, Map<String, Object>> defined = new LinkedHashMap<>();
            defined.put("global", gated("ultichat.channel.global"));
            defined.put("local", new HashMap<String, Object>());
            config.setChannels(defined);
            config.setDefaultChannel("lobby");

            assertThat(service.getPlayerChannel(UUID.randomUUID())).isEqualTo("local");
        }

        @Test
        @DisplayName("when every defined channel needs a permission, the configured name stays and nobody is placed in a gated channel")
        void everyChannelGatedKeepsTheConfiguredName() {
            Map<String, Map<String, Object>> defined = new LinkedHashMap<>();
            defined.put("staff", gated("ultichat.channel.staff"));
            defined.put("vip", gated("ultichat.channel.vip"));
            config.setChannels(defined);
            config.setDefaultChannel("global");

            assertThat(service.getPlayerChannel(UUID.randomUUID())).isEqualTo("global");
        }

        @Test
        @DisplayName("a default that names a defined channel is used as written, even one that needs a permission (an explicit choice)")
        void explicitGatedDefaultIsUsedAsWritten() {
            Map<String, Map<String, Object>> defined = new LinkedHashMap<>();
            defined.put("staff", gated("ultichat.channel.staff"));
            config.setChannels(defined);
            config.setDefaultChannel("staff");

            assertThat(service.getPlayerChannel(UUID.randomUUID())).isEqualTo("staff");
        }

        @Test
        @DisplayName("a default that names a defined channel is used as written, global defined or not")
        void definedDefaultIsUsed() {
            config.setDefaultChannel("local");

            assertThat(service.getPlayerChannel(UUID.randomUUID())).isEqualTo("local");
        }

        @Test
        @DisplayName("with no channel defined the configured name stays, and chat reaches everyone, unfiltered by range or world")
        void noChannelDefinedKeepsTheConfiguredNameAndChatStillReachesEveryone() {
            config.setChannels(new LinkedHashMap<String, Map<String, Object>>());
            config.setDefaultChannel("global");
            World far = ChatTestHelper.createMockWorld("far");
            Player sender = ChatTestHelper.createMockPlayer("Sender", UUID.randomUUID());
            Player elsewhere = ChatTestHelper.createMockPlayerAt("Elsewhere", UUID.randomUUID(), far, 5000, 64, 5000);

            assertThat(service.getPlayerChannel(sender.getUniqueId())).isEqualTo("global");
            assertThat(service.filterRecipients(sender, new HashSet<>(Arrays.asList(sender, elsewhere))))
                    .containsExactlyInAnyOrder(sender, elsewhere);
        }
    }

    // ==================== setPlayerChannel Tests ====================

    @Nested
    @DisplayName("setPlayerChannel Tests")
    class SetPlayerChannelTests {

        @Test
        @DisplayName("Should update channel assignment")
        void shouldUpdateChannel() {
            UUID playerId = UUID.randomUUID();
            service.setPlayerChannel(playerId, "local");
            assertThat(service.getPlayerChannel(playerId)).isEqualTo("local");

            service.setPlayerChannel(playerId, "staff");
            assertThat(service.getPlayerChannel(playerId)).isEqualTo("staff");
        }

        @Test
        @DisplayName("Should handle multiple players independently")
        void shouldHandleMultiplePlayers() {
            UUID player1 = UUID.randomUUID();
            UUID player2 = UUID.randomUUID();

            service.setPlayerChannel(player1, "local");
            service.setPlayerChannel(player2, "staff");

            assertThat(service.getPlayerChannel(player1)).isEqualTo("local");
            assertThat(service.getPlayerChannel(player2)).isEqualTo("staff");
        }
    }

    // ==================== getChannelDef Tests ====================

    @Nested
    @DisplayName("getChannelDef Tests")
    class GetChannelDefTests {

        @Test
        @DisplayName("Should return channel definition for existing channel")
        void shouldReturnDefForExisting() {
            Map<String, Object> def = service.getChannelDef("global");
            assertThat(def).isNotNull();
            assertThat(def.get("display-name")).isEqualTo("&f[Global]");
        }

        @Test
        @DisplayName("Should return null for non-existent channel")
        void shouldReturnNullForNonExistent() {
            assertThat(service.getChannelDef("nonexistent")).isNull();
        }

        @Test
        @DisplayName("Should return null for null channel name")
        void shouldReturnNullForNullName() {
            assertThat(service.getChannelDef(null)).isNull();
        }

        @Test
        @DisplayName("Should return null when channels map is null")
        void shouldReturnNullWhenChannelsNull() {
            config.setChannels(null);
            assertThat(service.getChannelDef("global")).isNull();
        }
    }

    // ==================== getChannelDisplayName Tests ====================

    @Nested
    @DisplayName("getChannelDisplayName Tests")
    class GetChannelDisplayNameTests {

        @Test
        @DisplayName("Should return colorized display name")
        void shouldReturnColorizedName() {
            String name = service.getChannelDisplayName("global");
            assertThat(name).contains("[Global]");
        }

        @Test
        @DisplayName("Should return channel name for unknown channel")
        void shouldReturnChannelNameForUnknown() {
            assertThat(service.getChannelDisplayName("unknown")).isEqualTo("unknown");
        }

        @Test
        @DisplayName("Should return channel name when display-name is null")
        void shouldReturnChannelNameWhenDisplayNull() {
            Map<String, Map<String, Object>> channels = copyChannels();
            channels.get("global").remove("display-name");
            config.setChannels(channels);

            assertThat(service.getChannelDisplayName("global")).isEqualTo("global");
        }
    }

    // ==================== getChannelFormat Tests ====================

    @Nested
    @DisplayName("getChannelFormat Tests")
    class GetChannelFormatTests {

        @Test
        @DisplayName("Should return a custom format as configured")
        void shouldReturnConfiguredFormat() {
            Map<String, Map<String, Object>> channels = copyChannels();
            channels.get("global").put("format", "{display} {player}: {message}");
            config.setChannels(channels);

            assertThat(service.getChannelFormat("global")).isEqualTo("{display} {player}: {message}");
        }

        @Test
        @DisplayName("Should fall back to the global format for formerly shipped formats")
        void shouldIgnoreFormerlyShippedFormats() {
            assertThat(service.getChannelFormat("global")).isNull();
            assertThat(service.getChannelFormat("local")).isNull();
            assertThat(service.getChannelFormat("staff")).isNull();
        }

        @Test
        @DisplayName("Should return null for an unknown channel")
        void shouldReturnNullForUnknown() {
            assertThat(service.getChannelFormat("unknown")).isNull();
        }

        @Test
        @DisplayName("Should return null when the channel sets no format")
        void shouldReturnNullWhenFormatNull() {
            Map<String, Map<String, Object>> channels = copyChannels();
            channels.get("global").remove("format");
            config.setChannels(channels);

            assertThat(service.getChannelFormat("global")).isNull();
        }
    }

    // ==================== hasChannelPermission Tests ====================

    @Nested
    @DisplayName("hasChannelPermission Tests")
    class HasChannelPermissionTests {

        @Test
        @DisplayName("Should return true when permission is empty")
        void shouldReturnTrueForEmptyPermission() {
            Player player = ChatTestHelper.createMockPlayer("Test", UUID.randomUUID());
            assertThat(service.hasChannelPermission(player, "global")).isTrue();
        }

        @Test
        @DisplayName("Should return true when player has permission")
        void shouldReturnTrueWhenHasPermission() {
            Player player = ChatTestHelper.createMockPlayer("Test", UUID.randomUUID());
            when(player.hasPermission("ultichat.channel.staff")).thenReturn(true);
            assertThat(service.hasChannelPermission(player, "staff")).isTrue();
        }

        @Test
        @DisplayName("Should return false when player lacks permission")
        void shouldReturnFalseWhenLacksPermission() {
            Player player = ChatTestHelper.createMockPlayer("Test", UUID.randomUUID());
            when(player.hasPermission("ultichat.channel.staff")).thenReturn(false);
            assertThat(service.hasChannelPermission(player, "staff")).isFalse();
        }

        @Test
        @DisplayName("Should return false for unknown channel")
        void shouldReturnFalseForUnknown() {
            Player player = ChatTestHelper.createMockPlayer("Test", UUID.randomUUID());
            assertThat(service.hasChannelPermission(player, "nonexistent")).isFalse();
        }

        @Test
        @DisplayName("Should return true when permission field is null")
        void shouldReturnTrueWhenPermissionNull() {
            Map<String, Map<String, Object>> channels = copyChannels();
            channels.get("global").remove("permission");
            config.setChannels(channels);

            Player player = ChatTestHelper.createMockPlayer("Test", UUID.randomUUID());
            assertThat(service.hasChannelPermission(player, "global")).isTrue();
        }
    }

    // ==================== getAvailableChannels Tests ====================

    @Nested
    @DisplayName("getAvailableChannels Tests")
    class GetAvailableChannelsTests {

        @Test
        @DisplayName("Should return channels with empty permission for any player")
        void shouldReturnChannelsWithEmptyPermission() {
            Player player = ChatTestHelper.createMockPlayer("Test", UUID.randomUUID());
            List<String> available = service.getAvailableChannels(player);
            assertThat(available).contains("global", "local");
        }

        @Test
        @DisplayName("Should include permission-gated channel when player has perm")
        void shouldIncludeWhenHasPermission() {
            Player player = ChatTestHelper.createMockPlayer("Test", UUID.randomUUID());
            when(player.hasPermission("ultichat.channel.staff")).thenReturn(true);
            List<String> available = service.getAvailableChannels(player);
            assertThat(available).contains("global", "local", "staff");
        }

        @Test
        @DisplayName("Should exclude permission-gated channel when player lacks perm")
        void shouldExcludeWhenLacksPermission() {
            Player player = ChatTestHelper.createMockPlayer("Test", UUID.randomUUID());
            List<String> available = service.getAvailableChannels(player);
            assertThat(available).doesNotContain("staff");
        }

        @Test
        @DisplayName("Should return empty list when channels map is null")
        void shouldReturnEmptyWhenChannelsNull() {
            config.setChannels(null);
            Player player = ChatTestHelper.createMockPlayer("Test", UUID.randomUUID());
            assertThat(service.getAvailableChannels(player)).isEmpty();
        }
    }

    // ==================== removePlayer Tests ====================

    @Nested
    @DisplayName("removePlayer Tests")
    class RemovePlayerTests {

        @Test
        @DisplayName("Should remove player channel assignment")
        void shouldRemoveAssignment() {
            UUID playerId = UUID.randomUUID();
            service.setPlayerChannel(playerId, "staff");
            service.removePlayer(playerId);
            assertThat(service.getPlayerChannel(playerId)).isEqualTo("global");
        }

        @Test
        @DisplayName("Should handle removing non-existent player gracefully")
        void shouldHandleRemovingNonExistent() {
            UUID playerId = UUID.randomUUID();
            service.removePlayer(playerId);
            assertThat(service.getPlayerChannel(playerId)).isEqualTo("global");
        }
    }

    // ==================== filterRecipients Tests ====================

    @Nested
    @DisplayName("filterRecipients Tests")
    class FilterRecipientsTests {

        private World world;
        private World otherWorld;

        @BeforeEach
        void setUpWorlds() {
            world = ChatTestHelper.createMockWorld("world");
            otherWorld = ChatTestHelper.createMockWorld("nether");
        }

        @Test
        @DisplayName("Should include recipients in same channel")
        void shouldIncludeSameChannel() {
            Player sender = ChatTestHelper.createMockPlayerAt("Sender", UUID.randomUUID(), world, 0, 64, 0);
            Player recipient = ChatTestHelper.createMockPlayerAt("Recipient", UUID.randomUUID(), world, 10, 64, 10);

            service.setPlayerChannel(sender.getUniqueId(), "global");
            service.setPlayerChannel(recipient.getUniqueId(), "global");

            Set<Player> recipients = new HashSet<>(Collections.singletonList(recipient));
            Set<Player> filtered = service.filterRecipients(sender, recipients);

            assertThat(filtered).contains(recipient);
        }

        @Test
        @DisplayName("Should exclude recipients in different channel")
        void shouldExcludeDifferentChannel() {
            Player sender = ChatTestHelper.createMockPlayerAt("Sender", UUID.randomUUID(), world, 0, 64, 0);
            Player recipient = ChatTestHelper.createMockPlayerAt("Recipient", UUID.randomUUID(), world, 10, 64, 10);

            service.setPlayerChannel(sender.getUniqueId(), "global");
            service.setPlayerChannel(recipient.getUniqueId(), "local");

            Set<Player> recipients = new HashSet<>(Collections.singletonList(recipient));
            Set<Player> filtered = service.filterRecipients(sender, recipients);

            assertThat(filtered).doesNotContain(recipient);
        }

        @Test
        @DisplayName("Should include cross-world recipients when cross-world is true")
        void shouldIncludeCrossWorldWhenEnabled() {
            Player sender = ChatTestHelper.createMockPlayerAt("Sender", UUID.randomUUID(), world, 0, 64, 0);
            Player recipient = ChatTestHelper.createMockPlayerAt("Recipient", UUID.randomUUID(), otherWorld, 10, 64, 10);

            service.setPlayerChannel(sender.getUniqueId(), "global");
            service.setPlayerChannel(recipient.getUniqueId(), "global");

            Set<Player> recipients = new HashSet<>(Collections.singletonList(recipient));
            Set<Player> filtered = service.filterRecipients(sender, recipients);

            assertThat(filtered).contains(recipient);
        }

        @Test
        @DisplayName("Should exclude cross-world recipients when cross-world is false")
        void shouldExcludeCrossWorldWhenDisabled() {
            Player sender = ChatTestHelper.createMockPlayerAt("Sender", UUID.randomUUID(), world, 0, 64, 0);
            Player recipient = ChatTestHelper.createMockPlayerAt("Recipient", UUID.randomUUID(), otherWorld, 10, 64, 10);

            service.setPlayerChannel(sender.getUniqueId(), "local");
            service.setPlayerChannel(recipient.getUniqueId(), "local");

            Set<Player> recipients = new HashSet<>(Collections.singletonList(recipient));
            Set<Player> filtered = service.filterRecipients(sender, recipients);

            assertThat(filtered).doesNotContain(recipient);
        }

        @Test
        @DisplayName("Should include recipients within range")
        void shouldIncludeWithinRange() {
            Player sender = ChatTestHelper.createMockPlayerAt("Sender", UUID.randomUUID(), world, 0, 64, 0);
            Player recipient = ChatTestHelper.createMockPlayerAt("Recipient", UUID.randomUUID(), world, 50, 64, 50);

            service.setPlayerChannel(sender.getUniqueId(), "local");
            service.setPlayerChannel(recipient.getUniqueId(), "local");

            Set<Player> recipients = new HashSet<>(Collections.singletonList(recipient));
            Set<Player> filtered = service.filterRecipients(sender, recipients);

            assertThat(filtered).contains(recipient);
        }

        @Test
        @DisplayName("Should exclude recipients outside range")
        void shouldExcludeOutsideRange() {
            Player sender = ChatTestHelper.createMockPlayerAt("Sender", UUID.randomUUID(), world, 0, 64, 0);
            Player recipient = ChatTestHelper.createMockPlayerAt("Recipient", UUID.randomUUID(), world, 200, 64, 200);

            service.setPlayerChannel(sender.getUniqueId(), "local");
            service.setPlayerChannel(recipient.getUniqueId(), "local");

            Set<Player> recipients = new HashSet<>(Collections.singletonList(recipient));
            Set<Player> filtered = service.filterRecipients(sender, recipients);

            assertThat(filtered).doesNotContain(recipient);
        }

        @Test
        @DisplayName("Should include all same-channel recipients when range is unlimited (-1)")
        void shouldIncludeAllWhenRangeUnlimited() {
            Player sender = ChatTestHelper.createMockPlayerAt("Sender", UUID.randomUUID(), world, 0, 64, 0);
            Player recipient = ChatTestHelper.createMockPlayerAt("Recipient", UUID.randomUUID(), world, 10000, 64, 10000);

            service.setPlayerChannel(sender.getUniqueId(), "global");
            service.setPlayerChannel(recipient.getUniqueId(), "global");

            Set<Player> recipients = new HashSet<>(Collections.singletonList(recipient));
            Set<Player> filtered = service.filterRecipients(sender, recipients);

            assertThat(filtered).contains(recipient);
        }

        @Test
        @DisplayName("Should exclude different-world recipients even with range when cross-world is false")
        void shouldExcludeDifferentWorldWithRange() {
            // local channel: range=100, cross-world=false
            Player sender = ChatTestHelper.createMockPlayerAt("Sender", UUID.randomUUID(), world, 0, 64, 0);
            Player recipient = ChatTestHelper.createMockPlayerAt("Recipient", UUID.randomUUID(), otherWorld, 10, 64, 10);

            service.setPlayerChannel(sender.getUniqueId(), "local");
            service.setPlayerChannel(recipient.getUniqueId(), "local");

            Set<Player> recipients = new HashSet<>(Collections.singletonList(recipient));
            Set<Player> filtered = service.filterRecipients(sender, recipients);

            assertThat(filtered).doesNotContain(recipient);
        }

        @Test
        @DisplayName("Should handle null channel def gracefully (unknown channel)")
        void shouldHandleNullChannelDef() {
            Player sender = ChatTestHelper.createMockPlayerAt("Sender", UUID.randomUUID(), world, 0, 64, 0);
            Player recipient = ChatTestHelper.createMockPlayerAt("Recipient", UUID.randomUUID(), world, 10, 64, 10);

            service.setPlayerChannel(sender.getUniqueId(), "unknown");
            service.setPlayerChannel(recipient.getUniqueId(), "unknown");

            Set<Player> recipients = new HashSet<>(Collections.singletonList(recipient));
            Set<Player> filtered = service.filterRecipients(sender, recipients);

            // With null def, defaults to crossWorld=true, range=-1 — should include
            assertThat(filtered).contains(recipient);
        }

        @Test
        @DisplayName("Should filter multiple recipients correctly")
        void shouldFilterMultipleRecipients() {
            Player sender = ChatTestHelper.createMockPlayerAt("Sender", UUID.randomUUID(), world, 0, 64, 0);
            Player inChannel = ChatTestHelper.createMockPlayerAt("InChannel", UUID.randomUUID(), world, 10, 64, 10);
            Player outChannel = ChatTestHelper.createMockPlayerAt("OutChannel", UUID.randomUUID(), world, 20, 64, 20);

            service.setPlayerChannel(sender.getUniqueId(), "global");
            service.setPlayerChannel(inChannel.getUniqueId(), "global");
            service.setPlayerChannel(outChannel.getUniqueId(), "local");

            Set<Player> recipients = new HashSet<>(Arrays.asList(inChannel, outChannel));
            Set<Player> filtered = service.filterRecipients(sender, recipients);

            assertThat(filtered).contains(inChannel);
            assertThat(filtered).doesNotContain(outChannel);
        }

        @Test
        @DisplayName("Should handle empty recipients set")
        void shouldHandleEmptyRecipients() {
            Player sender = ChatTestHelper.createMockPlayerAt("Sender", UUID.randomUUID(), world, 0, 64, 0);
            service.setPlayerChannel(sender.getUniqueId(), "global");

            Set<Player> filtered = service.filterRecipients(sender, new HashSet<Player>());
            assertThat(filtered).isEmpty();
        }

        @Test
        @DisplayName("Should exclude different-world recipients from ranged channel even if 'close' by coords")
        void shouldExcludeDifferentWorldFromRangedChannel() {
            // range > 0 requires same world regardless of cross-world setting
            Player sender = ChatTestHelper.createMockPlayerAt("Sender", UUID.randomUUID(), world, 0, 64, 0);
            Player recipient = ChatTestHelper.createMockPlayerAt("Recipient", UUID.randomUUID(), otherWorld, 0, 64, 0);

            service.setPlayerChannel(sender.getUniqueId(), "local");
            service.setPlayerChannel(recipient.getUniqueId(), "local");

            Set<Player> recipients = new HashSet<>(Collections.singletonList(recipient));
            Set<Player> filtered = service.filterRecipients(sender, recipients);

            assertThat(filtered).doesNotContain(recipient);
        }
    }
}
