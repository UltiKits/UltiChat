package com.ultikits.plugins.chat.listener;

import io.papermc.paper.registry.RegistryAccess;
import io.papermc.paper.registry.RegistryKey;
import org.bukkit.NamespacedKey;
import org.bukkit.Registry;
import org.bukkit.Sound;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Properties;

public final class MentionSounds {
    private static final Map<String, NamespacedKey> ALIASES = loadAliases();

    private MentionSounds() {
    }

    static Map<String, NamespacedKey> aliases() {
        return ALIASES;
    }

    public static Sound resolve(String value) {
        String normalized = normalize(value);
        NamespacedKey key = ALIASES.get(normalized);
        if (key == null) {
            key = NamespacedKey.fromString(value.toLowerCase(Locale.ROOT));
            Sound direct = key == null ? null : registry().get(key);
            if (direct != null) {
                return direct;
            }
            key = NativeNames.KEYS.get(normalized);
        }
        return key == null ? null : registry().get(key);
    }

    static Registry<Sound> registry() {
        return RegistryAccess.registryAccess().getRegistry(RegistryKey.SOUND_EVENT);
    }

    private static String normalize(String value) {
        String lower = value.toLowerCase(Locale.ROOT);
        return (lower.startsWith("minecraft:") ? lower.substring("minecraft:".length()) : lower).replace('.', '_');
    }

    private static Map<String, NamespacedKey> loadAliases() {
        Properties properties = new Properties();
        try (var resource = Objects.requireNonNull(MentionSounds.class.getResourceAsStream("/sound-aliases.properties"))) {
            properties.load(resource);
        } catch (IOException exception) {
            throw new UncheckedIOException(exception);
        }
        Map<String, NamespacedKey> aliases = new HashMap<>();
        for (String name : properties.stringPropertyNames()) {
            aliases.put(name, Objects.requireNonNull(NamespacedKey.fromString(properties.getProperty(name))));
        }
        return Map.copyOf(aliases);
    }

    private static class NativeNames {
        private static final Map<String, NamespacedKey> KEYS = minecraftSoundKeys();

        private static Map<String, NamespacedKey> minecraftSoundKeys() {
            Map<String, NamespacedKey> keys = new HashMap<>();
            registry().keyStream().filter(key -> key.getNamespace().equals(NamespacedKey.MINECRAFT))
                    .forEach(key -> keys.putIfAbsent(normalize(key.getKey()), key));
            return Map.copyOf(keys);
        }
    }
}
