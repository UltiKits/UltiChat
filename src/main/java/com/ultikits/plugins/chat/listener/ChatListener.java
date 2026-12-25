package com.ultikits.plugins.chat.listener;

import com.ultikits.plugins.chat.config.ChatConfig;
import com.ultikits.plugins.chat.config.ChannelConfig;
import com.ultikits.plugins.chat.forwarding.SpokenChannels;
import com.ultikits.plugins.chat.service.AntiSpamService;
import com.ultikits.plugins.chat.service.ChannelService;
import com.ultikits.plugins.chat.service.EmojiService;
import com.ultikits.plugins.chat.text.EmojiText;
import com.ultikits.plugins.chat.text.LegacyConfigText;
import com.ultikits.ultitools.annotations.EventListener;
import com.ultikits.ultitools.annotations.Autowired;
import com.ultikits.ultitools.scheduling.Scheduler;
import com.ultikits.ultitools.text.Arg;
import com.ultikits.ultitools.text.Messages;
import io.papermc.paper.chat.ChatRenderer;
import io.papermc.paper.event.player.AsyncChatEvent;
import net.kyori.adventure.audience.Audience;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import me.clip.placeholderapi.PlaceholderAPI;

import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * Main chat event listener that integrates anti-spam, emoji, channel, format, and mention features.
 *
 * @author wisdomme
 * @version 1.0.0
 */
@EventListener
public class ChatListener implements Listener {

    private final ChatConfig chatConfig;
    private final ChannelConfig channelConfig;
    private final AntiSpamService antiSpamService;
    private final ChannelService channelService;
    private final EmojiService emojiService;

    @Autowired
    private Messages messages;

    @Autowired
    private Scheduler scheduler;

    @Autowired
    private SpokenChannels spokenChannels;

    public ChatListener(ChatConfig chatConfig, ChannelConfig channelConfig,
                        AntiSpamService antiSpamService, ChannelService channelService,
                        EmojiService emojiService) {
        this.chatConfig = chatConfig;
        this.channelConfig = channelConfig;
        this.antiSpamService = antiSpamService;
        this.channelService = channelService;
        this.emojiService = emojiService;
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onChat(AsyncChatEvent event) {
        // Other listeners' refusals do not count as UltiChat anti-spam trips.
        if (event.isCancelled()) {
            return;
        }
        // While DiscordSRV is enabled the channel was fixed when the message arrived; null otherwise.
        SpokenChannels.Spoken spoken = spokenChannels.of(event);
        // World, player and sound access must finish on the server thread before dispatch continues.
        if (Bukkit.isPrimaryThread()) {
            processChat(event, spoken != null ? id -> spoken.channel()
                    : channelConfig.isEnabled() ? channelService::getPlayerChannel : null);
        } else {
            Function<UUID, String> channels = spoken != null ? id -> spoken.channel()
                    : channelConfig.isEnabled() ? channelService.snapshotChannels() : null;
            scheduler.global().supply(() -> {
                processChat(event, channels);
                return null;
            }).join();
        }
    }

    private void processChat(AsyncChatEvent event, Function<UUID, String> channels) {
        Player player = event.getPlayer();
        String original = PlainTextComponentSerializer.plainText().serialize(event.message());
        String message = original;

        // Before anti-spam: a message refused here was not sent, so it must not count against the next one.
        String channel = channels != null ? channels.apply(player.getUniqueId()) : null;
        if (channel != null && channelService.refuseSending(player, channel)) {
            event.setCancelled(true);
            return;
        }

        // 1. Anti-spam check
        if (handleAntiSpam(player, message, event)) {
            return;
        }

        // Colour codes the player typed need the permission. Without it they are fixed as text here, before
        // the owner's emoji mappings, whose colours apply for everyone, join the line (UltiKits/UltiChat#107).
        String section = String.valueOf(LegacyComponentSerializer.SECTION_CHAR);
        boolean colored = player.hasPermission("ultichat.color");
        if (!colored) {
            message = message.replace(section, EmojiText.LITERAL_SECTION);
        }

        // 2. Emoji replacement
        if (player.hasPermission("ultichat.emoji")) {
            message = emojiService.replaceEmojis(message);
        }

        // 3. Channel recipient filtering
        if (channel != null) {
            Set<Player> recipients = new HashSet<>();
            for (Audience viewer : event.viewers()) {
                if (viewer instanceof Player recipient) {
                    recipients.add(recipient);
                }
            }
            Set<Player> filtered = channelService.filterRecipients(player, recipients, channel);
            event.viewers().removeIf(viewer -> viewer instanceof Player recipient && !filtered.contains(recipient));
        }

        // 4. Chat format
        Format format = chatConfig.isChatFormatEnabled() ? chatFormat(player, channel) : null;

        String prepared = colored ? LegacyConfigText.sectionTemplate(message) : message;

        // 5. @Mentions
        if (chatConfig.isMentionsEnabled()) {
            prepared = processMentions(player, prepared);
        }

        if (!prepared.equals(original)) {
            event.message(legacyLine(prepared));
            LegacyChatMessage.remember(event, EmojiText.plain(prepared));
        } else if (event.message().equals(Component.text(original))) {
            LegacyChatMessage.remember(event, original);
        }
        if (format != null) {
            applyChatFormat(player, event, format, prepared);
        }
    }

    /**
     * Check anti-spam and cancel the event if the message is spam.
     * @return true if the event was cancelled (caller should return)
     */
    private boolean handleAntiSpam(Player player, String message, AsyncChatEvent event) {
        if (!chatConfig.isAntiSpamEnabled() || player.hasPermission("ultichat.spam.bypass")) {
            return false;
        }
        AntiSpamService.Refusal spamReason = antiSpamService.checkSpam(player, message);
        if (spamReason != null) {
            event.setCancelled(true);
            if (spamReason.seconds() == null) {
                messages.send(player, messages.key(spamReason.key()));
            } else {
                messages.send(player, messages.key(spamReason.key()), Arg.number("seconds", spamReason.seconds()));
            }
            return true;
        }
        // Always recorded, unconditionally, with no connection or session check of any kind here or
        // anywhere else in this method (UltiKits/UltiChat#40 review, maintainer decision 2026-09-29,
        // switching approach rather than adding a fourth connection-scoped guard on top of three that
        // each failed differently: Player#isConnected() (#35) erased a reconnected session's own
        // legitimate state; Bukkit.getPlayer(UUID) == null (the #40 review's own narrowing) left a
        // stale write in place across a reconnect; a per-connection generation number (the #40
        // review, again) turned out to gate the write itself with a check-then-act race of its own.
        // All three treated "a message from before a reconnect landing after it" as something to be
        // gated against. It never was: anti-spam exists precisely to combine what the SAME player
        // sends before and after a reconnect, so this write belongs in that player's own history
        // regardless of when it lands. AntiSpamService now expires an entry purely by elapsed time,
        // with no connection check anywhere in the chain -- see its own class-level notes.
        antiSpamService.recordMessage(player.getUniqueId(), message);
        return false;
    }

    /**
     * Build and apply the chat format string to the event.
     */
    private record Format(String template, String builtInChannel, String world) {
    }

    private static final String CHANNEL_DISPLAY_MARKER = "\u0000channel-display\u0000";

    private Format chatFormat(Player player, String channel) {
        String format = chatConfig.getChatFormat();
        String builtInChannel = null;

        // With channels enabled: the channel's own format if it has one ({display} = its display
        // name), otherwise the global format with the display name in front (UltiKits/UltiChat#16).
        if (channel != null) {
            if (channelService.builtInDisplayKey(channel) != null) {
                builtInChannel = channel;
            }
            String channelDisplay = builtInChannel == null ? channelService.getChannelDisplayName(channel) : CHANNEL_DISPLAY_MARKER;
            String channelFormat = channelService.getChannelFormat(channel);
            if (channelFormat != null) {
                format = channelFormat.replace("{display}", channelDisplay);
            } else {
                format = channelDisplay + " " + format;
            }
        }

        // Replace placeholders. The display name is text the player may control (a nickname), so
        // it holds only a marker until every template step has run, and then goes in as literal
        // text: a "{message}" or a "%placeholder%" in it is shown as written (UltiKits/UltiChat#32).
        format = format.replace("{player}", SOURCE_NAME_MARKER);
        format = format.replace("{displayname}", DISPLAY_NAME_MARKER);
        format = format.replace("{message}", MESSAGE_MARKER);

        format = format.replace("{world}", WORLD_MARKER);

        // Translate color codes in format
        format = LegacyConfigText.sectionTemplate(format);

        // Consume complete PlaceholderAPI variables so their closing percent cannot start a slot.
        format = TEMPLATE_TOKENS.matcher(format).replaceAll(token -> switch (token.group()) {
            case "%1$s" -> SOURCE_NAME_MARKER;
            case "%2$s" -> MESSAGE_MARKER;
            default -> Matcher.quoteReplacement(token.group());
        });
        if (Bukkit.getPluginManager().getPlugin("PlaceholderAPI") != null) {
            format = PlaceholderAPI.setPlaceholders(player, format);
        } else {
            format = format.replace("%player_world%", WORLD_MARKER);
        }
        // Keep the markers through rendering so expansion output stays literal (#88).
        return new Format(format, builtInChannel, format.contains(WORLD_MARKER) ? player.getWorld().getName() : "");
    }

    private void applyChatFormat(Player player, AsyncChatEvent event, Format format, String prepared) {
        String displayName = LegacyConfigText.sectionTemplate(player.getDisplayName());
        Component processed = event.message();
        boolean fromLegacy = processed.equals(legacyLine(prepared));
        event.renderer((source, sourceDisplayName, message, viewer) -> {
            String line = FORMAT_SLOTS.matcher(format.template()).replaceAll(slot -> Matcher.quoteReplacement(switch (slot.group()) {
                case MESSAGE_MARKER -> fromLegacy && message == processed ? prepared : MESSAGE_MARKER;
                case WORLD_MARKER -> format.world();
                default -> displayName;
            }));
            if (format.builtInChannel() != null) {
                line = line.replace(CHANNEL_DISPLAY_MARKER, channelService.getChannelDisplayName(format.builtInChannel(), viewer));
            }
            return legacyLine(line).replaceText(builder -> builder.match(COMPONENT_SLOTS)
                    .replacement((slot, ignored) -> slot.group().equals(SOURCE_NAME_MARKER) ? sourceDisplayName : message));
        });
    }

    private static Component legacyLine(String line) {
        return LegacyConfigText.sectionText(EmojiText.close(line)).replaceText(builder -> builder.matchLiteral(EmojiText.LITERAL_SECTION)
                .replacement(String.valueOf(LegacyComponentSerializer.SECTION_CHAR)));
    }

    /**
     * Stands in for {@code {displayname}} while the format is filled. It holds no '%', '{', '}' or
     * '&', so no template step changes it, and no operator writes it.
     */
    private static final String DISPLAY_NAME_MARKER = "\u0000displayname\u0000";
    private static final String WORLD_MARKER = "\u0000world\u0000";
    private static final String SOURCE_NAME_MARKER = "\u0000source-displayname\u0000";
    private static final String MESSAGE_MARKER = "\u0000source-message\u0000";
    private static final Pattern TEMPLATE_TOKENS = Pattern.compile("%[12]\\$s|%[^%\\s_]+_[^%]*%");
    private static final Pattern FORMAT_SLOTS = Pattern.compile(MESSAGE_MARKER + "|" + DISPLAY_NAME_MARKER + "|" + WORLD_MARKER);
    private static final Pattern COMPONENT_SLOTS = Pattern.compile(SOURCE_NAME_MARKER + "|" + MESSAGE_MARKER);

    private String processMentions(Player sender, String message) {
        Map<String, Player> players = new HashMap<>();
        Map<String, Player> visible = new HashMap<>();
        for (Player online : Bukkit.getOnlinePlayers()) {
            players.put(online.getName(), online);
            if (sender.canSee(online)) {
                visible.put(online.getName(), online);
            }
        }
        if (players.isEmpty() || !message.contains("@")) {
            return message;
        }
        // A player hidden from the sender hears the mention, but takes no part in the text: even a shorter
        // visible name must match as if the hidden player were offline (UltiKits/UltiChat#96).
        mentions(players.keySet(), message).results().map(match -> match.group(1)).distinct()
                .filter(name -> !visible.containsKey(name)).map(players::get).forEach(this::playMentionSound);
        if (visible.isEmpty()) {
            return message;
        }
        Set<String> notified = new HashSet<>();
        return mentions(visible.keySet(), message).replaceAll(match -> {
            String name = match.group(1);
            Player online = visible.get(name);
            if (!chatConfig.isSelfMention() && online.getUniqueId().equals(sender.getUniqueId())) {
                return Matcher.quoteReplacement(match.group());
            }

            if (notified.add(name)) {
                playMentionSound(online);
            }
            String formatted = chatConfig.getMentionFormat().replace("{player}", name);
            return Matcher.quoteReplacement(LegacyConfigText.sectionTemplate(formatted));
        });
    }

    private static Matcher mentions(Set<String> players, String message) {
        // Real names can hold any character, such as the prefix a Bedrock bridge adds; the longest one wins.
        String names = players.stream().sorted(Comparator.comparingInt(String::length).reversed())
                .map(Pattern::quote).collect(Collectors.joining("|"));
        return Pattern.compile("@(" + names + ")(?![A-Za-z0-9_])").matcher(message);
    }

    /**
     * Play the configured mention sound to a player.
     */
    private void playMentionSound(Player player) {
        String soundName = chatConfig.getMentionSound();
        if (soundName == null || soundName.isEmpty()) {
            return;
        }
        // A name that is no sound plays the shipped sound instead; the operator is told at load
        // (UltiChat#warnAboutUnusableValues). An empty value, above, is silence by choice.
        Sound sound = MentionSounds.resolve(soundName);
        if (sound == null) {
            sound = Sound.ENTITY_EXPERIENCE_ORB_PICKUP;
        }
        player.playSound(player.getLocation(), sound, 1.0f, 1.0f);
    }

}
