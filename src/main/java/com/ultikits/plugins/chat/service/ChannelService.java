package com.ultikits.plugins.chat.service;

import com.ultikits.plugins.chat.config.ChannelConfig;
import com.ultikits.plugins.chat.text.LegacyConfigText;
import com.ultikits.ultitools.annotations.Autowired;
import com.ultikits.ultitools.annotations.Service;
import com.ultikits.ultitools.text.Arg;
import com.ultikits.ultitools.text.Messages;
import net.kyori.adventure.audience.Audience;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.entity.Player;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;

/**
 * Manages player channel assignments and channel-based recipient filtering.
 * 管理玩家频道分配和基于频道的消息接收者过滤。
 */
@Service
public class ChannelService {

    @Autowired
    private ChannelConfig config;

    @Autowired
    private Messages messages;

    private final Map<UUID, String> playerChannels = new ConcurrentHashMap<>();

    /**
     * Get the channel a player is currently in.
     * Returns the default channel if the player has no assignment.
     */
    public String getPlayerChannel(UUID playerId) {
        return playerChannels.getOrDefault(playerId, resolveDefaultChannel(config));
    }

    /** Capture assignments before scheduling without accessing Bukkit players off-thread. */
    public Function<UUID, String> snapshotChannels() {
        Map<UUID, String> assignments = new HashMap<>(playerChannels);
        String fallback = resolveDefaultChannel(config);
        return id -> assignments.getOrDefault(id, fallback);
    }

    /**
     * The channel a player with no assignment, and a player who has just joined, is placed in
     * (UltiKits/UltiChat#44).
     * <p>
     * The configured {@code channels.default-channel} when a channel of that name is defined. When it
     * is not, {@code global} if that is defined and needs no permission, otherwise the first defined
     * channel in file order that needs none, so a new player is never placed in a channel that does
     * not exist, nor in one {@code /ch <name>} would refuse them. When no such channel is defined the
     * configured name is kept: new players are then all placed in that one undefined channel, whose
     * chat is not filtered by range or world ({@link #filterRecipients} treats an undefined channel as
     * having neither). Static so the load-time check can apply the same rule to the configuration
     * directly.
     *
     * @param config the channel configuration
     * @return the channel name new players are placed in
     */
    public static String resolveDefaultChannel(ChannelConfig config) {
        String configured = config.getDefaultChannel();
        Map<String, Map<String, Object>> defined = config.getChannels();
        if (defined == null || defined.isEmpty() || isDefined(defined, configured)) {
            return configured;
        }
        if (isOpen(defined.get("global"))) {
            return "global";
        }
        for (Map.Entry<String, Map<String, Object>> channel : defined.entrySet()) {
            if (isOpen(channel.getValue())) {
                return channel.getKey();
            }
        }
        return configured;
    }

    /**
     * Moves every player whose tracked channel is no longer defined into the channel {@link #channelFor}
     * picks for them, or {@link #resolveDefaultChannel}'s when they are offline or may use none, and
     * tells each online one in a single line
     * (UltiKits/UltiChat#45). Called after a reload, when a channel may have been removed from
     * {@code channels.channels}: an assignment is otherwise kept as written and points at a channel that
     * does not exist. A player in a defined channel, or already in the fallback, is left alone.
     */
    public void moveFromRemovedChannels() {
        Map<String, Map<String, Object>> defined = config.getChannels();
        String fallback = resolveDefaultChannel(config);
        for (Map.Entry<UUID, String> assignment : playerChannels.entrySet()) {
            String current = assignment.getValue();
            Player player = Bukkit.getPlayer(assignment.getKey());
            String usable = player == null ? null : channelFor(player);
            String target = usable == null ? fallback : usable;
            if (isDefined(defined, current) || target.equals(current)) {
                continue;
            }
            if (!playerChannels.replace(assignment.getKey(), current, target)) {
                continue;
            }
            if (player != null && usable == null) {
                messages.send(player, messages.key("chat.channel.removed.none.usable"), Arg.string("channel", current));
            } else if (player != null) {
                // One pass: a channel name is the operator's own text, shown as written.
                messages.send(player, messages.key("chat.channel.removed.moved"), Arg.string("channel", current),
                        Arg.component("display", displayName(target, player)));
            }
        }
    }

    /**
     * Whether a channel definition is open to every player: it exists and sets no {@code permission}
     * (the rule {@link #hasChannelPermission} applies: a missing or empty permission means everyone).
     */
    public static boolean isOpen(Map<String, Object> def) {
        if (def == null) {
            return false;
        }
        Object permission = def.get("permission");
        return permission == null || permission.toString().isEmpty();
    }

    /**
     * Whether {@code name} is a defined channel: present under {@code channels.channels} with a
     * definition, the rule {@link #getChannelDef} and {@code /ch <name>} already apply.
     */
    public static boolean isDefined(Map<String, Map<String, Object>> defined, String name) {
        return name != null && defined != null && defined.get(name) != null;
    }

    /**
     * Set a player's active channel.
     */
    public void setPlayerChannel(UUID playerId, String channel) {
        playerChannels.put(playerId, channel);
    }

    /**
     * Get the full channel definition map for the given channel name.
     * Returns null if the channel does not exist.
     */
    public Map<String, Object> getChannelDef(String name) {
        if (name == null || config.getChannels() == null) {
            return null;
        }
        return config.getChannels().get(name);
    }

    /**
     * Get the colorized display name for a channel.
     * Returns the channel name if no display-name is configured.
     */
    public String getChannelDisplayName(String channel) {
        Map<String, Object> def = getChannelDef(channel);
        if (def == null) {
            return channel;
        }
        Object displayName = def.get("display-name");
        if (displayName == null) {
            return channel;
        }
        return LegacyConfigText.sectionTemplate(displayName.toString());
    }

    public String getChannelDisplayName(String channel, Audience viewer) {
        String key = builtInDisplayKey(channel);
        return key == null ? getChannelDisplayName(channel) : LegacyComponentSerializer.legacySection()
                .serialize(messages.render(messages.key(key), viewer));
    }

    /** The name to show {@code viewer}, on one line; the id if the display name has no text or the channel is not defined. */
    public Component displayName(String channel, Audience viewer) {
        Component name = LegacyConfigText.sectionText(getChannelDisplayName(channel, viewer).replaceAll("\\R", " "));
        return PlainTextComponentSerializer.plainText().serialize(name).isBlank() ? Component.text(channel) : name;
    }

    public String builtInDisplayKey(String channel) {
        Map<String, Object> definition = getChannelDef(channel);
        if (definition == null || !ChannelConfig.hasBuiltInDisplayName(channel, definition.get("display-name"))) {
            return null;
        }
        return switch (channel) {
            case "global" -> "chat.defaults.channel.global";
            case "local" -> "chat.defaults.channel.local";
            case "staff" -> "chat.defaults.channel.staff";
            default -> throw new IllegalStateException("Unknown built-in channel: " + channel);
        };
    }

    /**
     * Get a channel's own chat format, if it has one.
     * <p>
     * Returns {@code null} -- "use the global format with the display name in front" -- when the
     * channel does not exist or sets no {@code format:}. Otherwise returns the format as written;
     * {@code {display}} in it stands for the channel's display name. Historical formats that were
     * previously removed on startup are ignored without rewriting the file (UltiKits/UltiChat#18).
     *
     * @param channel the channel name
     * @return the channel's own format, or {@code null}
     */
    public String getChannelFormat(String channel) {
        return ownFormat(getChannelDef(channel));
    }

    /**
     * A channel definition's own chat format, by the same rule as {@link #getChannelFormat}:
     * {@code null} for a missing definition or no {@code format:}. Static so the module's load-time
     * checks can apply the rule to the configuration directly.
     *
     * @param def a channel definition from {@code channels.channels}, or {@code null}
     * @return the channel's own format, or {@code null}
     */
    public static String ownFormat(Map<String, Object> def) {
        if (def == null) {
            return null;
        }
        Object format = def.get("format");
        if (format == null || ChannelConfig.isLegacyShippedFormat(format)) {
            return null;
        }
        return format.toString();
    }

    /**
     * Whom a channel's chat reaches.
     *
     * @param range      the distance in blocks within the sender's world, or 0 or less for no limit
     * @param crossWorld whether it reaches other worlds; a positive range never does
     */
    public record Reach(int range, boolean crossWorld) {
    }

    /** The reach of a channel definition; an undefined channel, or a value of the wrong type, sets no limit. */
    public static Reach reachOf(Map<String, Object> def) {
        Object range = def == null ? null : def.get("range");
        Object crossWorld = def == null ? null : def.get("cross-world");
        return new Reach(range instanceof Number number ? number.intValue() : -1, !Boolean.FALSE.equals(crossWorld));
    }

    /**
     * Filter recipients based on channel rules: same channel, its permission, cross-world, and range.
     * A recipient who no longer holds the channel's permission is moved out of it and told
     * (UltiKits/UltiChat#105). Call on the server thread.
     *
     * @param sender     the message sender
     * @param recipients all potential recipients
     * @return the filtered set of recipients who should receive the message
     */
    public Set<Player> filterRecipients(Player sender, Set<Player> recipients) {
        return filterRecipients(sender, recipients, getPlayerChannel(sender.getUniqueId()));
    }

    /** Use the original sending channel even if the sender switched before delivery. */
    public Set<Player> filterRecipients(Player sender, Set<Player> recipients, String senderChannel) {
        Reach reach = reachOf(getChannelDef(senderChannel));
        boolean crossWorld = reach.crossWorld();
        int range = reach.range();

        Set<Player> filtered = new HashSet<>();
        Location senderLoc = sender.getLocation();

        for (Player recipient : recipients) {
            // Must be in the same channel
            String recipientChannel = recipient == sender ? senderChannel : getPlayerChannel(recipient.getUniqueId());
            if (!senderChannel.equals(recipientChannel)) {
                continue;
            }
            if (recipient != sender && !mayUse(recipient, senderChannel)) {
                moveWithoutPermission(recipient, senderChannel, "chat.channel.permission.lost");
                continue;
            }

            // Cross-world check
            if (!crossWorld) {
                if (!sender.getWorld().getName().equals(recipient.getWorld().getName())) {
                    continue;
                }
            }

            // Range check (only applies if range > 0 and same world)
            if (range > 0) {
                if (!sender.getWorld().getName().equals(recipient.getWorld().getName())) {
                    continue;
                }
                double distance = senderLoc.distance(recipient.getLocation());
                if (distance > range) {
                    continue;
                }
            }

            filtered.add(recipient);
        }

        return filtered;
    }

    /**
     * Check if a player has permission to join a channel.
     * Empty or null permission means everyone can access.
     */
    public boolean hasChannelPermission(Player player, String channel) {
        Map<String, Object> def = getChannelDef(channel);
        if (def == null) {
            return false;
        }
        Object permission = def.get("permission");
        if (permission == null || permission.toString().isEmpty()) {
            return true;
        }
        return player.hasPermission(permission.toString());
    }

    /**
     * The channel {@code player} is placed in on joining, or on losing the permission of their channel
     * (UltiKits/UltiChat#105): {@link #resolveDefaultChannel}'s, unless it needs a permission the player
     * lacks; then {@code global} if the player may use it, otherwise the first defined channel in file
     * order they may use. Call on the server thread.
     *
     * @return the channel name, or {@code null} when the player may use none
     */
    public String channelFor(Player player) {
        String fallback = resolveDefaultChannel(config);
        if (mayUse(player, fallback)) {
            return fallback;
        }
        List<String> available = getAvailableChannels(player);
        if (available.contains("global")) {
            return "global";
        }
        return available.isEmpty() ? null : available.getFirst();
    }

    /**
     * Refuses a message to a channel whose permission the sender does not hold: moves the sender as
     * {@link #channelFor} says and tells them, once, that the message was not sent. With no channel to
     * move to, the sender stays and is told they have no permission. Call on the server thread.
     *
     * @return true if the message must not be sent
     */
    public boolean refuseSending(Player sender, String channel) {
        if (mayUse(sender, channel)) {
            return false;
        }
        if (!moveWithoutPermission(sender, channel, "chat.channel.permission.lost.not.sent")) {
            messages.send(sender, messages.key("chat.channel.no.permission"),
                    Arg.component("channel", displayName(channel, sender)));
        }
        return true;
    }

    /** An undefined channel sets no permission: new players may be placed in one ({@link #resolveDefaultChannel}). */
    private boolean mayUse(Player player, String channel) {
        return getChannelDef(channel) == null || hasChannelPermission(player, channel);
    }

    /** @return false if there is no channel to move the player to */
    private boolean moveWithoutPermission(Player player, String from, String key) {
        String target = channelFor(player);
        if (target == null) {
            return false;
        }
        if (!player.isOnline()) {
            return true; // quit while the message waited: the assignment is already gone
        }
        // A switch made while the message waited for the server thread stands.
        String now = playerChannels.compute(player.getUniqueId(),
                (id, current) -> current == null || current.equals(from) ? target : current);
        messages.send(player, messages.key(key), Arg.component("channel", displayName(from, player)),
                Arg.component("display", displayName(now, player)));
        return true;
    }

    /**
     * Get the list of channels the player has permission to access.
     */
    public List<String> getAvailableChannels(Player player) {
        List<String> available = new ArrayList<>();
        if (config.getChannels() == null) {
            return available;
        }
        for (String channelName : config.getChannels().keySet()) {
            if (hasChannelPermission(player, channelName)) {
                available.add(channelName);
            }
        }
        return available;
    }

    /**
     * Remove a player's channel assignment (cleanup on quit).
     */
    public void removePlayer(UUID playerId) {
        playerChannels.remove(playerId);
    }
}
