package com.ultikits.plugins.chat.listener;

import com.ultikits.plugins.chat.UltiChat;
import com.ultikits.plugins.chat.config.ChatConfig;
import com.ultikits.plugins.chat.text.LegacyConfigText;
import com.ultikits.ultitools.annotations.Autowired;
import com.ultikits.ultitools.annotations.EventListener;
import com.ultikits.ultitools.text.Arg;
import com.ultikits.ultitools.text.Messages;
import com.ultikits.ultitools.text.Text;
import me.clip.placeholderapi.PlaceholderAPI;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;

import java.util.List;
import java.time.Duration;

/**
 * Handles custom join/quit messages, welcome messages, titles, and first-join broadcasts.
 * 处理自定义进入/离开消息、欢迎消息、标题和首次加入广播。
 */
@EventListener
public class JoinQuitListener implements Listener {

    @Autowired
    private ChatConfig config;

    @Autowired
    private Messages messages;

    /** The join whose message UltiChat's own format left empty; no other plugin cleared that one. */
    private PlayerJoinEvent emptiedByOwnFormat;

    @EventHandler(priority = EventPriority.HIGH)
    public void onPlayerJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();

        // Custom join message, unless another plugin has cleared it (UltiKits/UltiChat#98)
        if (config.isJoinMessageEnabled() && !isCleared(event.joinMessage())) {
            event.joinMessage(config.hasBuiltInJoinMessage()
                    ? sharedPlayerText("chat.defaults.join", player)
                    : colorize(parsePlaceholders(player, config.getJoinMessageFormat())));
            emptiedByOwnFormat = isCleared(event.joinMessage()) ? event : null;
        }
    }

    /**
     * Sends the texts that depend on what other plugins do during the join. By now they have hidden
     * players from the joining one, so the welcome texts count the right players (UltiKits/UltiChat#99),
     * and a join message they cleared means the player joins unannounced, without a first-join broadcast
     * (UltiKits/UltiChat#98). The server sends the join message itself after the event, so all of these
     * still come before it.
     */
    @EventHandler(priority = EventPriority.MONITOR)
    public void afterPlayerJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();

        // Welcome message lines
        if (config.isWelcomeEnabled()) {
            sendWelcomeMessage(player);
        }

        // Welcome title
        if (config.isTitleEnabled()) {
            sendWelcomeTitle(player);
        }

        // First join broadcast
        boolean ownEmptyText = event == emptiedByOwnFormat && event.joinMessage() != null;
        emptiedByOwnFormat = null;
        if ((ownEmptyText || !isCleared(event.joinMessage())) && !player.hasPlayedBefore()) {
            String firstJoinMsg = config.getFirstJoinMessage();
            if (config.hasBuiltInFirstJoinMessage()) {
                Bukkit.broadcast(sharedPlayerText("chat.defaults.first.join", player));
            } else if (firstJoinMsg != null && !firstJoinMsg.isEmpty()) {
                firstJoinMsg = parsePlaceholders(player, firstJoinMsg);
                Bukkit.broadcast(colorize(firstJoinMsg));
            }
        }
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onPlayerQuit(PlayerQuitEvent event) {
        if (!config.isQuitMessageEnabled() || isCleared(event.quitMessage())) {
            return;
        }

        Player player = event.getPlayer();
        event.quitMessage(config.hasBuiltInQuitMessage()
                ? sharedPlayerText("chat.defaults.quit", player)
                : colorize(parsePlaceholders(player, config.getQuitMessageFormat())));
    }

    /** Whether the server sends nothing for this join or quit message; the same test as Paper's own. */
    private static boolean isCleared(Component message) {
        return message == null || message.equals(Component.empty());
    }

    private Component sharedPlayerText(String key, Player player) {
        return messages.shared(Text.of(messages.key(key), Arg.string("player", player.getName())));
    }

    private void sendWelcomeMessage(Player player) {
        if (config.hasBuiltInWelcomeLines()) {
            messages.send(player, messages.key("chat.defaults.welcome.divider"));
            messages.send(player, messages.key("chat.defaults.welcome.greeting"), Arg.string("player", player.getName()));
            messages.send(player, messages.key("chat.defaults.welcome.population"),
                    Arg.string("online", String.valueOf(visiblePlayers(player))),
                    Arg.string("maximum", String.valueOf(Bukkit.getMaxPlayers())));
            messages.send(player, messages.key("chat.defaults.welcome.divider"));
            return;
        }
        List<String> welcomeLines = config.getWelcomeLines();
        if (welcomeLines == null) {
            return;
        }
        int online = visiblePlayers(player);
        for (String line : welcomeLines) {
            line = parsePlaceholders(player, line, online);
            player.sendMessage(colorize(line));
        }
    }

    private void sendWelcomeTitle(Player player) {
        int online = visiblePlayers(player);
        Component title = config.hasBuiltInTitleMain()
                ? messages.render(messages.key("chat.defaults.welcome.title"), player)
                : colorize(parsePlaceholders(player, config.getTitleMain(), online));
        Component subtitle = colorize(parsePlaceholders(player, config.getTitleSub(), online));
        player.showTitle(Title.title(title, subtitle,
                Title.Times.times(Duration.ofMillis(500), Duration.ofMillis(3500), Duration.ofSeconds(1))));
    }

    /** Counts the online players this player can see, the player included. */
    private static int visiblePlayers(Player player) {
        return (int) Bukkit.getOnlinePlayers().stream().filter(player::canSee).count();
    }

    /**
     * Stands in for {@code {displayname}} while PlaceholderAPI runs. It holds no '%', so no expansion
     * touches it, and no operator writes it.
     */
    private static final String DISPLAY_NAME_MARKER = "\u0000displayname\u0000";

    /** For the texts every player receives, where {@code %online_players%} counts everyone online. */
    private String parsePlaceholders(Player player, String text) {
        return parsePlaceholders(player, text, Bukkit.getOnlinePlayers().size());
    }

    /**
     * Fills the module's own placeholders, then hands the text to PlaceholderAPI when it is installed
     * (UltiKits/UltiChat#42).
     * <p>
     * The module's own tokens ({@code %player_name%}, {@code {player}}, {@code {displayname}},
     * {@code %online_players%}, {@code %max_players%}) are replaced first and in one pass, because no
     * PlaceholderAPI expansion provides the last two: handing the text over first left them literal
     * in the shipped welcome line. The display name is a nickname the player may have chosen, so it
     * goes in as a marker while PlaceholderAPI runs and is put in as written afterwards: a
     * {@code %token%} inside it is shown as written, never expanded.
     */
    private String parsePlaceholders(Player player, String text, int online) {
        if (text == null) {
            return "";
        }

        String filled = UltiChat.fillOnce(text,
                "%player_name%", player.getName(),
                "{player}", player.getName(),
                "{displayname}", DISPLAY_NAME_MARKER,
                "%online_players%", String.valueOf(online),
                "%max_players%", String.valueOf(Bukkit.getMaxPlayers()));

        if (Bukkit.getPluginManager().getPlugin("PlaceholderAPI") != null) {
            filled = PlaceholderAPI.setPlaceholders(player, filled);
        }
        return filled.replace(DISPLAY_NAME_MARKER, player.getDisplayName());
    }

    Component colorize(String text) {
        return text == null ? Component.empty() : LegacyConfigText.sectionText(LegacyConfigText.sectionTemplate(text));
    }
}
