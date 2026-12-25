package com.ultikits.plugins.chat.forwarding;

import org.bukkit.event.Event;

import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.InvocationTargetException;
import java.util.Arrays;
import java.util.function.Predicate;

/**
 * One subscription to one loaded copy of DiscordSRV.
 * <p>
 * A plugin manager that reloads DiscordSRV loads its classes again, but a class that names DiscordSRV's types
 * stays linked to the copy it met first and would go on subscribing to that one, unnoticed. So the subscriber
 * is defined anew for each copy, and no other class of this module names DiscordSRV's types.
 */
final class DiscordSrvSubscription {
    /** Outside the module's component-scan package: a scan must not link it when DiscordSRV is absent. */
    private static final String SUBSCRIBER = "com.ultikits.plugins.discordsrv.chat.DiscordSrvSubscriber";
    private static final String CHAT_EVENT = "github.scarsz.discordsrv.api.events.GameChatMessagePreProcessEvent";

    private final Runnable unsubscribe;
    private final boolean namesTheChatEvent;

    private DiscordSrvSubscription(Runnable unsubscribe, boolean namesTheChatEvent) {
        this.unsubscribe = unsubscribe;
        this.namesTheChatEvent = namesTheChatEvent;
    }

    /**
     * @param mayForward asked with the Bukkit event a message came from, {@code null} if DiscordSRV does not say
     * @throws ReflectiveOperationException if this DiscordSRV has no such API, or refuses the subscription
     */
    static DiscordSrvSubscription open(ClassLoader discordSrv, Predicate<Event> mayForward)
            throws ReflectiveOperationException {
        boolean namesTheChatEvent = Arrays.stream(discordSrv.loadClass(CHAT_EVENT).getMethods())
                .anyMatch(method -> method.getName().equals("getTriggeringBukkitEvent"));
        try {
            var subscriber = (Runnable) new SubscriberLoader(discordSrv).loadClass(SUBSCRIBER)
                    .getConstructor(Predicate.class).newInstance(mayForward);
            return new DiscordSrvSubscription(subscriber, namesTheChatEvent);
        } catch (InvocationTargetException failure) {
            throw new ReflectiveOperationException(failure.getCause());
        }
    }

    /** False before DiscordSRV 1.26.0. */
    boolean namesTheChatEvent() {
        return namesTheChatEvent;
    }

    void close() {
        try {
            unsubscribe.run();
        } catch (LinkageError | RuntimeException ignored) {
            // This copy is already unloaded, so it forwards nothing any more.
        }
    }

    private static final class SubscriberLoader extends ClassLoader {
        private final ClassLoader discordSrv;

        SubscriberLoader(ClassLoader discordSrv) {
            super(DiscordSrvSubscription.class.getClassLoader());
            this.discordSrv = discordSrv;
        }

        @Override
        protected Class<?> loadClass(String name, boolean resolve) throws ClassNotFoundException {
            if (name.startsWith("github.scarsz.discordsrv.")) {
                return discordSrv.loadClass(name);
            }
            if (!name.equals(SUBSCRIBER)) {
                return super.loadClass(name, resolve);
            }
            synchronized (getClassLoadingLock(name)) {
                Class<?> loaded = findLoadedClass(name);
                return loaded == null ? findClass(name) : loaded;
            }
        }

        @Override
        protected Class<?> findClass(String name) throws ClassNotFoundException {
            try (InputStream source = getParent().getResourceAsStream(name.replace('.', '/') + ".class")) {
                if (source == null) {
                    throw new ClassNotFoundException(name);
                }
                byte[] code = source.readAllBytes();
                return defineClass(name, code, 0, code.length);
            } catch (IOException failure) {
                throw new ClassNotFoundException(name, failure);
            }
        }
    }
}
