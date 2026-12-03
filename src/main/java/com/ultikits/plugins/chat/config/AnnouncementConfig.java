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
 * Announcement settings.
 * <p>
 * The three {@code announcements.*.interval} keys are each broadcast's period, in seconds. They
 * were declared but never read before (UltiKits/UltiChat#13); they are now bound to the
 * {@code @Scheduled} methods on {@code AnnouncementService} through the framework's config-bound
 * periods (UltiKits/UltiTools-Reborn#531), so these fields hold the only copy of the defaults. A
 * changed value takes effect at {@code /ul reload} (or {@code /uchat reload}), keeping the task's
 * place in its cycle. The range -- at least 1 second, at most {@code Integer.MAX_VALUE / 20}
 * seconds -- is enforced by the framework's binding, not by {@code @Range} here: an invalid value
 * refuses the module at load and, on reload, is ignored with a warning while the running interval
 * is kept. A {@code @Range} would abort the whole reload instead, because the configuration's own
 * validation failure leaves {@code reloadSelf} before the binding step runs.
 */
@Getter
@Setter
@ConfigEntity("config/announcements.yml")
public class AnnouncementConfig extends AbstractConfigEntity {

    /** The chat prefix every earlier version shipped. */
    static final String SHIPPED_CHAT_PREFIX = "&6[Announcement] &f";

    /** The chat announcements every earlier version shipped. */
    static final List<String> SHIPPED_CHAT_MESSAGES = Collections.unmodifiableList(Arrays.asList(
            "Welcome! Type /help for assistance.",
            "Please follow server rules!"));

    /** The boss bar announcement every earlier version shipped. */
    static final List<String> SHIPPED_BOSSBAR_MESSAGES = Collections.singletonList("&eWelcome to the server!");

    /** The title announcement every earlier version shipped. */
    static final List<String> SHIPPED_TITLE_MESSAGES = Collections.singletonList("&6Welcome!||&7Enjoy your stay");

    // Chat announcements
    @ConfigEntry(path = "announcements.chat.enabled", comment = "{chat.config.comment.announcements.chat.enabled}", previousComments = "Enable chat announcements / 启用聊天公告")
    private boolean chatEnabled = true;

    @ConfigEntry(path = "announcements.chat.interval", comment = "{chat.config.comment.announcements.chat.interval}", previousComments = "Chat announcement interval (seconds) / 聊天公告间隔(秒)")
    private int chatInterval = 300;

    @NotEmpty
    @ConfigEntry(path = "announcements.chat.prefix", comment = "{chat.config.comment.announcements.chat.prefix}", previousComments = "Chat announcement prefix / 聊天公告前缀")
    private String chatPrefix = SHIPPED_CHAT_PREFIX;

    @ConfigEntry(path = "announcements.chat.messages", comment = "{chat.config.comment.announcements.chat.messages}", previousComments = "Chat announcement messages / 聊天公告内容")
    private List<String> chatMessages = new ArrayList<>(SHIPPED_CHAT_MESSAGES);

    // BossBar announcements
    @ConfigEntry(path = "announcements.bossbar.enabled", comment = "{chat.config.comment.announcements.bossbar.enabled}", previousComments = "Enable boss bar announcements / 启用Boss栏公告")
    private boolean bossBarEnabled = false;

    @ConfigEntry(path = "announcements.bossbar.interval", comment = "{chat.config.comment.announcements.bossbar.interval}", previousComments = "Boss bar interval (seconds) / Boss栏间隔(秒)")
    private int bossBarInterval = 60;

    @Range(min = 1, max = 60)
    @ConfigEntry(path = "announcements.bossbar.duration", comment = "{chat.config.comment.announcements.bossbar.duration}", previousComments = "Boss bar display duration (seconds) / Boss栏显示时长(秒)")
    private int bossBarDuration = 10;

    /**
     * The shipped {@code announcements.bossbar.color}, also used when the configured value names no
     * boss-bar colour.
     */
    public static final String DEFAULT_BOSS_BAR_COLOR = "BLUE";

    @ConfigEntry(path = "announcements.bossbar.color", comment = "{chat.config.comment.announcements.bossbar.color}", previousComments = "Boss bar color / Boss栏颜色")
    private String bossBarColor = DEFAULT_BOSS_BAR_COLOR;

    @ConfigEntry(path = "announcements.bossbar.messages", comment = "{chat.config.comment.announcements.bossbar.messages}", previousComments = "Boss bar messages / Boss栏公告内容")
    private List<String> bossBarMessages = new ArrayList<>(SHIPPED_BOSSBAR_MESSAGES);

    // Title announcements
    @ConfigEntry(path = "announcements.title.enabled", comment = "{chat.config.comment.announcements.title.enabled}", previousComments = "Enable title announcements / 启用标题公告")
    private boolean titleEnabled = false;

    @ConfigEntry(path = "announcements.title.interval", comment = "{chat.config.comment.announcements.title.interval}", previousComments = "Title interval (seconds) / 标题间隔(秒)")
    private int titleInterval = 600;

    @Range(min = 0, max = 100)
    @ConfigEntry(path = "announcements.title.fade-in", comment = "{chat.config.comment.announcements.title.fade.in}", previousComments = "Title fade-in (ticks) / 标题淡入(tick)")
    private int titleFadeIn = 10;

    @Range(min = 1, max = 200)
    @ConfigEntry(path = "announcements.title.stay", comment = "{chat.config.comment.announcements.title.stay}", previousComments = "Title stay (ticks) / 标题停留(tick)")
    private int titleStay = 70;

    @Range(min = 0, max = 100)
    @ConfigEntry(path = "announcements.title.fade-out", comment = "{chat.config.comment.announcements.title.fade.out}", previousComments = "Title fade-out (ticks) / 标题淡出(tick)")
    private int titleFadeOut = 20;

    @ConfigEntry(path = "announcements.title.messages", comment = "{chat.config.comment.announcements.title.messages}", previousComments = "Title messages (use || to separate title and subtitle) / 标题公告(用||分隔)")
    private List<String> titleMessages = new ArrayList<>(SHIPPED_TITLE_MESSAGES);

    public AnnouncementConfig() {
        super("config/announcements.yml");
    }

    public boolean hasBuiltInChatPrefix() {
        return ConfigTextDefaults.isBuiltIn("config_announcement_chat_prefix", chatPrefix, SHIPPED_CHAT_PREFIX);
    }

    public boolean hasBuiltInChatMessages() {
        return ConfigTextDefaults.isBuiltIn("config_announcement_chat_messages", chatMessages, SHIPPED_CHAT_MESSAGES);
    }

    public boolean hasBuiltInBossBarMessages() {
        return ConfigTextDefaults.isBuiltIn("config_announcement_bossbar_messages", bossBarMessages, SHIPPED_BOSSBAR_MESSAGES);
    }

    public boolean hasBuiltInTitleMessages() {
        return ConfigTextDefaults.isBuiltIn("config_announcement_title_messages", titleMessages, SHIPPED_TITLE_MESSAGES);
    }
}
