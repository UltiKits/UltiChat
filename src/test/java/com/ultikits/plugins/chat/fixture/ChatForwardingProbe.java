package com.ultikits.plugins.chat.fixture;

import io.papermc.paper.event.player.AsyncChatEvent;
import io.papermc.paper.registry.RegistryAccess;
import io.papermc.paper.registry.RegistryKey;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.NamespacedKey;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.AsyncPlayerChatEvent;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.IOException;
import java.util.Objects;
import java.util.Properties;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.logging.Level;

@SuppressWarnings("deprecation")
public class ChatForwardingProbe extends JavaPlugin implements Listener {
    private static final String PLAYER_NAME = "ChatProbe";
    private final CopyOnWriteArrayList<String> observations = new CopyOnWriteArrayList<>();
    private volatile String result = "waiting";

    @Override
    public void onEnable() {
        getServer().getPluginManager().registerEvents(this, this);
        getCommand("chat-forwarding-probe").setExecutor((sender, command, label, args) -> {
            if (args.length == 1 && args[0].equals("sounds")) {
                try {
                    sender.sendMessage("chat-forwarding-probe: " + checkSoundTargets());
                } catch (IOException | RuntimeException failure) {
                    fail(failure);
                    sender.sendMessage("chat-forwarding-probe: " + result);
                }
                return true;
            }
            if (args.length == 1 && args[0].equals("run") && result.equals("waiting")) {
                result = "running";
                try {
                    Runnable allowed = prepareChat("forwarding probe message");
                    Runnable refused = prepareChat("FORWARDING PROBE MESSAGE");
                    Bukkit.getScheduler().runTaskAsynchronously(this, () -> {
                        try {
                            allowed.run();
                            refused.run();
                            result = String.join(" | ", observations);
                        } catch (RuntimeException failure) {
                            fail(failure);
                        }
                    });
                } catch (ReflectiveOperationException failure) {
                    fail(failure);
                }
            }
            sender.sendMessage("chat-forwarding-probe: " + result);
            return true;
        });
    }

    private String checkSoundTargets() throws IOException {
        var aliases = new Properties();
        try (var resource = Objects.requireNonNull(getResource("sound-aliases.properties"))) {
            aliases.load(resource);
        }
        var registry = RegistryAccess.registryAccess().getRegistry(RegistryKey.SOUND_EVENT);
        var missing = aliases.stringPropertyNames().stream().sorted().filter(alias -> {
            var target = NamespacedKey.fromString(aliases.getProperty(alias));
            return target == null || registry.get(target) == null;
        }).toList();
        return missing.isEmpty() ? aliases.size() + " sound aliases resolve" : "missing sound aliases: " + missing;
    }

    private void fail(Exception failure) {
        getLogger().log(Level.SEVERE, "Paper chat probe failed", failure);
        result = "failed: " + failure;
    }

    private Runnable prepareChat(String content) throws ReflectiveOperationException {
        Class<?> serverType = Class.forName("net.minecraft.server.MinecraftServer");
        Class<?> levelType = Class.forName("net.minecraft.server.level.ServerLevel");
        Class<?> profileType = Class.forName("com.mojang.authlib.GameProfile");
        Class<?> infoType = Class.forName("net.minecraft.server.level.ClientInformation");
        Class<?> playerType = Class.forName("net.minecraft.server.level.ServerPlayer");
        Class<?> messageType = Class.forName("net.minecraft.network.chat.PlayerChatMessage");
        Class<?> processorType = Class.forName("io.papermc.paper.adventure.ChatProcessor");
        Object server = getServer().getClass().getMethod("getServer").invoke(getServer());
        var world = getServer().getWorlds().getFirst();
        Object level = world.getClass().getMethod("getHandle").invoke(world);
        UUID playerId = UUID.randomUUID();
        Object profile = profileType.getConstructor(UUID.class, String.class).newInstance(playerId, PLAYER_NAME);
        Object clientInfo = infoType.getMethod("createDefault").invoke(null);
        Object player = playerType.getConstructor(serverType, levelType, profileType, infoType)
                .newInstance(server, level, profile, clientInfo);
        Object message = messageType.getMethod("unsigned", UUID.class, String.class).invoke(null, playerId, content);
        Object processor = processorType.getConstructor(serverType, playerType, messageType, boolean.class)
                .newInstance(server, player, message, true);
        var process = processorType.getMethod("process");
        return () -> {
            try {
                process.invoke(processor);
            } catch (ReflectiveOperationException failure) {
                throw new IllegalStateException(failure);
            }
        };
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void observeLegacy(AsyncPlayerChatEvent event) {
        if (event.getPlayer().getName().equals(PLAYER_NAME)) {
            observations.add("legacy:" + event.getMessage());
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void observeModern(AsyncChatEvent event) {
        if (event.getPlayer().getName().equals(PLAYER_NAME)) {
            observations.add("modern:" + plain(event));
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void observeModernCancellation(AsyncChatEvent event) {
        if (event.isCancelled() && event.getPlayer().getName().equals(PLAYER_NAME)) {
            observations.add("cancelled:" + plain(event));
        }
    }

    private String plain(AsyncChatEvent event) {
        return PlainTextComponentSerializer.plainText().serialize(event.originalMessage());
    }
}
