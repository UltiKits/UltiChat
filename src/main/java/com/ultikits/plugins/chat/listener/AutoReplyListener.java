package com.ultikits.plugins.chat.listener;

import com.ultikits.plugins.chat.config.AutoReplyConfig;
import com.ultikits.plugins.chat.service.AutoReplyService;
import com.ultikits.plugins.chat.text.LegacyConfigText;
import com.ultikits.ultitools.annotations.Autowired;
import com.ultikits.ultitools.annotations.EventListener;
import com.ultikits.ultitools.annotations.Scheduled;
import com.ultikits.ultitools.scheduling.Scheduler;
import com.ultikits.ultitools.text.Messages;
import io.papermc.paper.event.player.AsyncChatEvent;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Listener for automatic chat replies based on keyword/regex triggers.
 * <p>
 * Supports contains, exact, and regex match modes with per-rule
 * case sensitivity, permissions, cooldowns, multi-line responses,
 * and console command execution.
 *
 * @author wisdomme
 * @version 1.0.0
 */
@EventListener
public class AutoReplyListener implements Listener {

    /**
     * Records the last time each player triggered an auto-reply for cooldown. An entry older than
     * the longest cooldown the setting accepts can no longer block anyone, so it is dropped when it
     * is read and whenever a reply is recorded; the table holds only players who triggered a reply
     * within that window (UltiKits/UltiChat#34). An entry past the current cooldown but inside that
     * window is kept, so raising the cooldown and reloading still counts it.
     */
    static final Map<UUID, Long> LAST_REPLY_TIME = new ConcurrentHashMap<>();

    private static final long KEEP_MS = AutoReplyConfig.MAX_COOLDOWN_SECONDS * 1000L;

    /**
     * How often {@link #sweepExpiredEntries()} runs, in ticks (60 seconds). A literal period, not
     * config-bound, matching {@code AntiSpamService}'s own housekeeping task: this internal interval
     * is deliberately fixed, so no operator-facing config key is introduced for it.
     */
    private static final int SWEEP_PERIOD_TICKS = 1200;

    @Autowired
    private AutoReplyConfig config;

    @Autowired
    private AutoReplyService autoReplyService;

    @Autowired
    private Scheduler scheduler;

    @Autowired
    private Messages messages;

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPlayerChat(AsyncChatEvent event) {
        String matchingText = LegacyChatMessage.matchingText(event);
        if (!config.isEnabled()) {
            return;
        }

        Player player = event.getPlayer();

        if (player.hasPermission("ultichat.autoreply.bypass")) {
            return;
        }

        if (isOnCooldown(player.getUniqueId())) {
            return;
        }

        Map.Entry<String, Map<String, Object>> match = autoReplyService.findMatch(matchingText);
        if (match == null) {
            return;
        }

        Map<String, Object> rule = match.getValue();

        if (!hasRulePermission(player, rule)) {
            return;
        }

        String responseKey = AutoReplyConfig.isBuiltInRule(match.getKey(), rule)
                ? AutoReplyConfig.builtInResponseKey(match.getKey()) : null;
        List<String> lines = responseKey == null ? autoReplyService.getResponse(rule) : List.of();
        List<String> commands = autoReplyService.getCommands(rule);

        // Always written, unconditionally -- no connection or session check, matching
        // AntiSpamService's own approach (UltiKits/UltiChat#40 review, maintainer decision
        // 2026-09-29): a reply triggered just before a reconnect belongs on this player's own
        // cooldown record regardless of when this write lands. No full-table sweep here any more --
        // see sweepExpiredEntries() (UltiKits/UltiChat#40 review, Codex round 6, confirmed
        // pre-existing rather than caused by any round of this saga: on a server with N players who
        // triggered a reply recently, every subsequent matching message traversed all N entries,
        // making this hot path quadratic in the active population -- present since UltiKits/UltiChat#34
        // added this table, untouched by every round of the reconnect-race review).
        LAST_REPLY_TIME.put(player.getUniqueId(), System.currentTimeMillis());

        // Paper has no chat-delivered event. Two ticks give it time to broadcast the question
        // after AsyncChatEvent returns, but cannot guarantee that order under heavy load.
        scheduler.global().runLater(2, () -> {
            try {
                if (Bukkit.getPlayer(player.getUniqueId()) == player) {
                    sendResponse(player, responseKey, lines);
                }
            } finally {
                executeCommands(player, commands);
            }
        });
    }

    /**
     * Periodic, low-frequency sweep, replacing the full-table scan this class used to run on every
     * matching chat message. {@link #isOnCooldown} still self-evicts a stale entry on its own read
     * path regardless of how recently this last ran, so this exists only so a UUID that stops
     * triggering replies entirely does not hold this table open for the life of the server
     * (UltiKits/UltiChat#34; UltiKits/UltiChat#40 review, Codex round 6).
     */
    @Scheduled(period = SWEEP_PERIOD_TICKS, async = false)
    public void sweepExpiredEntries() {
        long now = System.currentTimeMillis();
        LAST_REPLY_TIME.values().removeIf(time -> now - time >= KEEP_MS);
    }

    private boolean isOnCooldown(UUID playerId) {
        Long lastTime = LAST_REPLY_TIME.get(playerId);
        if (lastTime == null) {
            return false;
        }
        long elapsed = System.currentTimeMillis() - lastTime;
        if (elapsed >= KEEP_MS) {
            LAST_REPLY_TIME.remove(playerId, lastTime);
            return false;
        }
        long cooldownMs = config.getCooldown() * 1000L;
        return elapsed < cooldownMs;
    }

    private boolean hasRulePermission(Player player, Map<String, Object> rule) {
        Object permission = rule.get("permission");
        if (permission == null || permission.toString().isEmpty()) {
            return true;
        }
        return player.hasPermission(permission.toString());
    }

    private void sendResponse(Player player, String responseKey, List<String> lines) {
        if (responseKey != null) {
            messages.send(player, messages.key(responseKey));
        }
        for (String line : lines) {
            player.sendMessage(formatMessage(line, player));
        }
    }

    private void executeCommands(Player player, List<String> commands) {
        for (String cmd : commands) {
            String formatted = cmd.replace("{player}", player.getName());
            Bukkit.dispatchCommand(Bukkit.getConsoleSender(), formatted);
        }
    }

    private Component formatMessage(String message, Player player) {
        String formatted = message.replace("{player}", player.getName());
        return LegacyConfigText.text(formatted);
    }
}
