package com.ultikits.plugins.chat.forwarding;

import com.ultikits.ultitools.annotations.Autowired;
import com.ultikits.ultitools.annotations.EventListener;
import io.papermc.paper.event.player.AsyncChatEvent;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.AsyncPlayerChatEvent;
import org.bukkit.event.player.PlayerQuitEvent;

/**
 * Feeds {@link SpokenChannels}. Registered only while DiscordSRV is enabled ({@link DiscordSrvBridge}): with any
 * listener on AsyncPlayerChatEvent, Paper sends every message through its handling for old plugins first.
 * Cancelled messages are recorded too, because DiscordSRV can be set to send those on.
 */
@SuppressWarnings("deprecation") // AsyncPlayerChatEvent is what DiscordSRV listens to by default
@EventListener(manualRegister = true)
public class SpokenChannelListener implements Listener {

    @Autowired
    private SpokenChannels spokenChannels;

    @EventHandler(priority = EventPriority.LOWEST)
    public void onLegacyChat(AsyncPlayerChatEvent event) {
        spokenChannels.record(event);
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onChat(AsyncChatEvent event) {
        spokenChannels.of(event);
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onChatHandled(AsyncChatEvent event) {
        spokenChannels.handled(event);
    }

    /** Before {@code PlayerChannelListener} removes the assignment. */
    @EventHandler(priority = EventPriority.LOWEST)
    public void onQuit(PlayerQuitEvent event) {
        spokenChannels.remember(event.getPlayer());
    }
}
