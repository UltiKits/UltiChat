package com.ultikits.plugins.chat.utils;

import github.scarsz.discordsrv.DiscordSRV;
import net.bytebuddy.ByteBuddy;
import net.bytebuddy.asm.MemberRemoval;
import net.bytebuddy.implementation.FixedValue;
import net.bytebuddy.implementation.StubMethod;
import org.bukkit.entity.Player;
import org.bukkit.event.Cancellable;
import org.bukkit.event.Event;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.PluginDescriptionFile;

import java.io.IOException;
import java.lang.reflect.Proxy;
import java.net.URL;
import java.net.URLClassLoader;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static net.bytebuddy.matcher.ElementMatchers.named;

/** DiscordSRV's classes loaded once more, as after a plugin manager reloaded it, with a plugin object of that copy. */
public final class DiscordSrvCopy extends URLClassLoader {
    private static final String PACKAGE = "github.scarsz.discordsrv.";
    private static final String EVENTS = PACKAGE + "api.events.";

    private final Map<String, byte[]> changed = new HashMap<>();
    private final boolean hasApi;
    private final Plugin plugin;

    private DiscordSrvCopy(String version, boolean hasApi) {
        super(new URL[]{DiscordSRV.class.getProtectionDomain().getCodeSource().getLocation()},
                DiscordSrvCopy.class.getClassLoader());
        this.hasApi = hasApi;
        // Logging needs a running plugin, which this copy does not have.
        changed.put(PACKAGE + "DiscordSRV", new ByteBuddy().redefine(DiscordSRV.class)
                .method(named("info")).intercept(StubMethod.INSTANCE).make().getBytes());
        changed.put(PACKAGE + "util.LangUtil$InternalMessage", new ByteBuddy()
                .redefine(github.scarsz.discordsrv.util.LangUtil.InternalMessage.class)
                .method(named("toString")).intercept(FixedValue.value("")).make().getBytes());
        var description = new PluginDescriptionFile("DiscordSRV", version, PACKAGE + "DiscordSRV");
        plugin = (Plugin) Proxy.newProxyInstance(this, new Class<?>[]{Plugin.class}, (proxy, method, arguments) ->
                switch (method.getName()) {
                    case "getName" -> "DiscordSRV";
                    case "getDescription" -> description;
                    case "isEnabled" -> true;
                    default -> throw new UnsupportedOperationException(method.toString());
                });
    }

    public static DiscordSrvCopy current() {
        return new DiscordSrvCopy("1.30.6", true);
    }

    /** Before 1.26.0 the events do not name the Bukkit event that a message came from. */
    public static DiscordSrvCopy withoutTriggeringEvents() throws ClassNotFoundException {
        var copy = new DiscordSrvCopy("1.25.1", true);
        for (String event : List.of("GameEvent", "GameChatMessagePreProcessEvent")) {
            copy.changed.put(EVENTS + event, new ByteBuddy().redefine(Class.forName(EVENTS + event))
                    .visit(new MemberRemoval().stripMethods(named("getTriggeringBukkitEvent"))).make().getBytes());
        }
        return copy;
    }

    /** Another plugin of the same name, such as DiscordSRV 2. */
    public static DiscordSrvCopy withoutTheApi() {
        return new DiscordSrvCopy("2.0.0", false);
    }

    Plugin plugin() {
        return plugin;
    }

    public boolean forwards(Player speaker, Event trigger) throws ReflectiveOperationException {
        Class<?> eventType = loadClass(EVENTS + "GameChatMessagePreProcessEvent");
        Object event = null;
        for (var constructor : eventType.getConstructors()) {
            if (constructor.getParameterCount() == 4) {
                event = constructor.newInstance("global", null, speaker, trigger);
            }
        }
        Object api = api();
        api.getClass().getMethod("callEvent", loadClass(EVENTS + "Event")).invoke(api, event);
        return !((Cancellable) event).isCancelled();
    }

    public List<?> subscribers() throws Exception {
        return (List<?>) ChatTestHelper.getField(api(), "apiListeners");
    }

    private Object api() throws ReflectiveOperationException {
        return loadClass(PACKAGE + "DiscordSRV").getField("api").get(null);
    }

    @Override
    protected Class<?> loadClass(String name, boolean resolve) throws ClassNotFoundException {
        if (!name.startsWith(PACKAGE)) {
            return super.loadClass(name, resolve);
        }
        if (!hasApi) {
            throw new ClassNotFoundException(name);
        }
        synchronized (getClassLoadingLock(name)) {
            Class<?> loaded = findLoadedClass(name);
            if (loaded != null) {
                return loaded;
            }
            byte[] code = changed.get(name);
            return code == null ? findClass(name) : defineClass(name, code, 0, code.length);
        }
    }

    @Override
    public void close() throws IOException {
        super.close();
    }
}
