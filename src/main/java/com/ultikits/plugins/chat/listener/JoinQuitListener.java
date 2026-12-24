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

    @EventHandler(priority = EventPriority.HIGH)
    public void onPlayerJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();

        // Custom join message, unless another plugin has cleared it (UltiKits/UltiChat#98)
        if (config.isJoinMessageEnabled() && event.joinMessage() != null) {
            event.joinMessage(config.hasBuiltInJoinMessage()
                    ? sharedPlayerText("chat.defaults.join", player)
                    : colorize(parsePlaceholders(player, config.getJoinMessageFormat())));
        }

        // Welcome message lines
        if (config.isWelcomeEnabled()) {
            sendWelcomeMessage(player);
        }

        // Welcome title
        if (config.isTitleEnabled()) {
            sendWelcomeTitle(player);
        }
    }

    /**
     * Sends the first-join broadcast once every other plugin has had its say on the join message: a
     * cleared one means the player joins unannounced (UltiKits/UltiChat#98). The server sends the join
     * message itself after the event, so the broadcast still comes before it.
     */
    @EventHandler(priority = EventPriority.MONITOR)
    public void afterPlayerJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        if (event.joinMessage() != null && !player.hasPlayedBefore()) {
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
        if (!config.isQuitMessageEnabled() || event.quitMessage() == null) {
            return;
        }

        Player player = event.getPlayer();
        event.quitMessage(config.hasBuiltInQuitMessage()
                ? sharedPlayerText("chat.defaults.quit", player)
                : colorize(parsePlaceholders(player, config.getQuitMessageFormat())));
    }

    private Component sharedPlayerText(String key, Player player) {
        return messages.shared(Text.of(messages.key(key), Arg.string("player", player.getName())));
    }

    private void sendWelcomeMessage(Player player) {
        if (config.hasBuiltInWelcomeLines()) {
            messages.send(player, messages.key("chat.defaults.welcome.divider"));
            messages.send(player, messages.key("chat.defaults.welcome.greeting"), Arg.string("player", player.getName()));
            messages.send(player, messages.key("chat.defaults.welcome.population"),
                    Arg.string("online", String.valueOf(Bukkit.getOnlinePlayers().size())),
                    Arg.string("maximum", String.valueOf(Bukkit.getMaxPlayers())));
            messages.send(player, messages.key("chat.defaults.welcome.divider"));
            return;
        }
        List<String> welcomeLines = config.getWelcomeLines();
        if (welcomeLines == null) {
            return;
        }
        for (String line : welcomeLines) {
            line = parsePlaceholders(player, line);
            player.sendMessage(colorize(line));
        }
    }

    private void sendWelcomeTitle(Player player) {
        Component title = config.hasBuiltInTitleMain()
                ? messages.render(messages.key("chat.defaults.welcome.title"), player)
                : colorize(parsePlaceholders(player, config.getTitleMain()));
        Component subtitle = colorize(parsePlaceholders(player, config.getTitleSub()));
        player.showTitle(Title.title(title, subtitle,
                Title.Times.times(Duration.ofMillis(500), Duration.ofMillis(3500), Duration.ofSeconds(1))));
    }

    /**
     * Stands in for {@code {displayname}} while PlaceholderAPI runs. It holds no '%', so no expansion
     * touches it, and no operator writes it.
     */
    private static final String DISPLAY_NAME_MARKER = "\u0000displayname\u0000";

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
    String parsePlaceholders(Player player, String text) {
        if (text == null) {
            return "";
        }

        String filled = UltiChat.fillOnce(text,
                "%player_name%", player.getName(),
                "{player}", player.getName(),
                "{displayname}", DISPLAY_NAME_MARKER,
                "%online_players%", String.valueOf(Bukkit.getOnlinePlayers().size()),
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
