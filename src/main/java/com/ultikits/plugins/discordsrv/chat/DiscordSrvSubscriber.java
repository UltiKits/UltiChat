package com.ultikits.plugins.discordsrv.chat;

import github.scarsz.discordsrv.DiscordSRV;
import github.scarsz.discordsrv.api.ListenerPriority;
import github.scarsz.discordsrv.api.Subscribe;
import github.scarsz.discordsrv.api.events.GameChatMessagePreProcessEvent;
import org.bukkit.event.Event;

import java.util.function.Predicate;

/**
 * The only class that names DiscordSRV's types. {@code DiscordSrvSubscription} defines it once per loaded copy of
 * DiscordSRV; nothing else may refer to it. DiscordSRV calls it on its own threads.
 */
public final class DiscordSrvSubscriber implements Runnable {
    private final Predicate<Event> mayForward;

    /** Subscribes. */
    public DiscordSrvSubscriber(Predicate<Event> mayForward) {
        this.mayForward = mayForward;
        DiscordSRV.api.subscribe(this);
    }

    /** First, so that DiscordSRV's alerts and other subscribers see a refused message as cancelled. */
    @Subscribe(priority = ListenerPriority.LOWEST)
    public void refuseFirst(GameChatMessagePreProcessEvent event) {
        check(event);
    }

    /** And last, so that none of them lets it through again. */
    @Subscribe(priority = ListenerPriority.MONITOR)
    public void refuseLast(GameChatMessagePreProcessEvent event) {
        check(event);
    }

    /** DiscordSRV only logs what a subscriber throws and sends the message, so a failed check refuses it too. */
    private void check(GameChatMessagePreProcessEvent event) {
        boolean allowed = false;
        try {
            allowed = mayForward.test(trigger(event));
        } finally {
            if (!allowed) {
                event.setCancelled(true);
            }
        }
    }

    private static Event trigger(GameChatMessagePreProcessEvent event) {
        try {
            return event.getTriggeringBukkitEvent();
        } catch (NoSuchMethodError beforeVersion126) {
            return null;
        }
    }

    /** Unsubscribes. */
    @Override
    public void run() {
        DiscordSRV.api.unsubscribe(this);
    }
}
