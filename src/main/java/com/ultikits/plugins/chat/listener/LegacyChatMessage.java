package com.ultikits.plugins.chat.listener;

import io.papermc.paper.event.player.AsyncChatEvent;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;

import java.util.Collections;
import java.util.Map;
import java.util.WeakHashMap;

final class LegacyChatMessage {
    private record Original(Component component, String text) { }

    private static final Map<AsyncChatEvent, Original> ORIGINALS = Collections.synchronizedMap(new WeakHashMap<>());

    private LegacyChatMessage() {
    }

    static void remember(AsyncChatEvent event, String text) {
        ORIGINALS.put(event, new Original(event.message(), text));
    }

    static String matchingText(AsyncChatEvent event) {
        Original original = ORIGINALS.remove(event);
        Component message = event.message();
        if (original != null && original.component() == message) {
            return original.text();
        }
        return LegacyComponentSerializer.legacySection().serialize(message);
    }
}
