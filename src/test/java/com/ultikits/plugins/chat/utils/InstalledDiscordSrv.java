package com.ultikits.plugins.chat.utils;

import github.scarsz.configuralize.DynamicConfig;
import github.scarsz.configuralize.Language;
import github.scarsz.discordsrv.DiscordSRV;
import github.scarsz.discordsrv.api.events.GameChatMessagePreProcessEvent;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.server.PluginDisableEvent;
import org.bukkit.event.server.PluginEnableEvent;
import org.mockbukkit.mockbukkit.MockBukkit;
import org.mockbukkit.mockbukkit.ServerMock;
import org.mockbukkit.mockbukkit.plugin.PluginMock;
import org.mockito.MockedStatic;

import java.util.List;
import java.util.concurrent.CompletableFuture;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.when;

/**
 * DiscordSRV's real API manager and events, on a server that has a plugin of that name. Only the static methods
 * of its main class are stubbed: they log through a plugin instance that a unit test does not have.
 */
public final class InstalledDiscordSrv implements AutoCloseable {
    private final ServerMock server;
    private final MockedStatic<DiscordSRV> logging = mockStatic(DiscordSRV.class);
    private PluginMock plugin;

    private InstalledDiscordSrv(ServerMock server) {
        this.server = server;
        var config = mock(DynamicConfig.class);
        when(config.getLanguage()).thenReturn(Language.EN);
        logging.when(DiscordSRV::config).thenReturn(config);
    }

    /** The JAR is there, the plugin is not enabled yet. */
    public static InstalledDiscordSrv notYetEnabled(ServerMock server) {
        return new InstalledDiscordSrv(server);
    }

    public static InstalledDiscordSrv enabled(ServerMock server) {
        var installed = new InstalledDiscordSrv(server);
        installed.enable();
        return installed;
    }

    public void enable() {
        plugin = (PluginMock) server.getPluginManager().getPlugin("DiscordSRV"); // from an earlier test of the class
        if (plugin == null) {
            plugin = MockBukkit.createMockPlugin("DiscordSRV");
        } else {
            server.getPluginManager().enablePlugin(plugin);
        }
    }

    /** What a plugin manager's reload does within one tick: this copy stops and another one takes its place. */
    public void replaceWith(DiscordSrvCopy copy) {
        server.getPluginManager().callEvent(new PluginDisableEvent(plugin));
        server.getPluginManager().callEvent(new PluginEnableEvent(copy.plugin()));
    }

    public void announceEnabledAgain() {
        server.getPluginManager().callEvent(new PluginEnableEvent(plugin));
    }

    /** As Paper does it: the event first, then the plugin stops. */
    public void disable() {
        server.getPluginManager().callEvent(new PluginDisableEvent(plugin));
        server.getPluginManager().disablePlugin(plugin);
    }

    /** DiscordSRV.processChatMessage: the event it calls, on a thread of its own, for a message it is about to send. */
    public static boolean forwards(Player speaker, Event trigger) {
        var event = new GameChatMessagePreProcessEvent("global", null, speaker, trigger);
        return !CompletableFuture.supplyAsync(() -> DiscordSRV.api.callEvent(event)).join().isCancelled();
    }

    /** UltiChat's subscriptions; DiscordSRV's own listeners are not there in a unit test. */
    @SuppressWarnings("unchecked")
    public static List<Object> subscribers() {
        try {
            return (List<Object>) ChatTestHelper.getField(DiscordSRV.api, "apiListeners");
        } catch (Exception failure) {
            throw new AssertionError(failure);
        }
    }

    @Override
    public void close() {
        if (plugin != null && plugin.isEnabled()) {
            disable();
        }
        server.getScheduler().performTicks(2);
        logging.close();
    }
}
