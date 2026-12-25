package com.ultikits.plugins.chat.forwarding;

import com.ultikits.plugins.chat.text.ChatText;
import com.ultikits.ultitools.abstracts.UltiToolsPlugin;
import com.ultikits.ultitools.annotations.Autowired;
import com.ultikits.ultitools.annotations.EventListener;
import com.ultikits.ultitools.scheduling.Scheduler;
import com.ultikits.ultitools.scheduling.TaskHandle;
import com.ultikits.ultitools.text.Arg;
import com.ultikits.ultitools.text.Messages;
import org.bukkit.Bukkit;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.server.PluginDisableEvent;
import org.bukkit.event.server.PluginEnableEvent;
import org.bukkit.plugin.Plugin;

/**
 * Applies the channel settings to what DiscordSRV forwards, for as long as DiscordSRV is enabled, whichever of
 * the two is enabled first. Server thread only.
 */
@EventListener
public class DiscordSrvBridge implements Listener {
    private static final String DISCORD_SRV = "DiscordSRV";

    private final UltiToolsPlugin module;
    private final SpokenChannels spokenChannels;
    private final SpokenChannelListener recorder;

    @Autowired
    private Scheduler scheduler;

    @Autowired
    private Messages messages;

    private Plugin connected;
    private DiscordSrvSubscription subscription;
    private TaskHandle ticking;

    public DiscordSrvBridge(UltiToolsPlugin module, SpokenChannels spokenChannels, SpokenChannelListener recorder) {
        this.module = module;
        this.spokenChannels = spokenChannels;
        this.recorder = recorder;
    }

    /** Called when the module loads: DiscordSRV may have been enabled before it. */
    public void start() {
        Plugin discordSrv = Bukkit.getPluginManager().getPlugin(DISCORD_SRV);
        if (discordSrv != null && discordSrv.isEnabled()) {
            connect(discordSrv);
        }
    }

    @EventHandler
    public void onPluginEnable(PluginEnableEvent event) {
        if (event.getPlugin().getName().equals(DISCORD_SRV)) {
            connect(event.getPlugin());
        }
    }

    /**
     * The event comes before DiscordSRV stops, and it can still send what it has queued until then, so the
     * subscription is kept until the next tick.
     */
    @EventHandler
    public void onPluginDisable(PluginDisableEvent event) {
        if (event.getPlugin().getName().equals(DISCORD_SRV)) {
            scheduler.global().runLater(1, () -> {
                if (connected != null && !connected.isEnabled()) {
                    stop();
                }
            });
        }
    }

    private void connect(Plugin discordSrv) {
        if (connected == discordSrv) {
            return;
        }
        stop();
        spokenChannels.start();
        ticking = scheduler.global().runRepeating(1, 1, task -> spokenChannels.tick());
        UltiToolsPlugin.getListenerManager().register(module, SpokenChannelListener.class);
        String version = discordSrv.getDescription().getVersion();
        try {
            subscription = DiscordSrvSubscription.open(discordSrv.getClass().getClassLoader(), spokenChannels::mayForward);
        } catch (ReflectiveOperationException | LinkageError | RuntimeException failure) {
            stop();
            module.getLogger().warn(ChatText.log(messages, "chat.log.discordsrv.unavailable",
                    Arg.string("version", version), Arg.string("error", String.valueOf(failure))));
            return;
        }
        connected = discordSrv;
        if (!subscription.namesTheChatEvent()) {
            module.getLogger().warn(ChatText.log(messages, "chat.log.discordsrv.outdated", Arg.string("version", version)));
        }
    }

    /** Ends the subscription and stops recording; does nothing when there is none. */
    public void stop() {
        DiscordSrvSubscription current = subscription;
        subscription = null;
        connected = null;
        UltiToolsPlugin.getListenerManager().unregister(recorder);
        if (ticking != null) {
            ticking.cancel();
            ticking = null;
        }
        spokenChannels.stop();
        if (current != null) {
            current.close();
        }
    }
}
