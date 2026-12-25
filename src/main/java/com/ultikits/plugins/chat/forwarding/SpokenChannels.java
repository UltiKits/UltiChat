package com.ultikits.plugins.chat.forwarding;

import com.google.common.collect.MapMaker;
import com.ultikits.plugins.chat.config.ChannelConfig;
import com.ultikits.plugins.chat.service.ChannelService;
import com.ultikits.ultitools.annotations.Autowired;
import com.ultikits.ultitools.annotations.Service;
import io.papermc.paper.event.player.AbstractChatEvent;
import io.papermc.paper.event.player.AsyncChatEvent;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.player.AsyncPlayerChatEvent;

import java.util.Collections;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;

/**
 * The channel each chat message was spoken in, and whether a forwarding plugin may send the message on.
 * <p>
 * A forwarder decides on a thread of its own, before or after the rest of UltiChat has handled the message, when
 * the player may have switched channels or left and the configuration may have been reloaded. So the decision is
 * made once, as soon as the server calls the first event of a message, and kept with that event for as long as
 * the event itself exists.
 */
@SuppressWarnings("deprecation") // AsyncPlayerChatEvent is what DiscordSRV listens to by default
@Service
public class SpokenChannels {

    /**
     * @param channel     the channel, or {@code null} while channels are off
     * @param forwardable whether the message may leave the server: everyone may read the channel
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

    /** Paper calls AsyncPlayerChatEvent and then AsyncChatEvent for one message, on one thread. */
    private volatile ThreadLocal<Pending> pending;

    /** Starts recording. Nothing is recorded, and the game's own chat takes no notice, while no forwarder is there. */
    void start() {
        pending = new ThreadLocal<>();
    }

    void stop() {
        pending = null;
    }

    void record(AsyncPlayerChatEvent event) {
        ThreadLocal<Pending> current = pending;
        if (current == null) {
            return;
        }
        Spoken spoken = now(event.getPlayer());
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
                    ? earlier.spoken() : now(event.getPlayer());
        });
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

    private Spoken now(Player player) {
        if (!config.isEnabled()) {
            return new Spoken(null, true);
        }
        // In this order: the last channel is remembered before the assignment is removed.
        String channel = channels.getPlayerChannel(player.getUniqueId());
        channel = lastChannels.getOrDefault(player, channel);
        return new Spoken(channel, ChannelService.isOpen(channels.getChannelDef(channel)));
    }
}
