package com.ultikits.plugins.chat.config;

import com.ultikits.ultitools.abstracts.AbstractConfigEntity;
import com.ultikits.ultitools.annotations.ConfigEntity;
import com.ultikits.ultitools.annotations.ConfigEntry;
import com.ultikits.ultitools.annotations.config.Range;
import com.ultikits.ultitools.annotations.config.NotEmpty;
import lombok.Getter;
import lombok.Setter;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/**
 * Main chat settings.
 */
@Getter
@Setter
@ConfigEntity("config/chat.yml")
public class ChatConfig extends AbstractConfigEntity {

    /** The join message every earlier version shipped. */
    static final String SHIPPED_JOIN_MESSAGE_FORMAT = "&a[+] &e%player_name% &7joined the server";

    /** The quit message every earlier version shipped. */
    static final String SHIPPED_QUIT_MESSAGE_FORMAT = "&c[-] &e%player_name% &7left the server";

    /** The welcome lines every earlier version shipped. */
    static final List<String> SHIPPED_WELCOME_LINES = Collections.unmodifiableList(Arrays.asList(
            "&7========================================",
            "&6Welcome, &e%player_name%&6!",
            "&7Online: &f%online_players%&7/&f%max_players%",
            "&7========================================"));

    /** The join title every earlier version shipped. */
    static final String SHIPPED_TITLE_MAIN = "&6Welcome Back";

    /** The first-join broadcast every earlier version shipped. */
    static final String SHIPPED_FIRST_JOIN_MESSAGE = "&6Welcome new player &e%player_name%&6!";

    // Chat format
    @ConfigEntry(path = "chat.format-enabled", comment = "{chat.config.comment.chat.format.enabled}", previousComments = "Enable chat formatting / 启用聊天格式化")
    private boolean chatFormatEnabled = true;

    @NotEmpty
    @ConfigEntry(path = "chat.format", comment = "{chat.config.comment.chat.format}", previousComments = "Chat format (PlaceholderAPI supported) / 聊天格式")
    private String chatFormat = "&7[&f%player_world%&7] &f{player}&7: &f{message}";

    // Join/quit
    @ConfigEntry(path = "join-quit.join-message-enabled", comment = "{chat.config.comment.join.quit.join.message.enabled}", previousComments = "Enable custom join message / 启用自定义进入消息")
    private boolean joinMessageEnabled = true;

    @ConfigEntry(path = "join-quit.join-message-format", comment = "{chat.config.comment.join.quit.join.message.format}", previousComments = "Join message format / 进入消息格式")
    private String joinMessageFormat = SHIPPED_JOIN_MESSAGE_FORMAT;

    @ConfigEntry(path = "join-quit.quit-message-enabled", comment = "{chat.config.comment.join.quit.quit.message.enabled}", previousComments = "Enable custom quit message / 启用自定义离开消息")
    private boolean quitMessageEnabled = true;

    @ConfigEntry(path = "join-quit.quit-message-format", comment = "{chat.config.comment.join.quit.quit.message.format}", previousComments = "Quit message format / 离开消息格式")
    private String quitMessageFormat = SHIPPED_QUIT_MESSAGE_FORMAT;

    @ConfigEntry(path = "join-quit.welcome-enabled", comment = "{chat.config.comment.join.quit.welcome.enabled}", previousComments = "Enable welcome message on join / 启用入服欢迎消息")
    private boolean welcomeEnabled = true;

    @ConfigEntry(path = "join-quit.welcome-lines", comment = "{chat.config.comment.join.quit.welcome.lines}", previousComments = "Welcome message lines / 欢迎消息内容")
    private List<String> welcomeLines = new ArrayList<>(SHIPPED_WELCOME_LINES);

    @ConfigEntry(path = "join-quit.title.enabled", comment = "{chat.config.comment.join.quit.title.enabled}", previousComments = "Show title on join / 显示进入标题")
    private boolean titleEnabled = true;

    @ConfigEntry(path = "join-quit.title.main", comment = "{chat.config.comment.join.quit.title.main}", previousComments = "Title main text / 标题主文本")
    private String titleMain = SHIPPED_TITLE_MAIN;

    @ConfigEntry(path = "join-quit.title.sub", comment = "{chat.config.comment.join.quit.title.sub}", previousComments = "Title subtitle / 标题副文本")
    private String titleSub = "&7%player_name%";

    @ConfigEntry(path = "join-quit.first-join-message", comment = "{chat.config.comment.join.quit.first.join.message}", previousComments = "First join broadcast / 首次加入广播")
    private String firstJoinMessage = SHIPPED_FIRST_JOIN_MESSAGE;

    // Mentions
    @ConfigEntry(path = "mentions.enabled", comment = "{chat.config.comment.mentions.enabled}", previousComments = "Enable @player mentions / 启用@提及")
    private boolean mentionsEnabled = true;

    @ConfigEntry(path = "mentions.format", comment = "{chat.config.comment.mentions.format}", previousComments = "Mention highlight format / 提及高亮格式")
    private String mentionFormat = "&e@{player}&r";

    /**
     * The shipped {@code mentions.sound}, also played when the configured value names no sound.
     */
    public static final String DEFAULT_MENTION_SOUND = "ENTITY_EXPERIENCE_ORB_PICKUP";

    @ConfigEntry(path = "mentions.sound", comment = "{chat.config.comment.mentions.sound}", previousComments = "Sound when mentioned / 被提及时的音效")
    private String mentionSound = DEFAULT_MENTION_SOUND;

    @ConfigEntry(path = "mentions.self-mention", comment = "{chat.config.comment.mentions.self.mention}", previousComments = "Allow self-mention / 允许自我提及")
    private boolean selfMention = false;

    // Anti-spam
    @ConfigEntry(path = "anti-spam.enabled", comment = "{chat.config.comment.anti.spam.enabled}", previousComments = "Enable anti-spam / 启用反刷屏")
    private boolean antiSpamEnabled = true;

    @Range(min = 0, max = 60)
    @ConfigEntry(path = "anti-spam.cooldown", comment = "{chat.config.comment.anti.spam.cooldown}", previousComments = "Cooldown between messages (seconds) / 消息间隔(秒)")
    private int antiSpamCooldown = 2;

    @Range(min = 1, max = 20)
    @ConfigEntry(path = "anti-spam.max-duplicate", comment = "{chat.config.comment.anti.spam.max.duplicate}", previousComments = "Max identical messages / 最大重复消息数")
    private int antiSpamMaxDuplicate = 3;

    /**
     * The declared default duplicate window, in seconds: {@code 0}, meaning no window-based expiry,
     * but a player's duplicate history is cleared after 24 hours without messages (a memory bound).
     * Before UltiKits/UltiChat#14 the window was ignored and a repeat counted however far apart its
     * copies were sent. Any positive window weakens that for slow repeats, so the default keeps the
     * old count-only rule, and a positive value is an operator's choice to add a time limit.
     */
    public static final int DEFAULT_DUPLICATE_WINDOW_SECONDS = 0;

    @Range(min = 0, max = 600)
    @ConfigEntry(path = "anti-spam.duplicate-window", comment = "{chat.config.comment.anti.spam.duplicate.window}", previousComments = "Duplicate detection window (seconds; 0 = no window-based expiry, but a player's duplicate history is cleared after 24 hours without messages) / 重复检测窗口(秒；0 = 不按窗口过期，但玩家 24 小时未发消息后其重复记录会被清除)")
    private int antiSpamDuplicateWindow = DEFAULT_DUPLICATE_WINDOW_SECONDS;

    @Range(min = 0, max = 100)
    @ConfigEntry(path = "anti-spam.caps-limit", comment = "{chat.config.comment.anti.spam.caps.limit}", previousComments = "Max uppercase percentage / 最大大写百分比")
    private int antiSpamCapsLimit = 70;

    /** Opt-in only; the removed anti-spam.mute-duration key never enables this feature. */
    @ConfigEntry(path = "anti-spam.auto-mute.enabled", comment = "{chat.config.comment.anti.spam.auto.mute.enabled}", previousComments = "Automatically mute repeat anti-spam offenders (opt-in)")
    private boolean autoMuteEnabled = false;

    @Range(min = 2, max = 20)
    @ConfigEntry(path = "anti-spam.auto-mute.threshold", comment = "{chat.config.comment.anti.spam.auto.mute.threshold}", previousComments = "Refusals needed within the rolling window")
    private int autoMuteThreshold = 3;

    @Range(min = 1, max = 600)
    @ConfigEntry(path = "anti-spam.auto-mute.window", comment = "{chat.config.comment.anti.spam.auto.mute.window}", previousComments = "Rolling refusal window in seconds (inclusive boundary)")
    private int autoMuteWindow = 60;

    @Range(min = 5, max = 600)
    @ConfigEntry(path = "anti-spam.auto-mute.duration", comment = "{chat.config.comment.anti.spam.auto.mute.duration}", previousComments = "Fixed temporary mute duration in seconds; attempts do not extend it")
    private int autoMuteDuration = 30;

    public ChatConfig() {
        super("config/chat.yml");
    }

    public boolean hasBuiltInJoinMessage() {
        return ConfigTextDefaults.isBuiltIn("config_join_message_format", joinMessageFormat, SHIPPED_JOIN_MESSAGE_FORMAT);
    }

    public boolean hasBuiltInQuitMessage() {
        return ConfigTextDefaults.isBuiltIn("config_quit_message_format", quitMessageFormat, SHIPPED_QUIT_MESSAGE_FORMAT);
    }

    public boolean hasBuiltInWelcomeLines() {
        return ConfigTextDefaults.isBuiltIn("config_welcome_lines", welcomeLines, SHIPPED_WELCOME_LINES);
    }

    public boolean hasBuiltInTitleMain() {
        return ConfigTextDefaults.isBuiltIn("config_join_title_main", titleMain, SHIPPED_TITLE_MAIN);
    }

    public boolean hasBuiltInFirstJoinMessage() {
        return ConfigTextDefaults.isBuiltIn("config_first_join_message", firstJoinMessage, SHIPPED_FIRST_JOIN_MESSAGE);
    }
}
