package com.ultikits.plugins.chat.service;

import com.ultikits.plugins.chat.config.AnnouncementConfig;
import com.ultikits.plugins.chat.text.LegacyConfigText;
import com.ultikits.ultitools.annotations.Autowired;
import com.ultikits.ultitools.annotations.Scheduled;
import com.ultikits.ultitools.annotations.Service;
import com.ultikits.ultitools.scheduling.Scheduler;
import com.ultikits.ultitools.scheduling.Ticks;
import com.ultikits.ultitools.text.Messages;
import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Scheduled broadcast service for chat, boss bar, and title announcements.
 * 定时广播服务，支持聊天、Boss栏和标题公告。
 *
 * @author wisdomme
 * @version 1.0.0
 */
@Service
public class AnnouncementService {
    private static final List<String> BUILT_IN_CHAT = List.of("chat.defaults.announce.help", "chat.defaults.announce.rules");
    private static final String ANNOUNCEMENT_BODY = "\u0000announcement-body\u0000";

    private final AnnouncementConfig config;
    private final Scheduler scheduler;
    private final Map<BossBar, List<? extends Player>> activeBars = new HashMap<>();

    @Autowired
    private Messages messages;

    private int chatIndex = 0;
    private int bossBarIndex = 0;
    private int titleIndex = 0;

    public AnnouncementService(AnnouncementConfig config, Scheduler scheduler) {
        this.config = config;
        this.scheduler = scheduler;
    }

    /**
     * Broadcast a chat announcement rotating through configured messages.
     * 轮播聊天公告消息。
     */
    @Scheduled(config = AnnouncementConfig.class, periodKey = "announcements.chat.interval")
    public void broadcastChat() {
        if (!config.isChatEnabled()) {
            return;
        }

        boolean builtIn = config.hasBuiltInChatMessages();
        List<String> variants = builtIn ? BUILT_IN_CHAT : config.getChatMessages();
        if (variants.isEmpty()) {
            return;
        }

        Collection<? extends Player> players = Bukkit.getOnlinePlayers();
        if (players.isEmpty()) {
            return;
        }

        String prefix = config.getChatPrefix();
        if (prefix == null) {
            prefix = "";
        }

        String variant = variants.get(chatIndex % variants.size());
        boolean builtInPrefix = config.hasBuiltInChatPrefix();
        for (Player player : players) {
            if (builtInPrefix) {
                Component body = builtIn ? render(variant, player) : LegacyConfigText.text(variant);
                player.sendMessage(Component.text().append(render("chat.defaults.announce.prefix", player),
                        body.colorIfAbsent(NamedTextColor.WHITE)).build());
            } else if (builtIn) {
                Component body = render(variant, player);
                player.sendMessage(LegacyConfigText.text(prefix + ANNOUNCEMENT_BODY).replaceText(builder ->
                        builder.matchLiteral(ANNOUNCEMENT_BODY).replacement(body)));
            } else {
                player.sendMessage(LegacyConfigText.text(prefix + variant));
            }
        }

        chatIndex = (chatIndex + 1) % variants.size();
    }

    /**
     * Show a boss bar announcement rotating through configured messages.
     * 轮播Boss栏公告消息。
     */
    @Scheduled(config = AnnouncementConfig.class, periodKey = "announcements.bossbar.interval")
    public void broadcastBossBar() {
        if (!config.isBossBarEnabled()) {
            return;
        }

        boolean builtIn = config.hasBuiltInBossBarMessages();
        List<String> variants = builtIn ? List.of("chat.defaults.announce.bossbar") : config.getBossBarMessages();
        if (variants.isEmpty()) {
            return;
        }

        Collection<? extends Player> players = Bukkit.getOnlinePlayers();
        if (players.isEmpty()) {
            return;
        }

        String variant = variants.get(bossBarIndex % variants.size());

        BossBar.Color barColor;
        try {
            barColor = BossBar.Color.valueOf(config.getBossBarColor());
        } catch (IllegalArgumentException | NullPointerException e) {
            // Named to the operator at load (UltiChat#warnAboutUnusableValues).
            barColor = BossBar.Color.valueOf(AnnouncementConfig.DEFAULT_BOSS_BAR_COLOR);
        }

        Map<Component, List<Player>> labels = new HashMap<>();
        for (Player player : players) {
            Component label = builtIn ? render(variant, player) : LegacyConfigText.text(variant);
            labels.computeIfAbsent(label, ignored -> new ArrayList<>()).add(player);
        }
        for (Map.Entry<Component, List<Player>> label : labels.entrySet()) {
            BossBar bossBar = BossBar.bossBar(label.getKey(), 1.0f, barColor, BossBar.Overlay.PROGRESS);
            activeBars.put(bossBar, label.getValue());
            label.getValue().forEach(player -> player.showBossBar(bossBar));
            scheduler.global().runLater(Ticks.of(config.getBossBarDuration() * 20L), () -> hideBossBar(bossBar));
        }

        bossBarIndex = (bossBarIndex + 1) % variants.size();
    }

    /**
     * Show a title announcement rotating through configured messages.
     * Uses || separator for title and subtitle.
     * 轮播标题公告消息。使用 || 分隔主标题和副标题。
     */
    @Scheduled(config = AnnouncementConfig.class, periodKey = "announcements.title.interval")
    public void broadcastTitle() {
        if (!config.isTitleEnabled()) {
            return;
        }

        boolean builtIn = config.hasBuiltInTitleMessages();
        List<String> variants = config.getTitleMessages();
        if (!builtIn && variants.isEmpty()) {
            return;
        }

        Collection<? extends Player> players = Bukkit.getOnlinePlayers();
        if (players.isEmpty()) {
            return;
        }

        Title.Times times = Title.Times.times(Ticks.of(config.getTitleFadeIn()), Ticks.of(config.getTitleStay()),
                Ticks.of(config.getTitleFadeOut()));
        if (builtIn) {
            players.forEach(player -> player.showTitle(Title.title(render("chat.defaults.announce.title", player),
                    render("chat.defaults.announce.subtitle", player), times)));
            titleIndex = 0;
            return;
        }

        String raw = variants.get(titleIndex % variants.size());
        String title;
        String subtitle;

        int separatorIdx = raw.indexOf("||");
        if (separatorIdx >= 0) {
            title = raw.substring(0, separatorIdx);
            subtitle = raw.substring(separatorIdx + 2);
        } else {
            title = raw;
            subtitle = "";
        }

        Title display = Title.title(LegacyConfigText.text(title), LegacyConfigText.text(subtitle), times);
        players.forEach(player -> player.showTitle(display));

        titleIndex = (titleIndex + 1) % variants.size();
    }

    private Component render(String key, Player player) {
        return messages.render(messages.key(key), player);
    }

    private void hideBossBar(BossBar bossBar) {
        List<? extends Player> viewers = activeBars.remove(bossBar);
        if (viewers != null) {
            viewers.forEach(player -> player.hideBossBar(bossBar));
        }
    }

    public void hideActiveBossBars() {
        List.copyOf(activeBars.keySet()).forEach(this::hideBossBar);
    }
}
