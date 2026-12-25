package com.ultikits.plugins.chat.forwarding;

import com.google.common.collect.MapMaker;
import com.ultikits.plugins.chat.config.ChannelConfig;
import com.ultikits.plugins.chat.service.ChannelService;
import com.ultikits.ultitools.annotations.Autowired;
import com.ultikits.ultitools.annotations.Service;
import io.papermc.paper.event.player.AbstractChatEvent;
import io.papermc.paper.event.player.AsyncChatEvent;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.player.AsyncPlayerChatEvent;

import java.util.Collections;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The channel each chat message was spoken in, and whether a forwarding plugin may send the message on.
 * <p>
 * A forwarder decides on a thread of its own, before or after the rest of UltiChat has handled the message, when
 * the player may have switched channels or left and the configuration may have been reloaded. So the decision is
 * made once, as soon as the server calls the first event of a message, and kept with that event for as long as
 * the event itself exists.
 * <p>
 * The server can call that event later than the player sent the message, so a player's messages are forwarded again
 * only {@link #HOLD_TICKS} ticks after they were last in a channel that is not forwarded, and after the last message
 * that was not. The game's own chat does not wait.
 */
@SuppressWarnings("deprecation") // AsyncPlayerChatEvent is what DiscordSRV listens to by default
@Service
public class SpokenChannels {

    static final int HOLD_TICKS = 20;

    /**
     * @param channel     the channel, or {@code null} while channels are off
     * @param forwardable whether the message may leave the server: everyone may read the channel, and the player has
     *                    not just left one that is different
     */
    public record Spoken(String channel, boolean forwardable) {
    }

    private record Pending(UUID speaker, Spoken spoken) {
    }

    @Autowired
    private ChannelConfig config;

    @Autowired
    private ChannelService channels;

    private final Map<Event, Spoken> messages = Collections.synchronizedMap(new WeakHashMap<>());

    /** By connection, not by player: weakKeys compares by identity, and a player who rejoined is a new object. */
    private final Map<Player, String> lastChannels = new MapMaker().weakKeys().makeMap();

    /** The tick each player was last in a channel that is not forwarded; an entry is dropped once it has no effect. */
    private final Map<UUID, Integer> heldSince = new ConcurrentHashMap<>();

    /** Counts {@link #tick()} calls, so that a server that hangs does not shorten the wait. */
    private volatile int now;

    /** Paper calls AsyncPlayerChatEvent and then AsyncChatEvent for one message, on one thread. */
    private volatile ThreadLocal<Pending> pending;

    /**
     * Starts recording. Nothing is recorded, and the game's own chat takes no notice, while no forwarder is there.
     * Which channels the players online were in until now is not known: a module that is replaced starts without them.
     */
    void start() {
        Bukkit.getOnlinePlayers().forEach(player -> hold(player.getUniqueId()));
        pending = new ThreadLocal<>();
    }

    void stop() {
        pending = null;
        heldSince.clear();
    }

    /**
     * Every server tick while recording. Looks at the channel each player is in rather than at each way to leave one:
     * a command, a lost permission, a removed or changed channel, another default channel, channels switched off.
     */
    void tick() {
        int current = now + 1;
        now = current;
        if (config.isEnabled()) {
            for (Player player : Bukkit.getOnlinePlayers()) {
                if (!isOpen(channels.getPlayerChannel(player.getUniqueId()))) {
                    hold(player.getUniqueId());
                }
            }
        }
        heldSince.values().removeIf(since -> current - since > HOLD_TICKS);
    }

    private void hold(UUID player) {
        heldSince.put(player, now);
    }

    void record(AsyncPlayerChatEvent event) {
        ThreadLocal<Pending> current = pending;
        if (current == null) {
            return;
        }
        Spoken spoken = spokenNow(event.getPlayer());
        messages.put(event, spoken);
        current.set(new Pending(event.getPlayer().getUniqueId(), spoken));
    }

    /**
     * The channel of this message, the same for Paper's two events, so that the game and a forwarder never treat
     * one message as spoken in different channels.
     *
     * @return {@code null} while nothing is recorded
     */
    public Spoken of(AsyncChatEvent event) {
        ThreadLocal<Pending> current = pending;
        if (current == null) {
            return null;
        }
        return messages.computeIfAbsent(event, ignored -> {
            Pending earlier = current.get();
            current.remove();
            return earlier != null && earlier.speaker().equals(event.getPlayer().getUniqueId())
                    ? earlier.spoken() : spokenNow(event.getPlayer());
        });
    }

    /** The player's next message may have waited for this one, however long it took. */
    void handled(AsyncChatEvent event) {
        Spoken spoken = messages.get(event);
        if (spoken != null && !spoken.forwardable()) {
            hold(event.getPlayer().getUniqueId());
        }
    }

    /** A message can still be waiting when its sender leaves and their assignment is removed. */
    void remember(Player leaving) {
        lastChannels.put(leaving, channels.getPlayerChannel(leaving.getUniqueId()));
    }

    /**
     * Whether a forwarder may send on the message it took from {@code trigger}. Player chat whose channel is not
     * known is refused while channels are on; an event of another plugin has nothing to do with UltiChat's channels.
     *
     * @param trigger the event the message came from, or {@code null} if the forwarder does not say
     */
    public boolean mayForward(Event trigger) {
        if (trigger != null && !(trigger instanceof AsyncPlayerChatEvent) && !(trigger instanceof AbstractChatEvent)) {
            return true;
        }
        Spoken spoken = trigger == null ? null : messages.get(trigger);
        return spoken == null ? !config.isEnabled() : spoken.forwardable();
    }

    private Spoken spokenNow(Player player) {
        UUID id = player.getUniqueId();
        boolean held = heldSince.containsKey(id);
        if (!config.isEnabled()) {
            return new Spoken(null, !held);
        }
        // In this order: the last channel is remembered before the assignment is removed.
        String channel = channels.getPlayerChannel(id);
        if (Bukkit.getPlayer(id) != player) {
            channel = lastChannels.getOrDefault(player, channel);
        }
        return new Spoken(channel, !held && isOpen(channel));
    }

    private boolean isOpen(String channel) {
        return ChannelService.isOpen(channels.getChannelDef(channel));
    }
}
