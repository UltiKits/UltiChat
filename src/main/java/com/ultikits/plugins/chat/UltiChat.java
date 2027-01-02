package com.ultikits.plugins.chat;

import com.ultikits.plugins.chat.config.AnnouncementConfig;
import com.ultikits.plugins.chat.config.AutoReplyConfig;
import com.ultikits.plugins.chat.config.ChannelConfig;
import com.ultikits.plugins.chat.config.ChatConfig;
import com.ultikits.plugins.chat.config.RemovedConfigKeys;
import com.ultikits.plugins.chat.forwarding.DiscordSrvBridge;
import com.ultikits.plugins.chat.listener.MentionSounds;
import com.ultikits.plugins.chat.service.AnnouncementService;
import com.ultikits.plugins.chat.service.AutoReplyService;
import com.ultikits.plugins.chat.service.ChannelService;
import com.ultikits.plugins.chat.service.AntiSpamService;
import com.ultikits.plugins.chat.text.ChatText;
import com.ultikits.ultitools.abstracts.UltiToolsPlugin;
import com.ultikits.ultitools.annotations.Autowired;
import com.ultikits.ultitools.annotations.UltiToolsModule;
import com.ultikits.ultitools.text.Arg;
import com.ultikits.ultitools.text.Messages;
import com.ultikits.ultitools.text.Text;
import net.kyori.adventure.audience.Audience;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.JoinConfiguration;
import org.bukkit.Bukkit;
import net.kyori.adventure.bossbar.BossBar;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;

@UltiToolsModule
public class UltiChat extends UltiToolsPlugin {
    private static final int RELOAD_WARNING_LIMIT = 5;
    private static final int RELOAD_LOCATION_LIMIT = 100;
    // Populated only by a reload hook, never by startup or by unrelated console warnings.
    private List<Text> reloadWarnings;
    private int reloadWarningCount;
    /** No PAPI types in this scanned class: the dependency is optional. */
    private Runnable placeholderCleanup;

    @Autowired
    private Messages messages;

    @Override
    public boolean registerSelf() {
        registerCommandPermissions();
        warnAboutConfiguration();
        refreshAntiSpamSettings();
        registerPlaceholders();
        DiscordSrvBridge discordSrv = discordSrvBridge();
        if (discordSrv != null) {
            discordSrv.start();
        }
        return true;
    }

    private DiscordSrvBridge discordSrvBridge() {
        return getBeanRegistry() == null ? null : getBeanRegistry().getBean(DiscordSrvBridge.class);
    }

    private void registerPlaceholders() {
        if (getBeanRegistry() != null && Bukkit.getPluginManager().isPluginEnabled("PlaceholderAPI")) {
            placeholderCleanup = com.ultikits.plugins.placeholder.chat.UltiChatExpansion.register(
                    this, getConfig(ChannelConfig.class), getBeanRegistry().getBean(ChannelService.class));
            if (placeholderCleanup == null) {
                getLogger().warn(ChatText.log(messages, "chat.log.placeholder.registration.failed"));
            }
        }
    }

    /** Releases what other plugins hold of this module; config reloads deliberately keep the same live registrations. */
    @Override
    protected void onUnregister() {
        DiscordSrvBridge discordSrv = discordSrvBridge();
        if (discordSrv != null) {
            discordSrv.stop();
        }
        if (getBeanRegistry() != null) {
            AnnouncementService announcements = getBeanRegistry().getBean(AnnouncementService.class);
            if (announcements != null) {
                announcements.hideActiveBossBars();
            }
        }
        Runnable cleanup = placeholderCleanup;
        placeholderCleanup = null;
        if (cleanup != null) {
            cleanup.run();
        }
    }

    /**
     * Registers {@code ultichat.channel} (everyone) and {@code ultichat.admin} (operators) with Bukkit unless
     * they are registered already; they are never removed (see {@link ChatPermissions}).
     */
    void registerCommandPermissions() {
        ChatPermissions.register(Bukkit.getPluginManager());
    }

    /**
     * Runs after the framework has reloaded this module's configuration files and rebuilt its
     * language, so the built-in text follows a changed {@code language}, and an operator who edits a
     * file and reloads ({@code /uchat reload} or {@code /ul reload}) is told about it again.
     * Nothing is rescheduled here: the announcement periods are config-bound, and the framework's
     * own reload step reschedules a changed one before this hook runs (UltiTools-Reborn#531).
     */
    @Override
    protected void onReload() {
        reloadWarnings = new ArrayList<>();
        reloadWarningCount = 0;
        warnAboutConfiguration();
        moveFromRemovedChannels();
        refreshAntiSpamSettings();
    }

    /** Publishes effective settings in memory only; never saves an operator configuration file. */
    private void refreshAntiSpamSettings() {
        if (getBeanRegistry() == null) {
            return;
        }
        AntiSpamService service = getBeanRegistry().getBean(AntiSpamService.class);
        if (service != null) {
            service.refreshAutoMuteSettings();
        }
    }

    /**
     * The last reload hook's bounded, localised warning line, or {@code null} for a clean reload.
     * This does not mark the framework report partial: these settings have taken effect in memory.
     * Colour templates before filling them so echoed configuration keys retain literal colour codes.
     */
    public Text getReloadWarning(Audience recipient) {
        if (reloadWarnings == null || reloadWarnings.isEmpty()) {
            return null;
        }
        List<Component> details = new ArrayList<>(reloadWarnings.stream()
                .map(warning -> messages.render(warning, recipient)).toList());
        int remaining = reloadWarningCount - reloadWarnings.size();
        if (remaining > 0) {
            details.add(messages.render(messages.key("chat.config.reload.warning.more"), recipient,
                    Arg.number("count", remaining)));
        }
        return Text.of(messages.key("chat.config.reload.warning"),
                Arg.component("details", Component.join(JoinConfiguration.separator(Component.text("; ")), details)));
    }

    private void addReloadWarning(String key, String location) {
        if (reloadWarnings == null) {
            return;
        }
        reloadWarningCount++;
        if (reloadWarnings.size() >= RELOAD_WARNING_LIMIT) {
            return;
        }
        String singleLine = location.replace('\n', ' ').replace('\r', ' ');
        if (singleLine.length() > RELOAD_LOCATION_LIMIT) {
            singleLine = singleLine.substring(0, RELOAD_LOCATION_LIMIT - 3) + "...";
        }
        reloadWarnings.add(Text.of(messages.key(key), Arg.string("location", singleLine)));
    }

    /**
     * UltiKits/UltiChat#45: after a reload, a player whose tracked channel was removed from
     * {@code channels.channels} is moved to the channel new players land in and told, while channels
     * are enabled.
     */
    private void moveFromRemovedChannels() {
        ChannelConfig channels = getConfig(ChannelConfig.class);
        if (channels == null || !channels.isEnabled() || getBeanRegistry() == null) {
            return;
        }
        ChannelService service = getBeanRegistry().getBean(ChannelService.class);
        if (service != null) {
            service.moveFromRemovedChannels();
        }
    }

    /**
     * Tells the operator about configuration that no longer means what their own file says --
     * keys this version deleted but which an upgraded install still carries (the framework writes
     * a declared default only for a key that is missing, so it never removes one), and a value this
     * version now honours for the first time in a way that loosens detection.
     */
    private void warnAboutConfiguration() {
        RemovedConfigKeys.warnAboutLeftovers(this::operatorConfigFile, getLogger()::warn, messages);
        warnIfDuplicateWindowShortened();
        warnAboutIncompleteChannelFormats();
        warnAboutUndefinedDefaultChannel();
        warnAboutUnusableValues();
    }

    /**
     * UltiKits/UltiChat#44: {@code channels.default-channel} naming no defined channel is named, with the
     * channel new players are placed in instead ({@link ChannelService#resolveDefaultChannel}: one that
     * needs no permission), once per load while channels are enabled. Both the configured name and the channel are the operator's own
     * text, so the line is filled in one pass.
     */
    private void warnAboutUndefinedDefaultChannel() {
        ChannelConfig channels = getConfig(ChannelConfig.class);
        if (channels == null || !channels.isEnabled()) {
            return;
        }
        Map<String, Map<String, Object>> defined = channels.getChannels();
        String configured = channels.getDefaultChannel();
        if (ChannelService.isDefined(defined, configured)) {
            return;
        }
        addReloadWarning("chat.config.reload.warning.fallback", "config/channels.yml:channels.default-channel");
        String used = ChannelService.resolveDefaultChannel(channels);
        String line = ChannelService.isDefined(defined, used)
                ? "chat.log.default.channel.undefined" : "chat.log.default.channel.none.defined";
        getLogger().warn(ChatText.log(messages, line,
                Arg.string("file", operatorConfigFile("config/channels.yml").getPath()),
                Arg.string("channel", String.valueOf(configured)), Arg.string("used", used)));
    }

    /**
     * Names every configuration value this module cannot use as written, with what it does instead
     * (maintainer decision 2026-09-27: refuse and name; a setting falls back to its default with a
     * warning). A boss-bar colour or mention sound that names none is replaced by the shipped one;
     * a response line or command that is not text is left out;
     * a rule whose keyword or whole response is blank never replies;
     * an auto-reply mode other than contains, exact or regex matches as contains; a regular
     * expression that does not compile makes its rule never fire. Before, each happened silently.
     * Every value is the operator's own text, so each line is filled in one pass.
     */
    private void warnAboutUnusableValues() {
        AnnouncementConfig announcements = getConfig(AnnouncementConfig.class);
        if (announcements != null && !isBarColor(announcements.getBossBarColor())) {
            warnUnusable("config/announcements.yml", "announcements.bossbar.color",
                    announcements.getBossBarColor(), AnnouncementConfig.DEFAULT_BOSS_BAR_COLOR);
        }
        ChatConfig chat = getConfig(ChatConfig.class);
        if (chat != null) {
            String sound = chat.getMentionSound();
            if (sound != null && !sound.isEmpty() && MentionSounds.resolve(sound) == null) {
                warnUnusable("config/chat.yml", "mentions.sound", sound, ChatConfig.DEFAULT_MENTION_SOUND);
            }
        }
        AutoReplyConfig autoReply = getConfig(AutoReplyConfig.class);
        if (autoReply == null || autoReply.getRules() == null) {
            return;
        }
        String file = operatorConfigFile("config/autoreply.yml").getPath();
        for (Map.Entry<String, Map<String, Object>> rule : autoReply.getRules().entrySet()) {
            Map<String, Object> def = rule.getValue();
            if (def == null) {
                continue;
            }
            warnAboutIgnoredEntries(file, rule.getKey(), def);
            String unusable = AutoReplyService.unusableKey(rule.getKey(), def);
            if (unusable != null) {
                addReloadWarning("chat.config.reload.warning.disabled",
                        "config/autoreply.yml:autoreply.rules." + rule.getKey() + "." + unusable);
                getLogger().warn(ChatText.log(messages, "chat.log.autoreply.blank",
                        Arg.string("file", file), Arg.string("rule", rule.getKey()), Arg.string("key", unusable)));
            }
            if (def.get("mode") == null) {
                continue;
            }
            String mode = def.get("mode").toString();
            String normalised = mode.toLowerCase(Locale.ROOT);
            if (!"contains".equals(normalised) && !"exact".equals(normalised) && !"regex".equals(normalised)) {
                addReloadWarning("chat.config.reload.warning.fallback",
                        "config/autoreply.yml:autoreply.rules." + rule.getKey() + ".mode");
                getLogger().warn(ChatText.log(messages, "chat.log.autoreply.unknown.mode",
                        Arg.string("file", file), Arg.string("rule", rule.getKey()), Arg.string("value", mode)));
            } else if ("regex".equals(normalised) && def.get("keyword") != null) {
                String keyword = def.get("keyword").toString();
                try {
                    Pattern.compile(keyword);
                } catch (PatternSyntaxException e) {
                    addReloadWarning("chat.config.reload.warning.disabled",
                            "config/autoreply.yml:autoreply.rules." + rule.getKey() + ".keyword");
                    getLogger().warn(ChatText.log(messages, "chat.log.autoreply.invalid.regex",
                            Arg.string("file", file), Arg.string("rule", rule.getKey()), Arg.string("value", keyword),
                            Arg.string("error", e.getDescription())));
                }
            }
        }
    }

    /** UltiKits/UltiChat#116: names each response line and command of a rule that is left out because it is not text. */
    private void warnAboutIgnoredEntries(String file, String rule, Map<String, Object> def) {
        for (AutoReplyService.IgnoredEntry entry : AutoReplyService.ignoredEntries(def)) {
            String location = "config/autoreply.yml:autoreply.rules." + rule + "." + entry.key();
            boolean wholeValue = entry.item() == 0;
            addReloadWarning("chat.config.reload.warning.ignored",
                    wholeValue ? location : location + ", #" + entry.item());
            getLogger().warn(wholeValue
                    ? ChatText.log(messages, "chat.log.autoreply.ignored.value", Arg.string("file", file),
                            Arg.string("rule", rule), Arg.string("key", entry.key()))
                    : ChatText.log(messages, "chat.log.autoreply.ignored.item", Arg.string("file", file),
                            Arg.string("rule", rule), Arg.string("key", entry.key()), Arg.number("item", entry.item())));
        }
    }

    private static boolean isBarColor(String value) {
        if (value == null) {
            return false;
        }
        try {
            BossBar.Color.valueOf(value);
            return true;
        } catch (IllegalArgumentException e) {
            return false;
        }
    }

    private void warnUnusable(String path, String key, String value, String fallback) {
        addReloadWarning("chat.config.reload.warning.fallback", path + ":" + key);
        getLogger().warn(ChatText.log(messages, "chat.log.unusable.value",
                Arg.string("file", operatorConfigFile(path).getPath()), Arg.string("key", key),
                Arg.string("value", String.valueOf(value)), Arg.string("default", fallback)));
    }

    /**
     * UltiKits/UltiChat#16: channel formats now apply. A format an operator edited while it had no
     * effect -- a recoloured copy of a shipped format that names no player, say -- is not one of
     * the legacy strings, so it now applies as written. For each channel whose format is in effect
     * (channels enabled, {@code chat.format-enabled} true) and lacks a sender token or the message
     * token, the operator is told once per load which channel and what to add.
     */
    private void warnAboutIncompleteChannelFormats() {
        ChannelConfig channels = getConfig(ChannelConfig.class);
        ChatConfig chat = getConfig(ChatConfig.class);
        if (channels == null || chat == null || !channels.isEnabled() || !chat.isChatFormatEnabled()
                || channels.getChannels() == null) {
            return;
        }
        for (Map.Entry<String, Map<String, Object>> channel : channels.getChannels().entrySet()) {
            String format = ChannelService.ownFormat(channel.getValue());
            if (format == null) {
                continue;
            }
            boolean sender = format.contains("{player}") || format.contains("{displayname}")
                    || format.contains("%1$s");
            boolean text = format.contains("{message}") || format.contains("%2$s");
            if (sender && text) {
                continue;
            }
            String line = !sender && !text ? "chat.log.channel.format.missing.both"
                    : !sender ? "chat.log.channel.format.missing.sender"
                    : "chat.log.channel.format.missing.message";
            // The channel ID and the format are the operator's own text, so the three placeholders
            // are filled in one pass: a value that happens to contain a placeholder is shown as
            // written, never expanded by a later substitution.
            getLogger().warn(ChatText.log(messages, line,
                    Arg.string("file", operatorConfigFile("config/channels.yml").getPath()),
                    Arg.string("channel", channel.getKey()), Arg.string("format", format)));
        }
    }

    /**
     * {@code template} with each placeholder replaced by its value in a single left-to-right pass, so
     * text inserted for one placeholder is never scanned for another.
     *
     * @param template          the language file's text
     * @param placeholdersValues placeholder, value, placeholder, value, ...
     * @return the filled text
     */
    public static String fillOnce(String template, String... placeholdersValues) {
        StringBuilder out = new StringBuilder(template.length());
        int i = 0;
        outer:
        while (i < template.length()) {
            for (int p = 0; p + 1 < placeholdersValues.length; p += 2) {
                String placeholder = placeholdersValues[p];
                if (template.startsWith(placeholder, i)) {
                    out.append(placeholdersValues[p + 1]);
                    i += placeholder.length();
                    continue outer;
                }
            }
            out.append(template.charAt(i));
            i++;
        }
        return out.toString();
    }

    /**
     * UltiKits/UltiChat#14: {@code anti-spam.duplicate-window} used to be ignored, so a repeat
     * counted however far apart its copies were sent. It now takes effect, and an upgraded server's
     * file still holds the value earlier versions wrote into it (60). Any positive window makes
     * duplicate detection more permissive than it was before the upgrade -- the new default, 0, is
     * the old unlimited rule -- so the operator is told once per load, with the value in force and
     * how to restore the old behaviour.
     */
    private void warnIfDuplicateWindowShortened() {
        ChatConfig chat = getConfig(ChatConfig.class);
        if (chat == null) {
            return;
        }
        int window = chat.getAntiSpamDuplicateWindow();
        if (window <= 0) {
            return;
        }
        // One pass: the server path is inserted as written, never re-read for {SECONDS}/{DEFAULT}.
        getLogger().warn(ChatText.log(messages, "chat.log.duplicate.window.applied",
                Arg.string("file", operatorConfigFile("config/chat.yml").getPath()),
                Arg.number("seconds", window), Arg.number("default", ChatConfig.DEFAULT_DUPLICATE_WINDOW_SECONDS)));
    }

    /**
     * The operator's own copy of one of this module's configuration files.
     * <p>
     * A seam, package-private on purpose. {@code UltiToolsPlugin#getConfigFile} is {@code protected}
     * and {@code final}, so a test can neither call it nor stub it, and a mocked plugin returns
     * {@code null} from it -- without this method the check's wiring could not be asserted at all,
     * only its predicate.
     *
     * @param path a path relative to this module's configuration folder, such as
     *             {@code config/chat.yml}
     * @return the file that path resolves to for this installation
     */
    File operatorConfigFile(String path) {
        return getConfigFile(path);
    }
}
