package com.ultikits.plugins.chat.listener;

import io.papermc.paper.event.player.AsyncChatEvent;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.junit.jupiter.api.Test;

import java.util.Arrays;

import static org.assertj.core.api.Assertions.assertThat;

class ChatEventRegistrationTest {
    @Test
    void chatPipelineAndAutoReplyHandleTheSamePaperEventInOrder() {
        assertHandler(ChatListener.class, EventPriority.LOWEST);
        assertHandler(AutoReplyListener.class, EventPriority.MONITOR);
    }

    private static void assertHandler(Class<?> listener, EventPriority priority) {
        assertThat(Arrays.stream(listener.getDeclaredMethods())
                .filter(method -> method.isAnnotationPresent(EventHandler.class))
                .filter(method -> Arrays.equals(method.getParameterTypes(), new Class<?>[]{AsyncChatEvent.class}))
                .map(method -> method.getAnnotation(EventHandler.class))
                .toList()).as("Paper listener on %s", listener.getSimpleName()).singleElement()
                .satisfies(handler -> {
                    assertThat(handler.priority()).isEqualTo(priority);
                    assertThat(handler.ignoreCancelled()).isTrue();
                });
    }
}
