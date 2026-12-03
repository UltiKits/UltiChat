package com.ultikits.plugins.chat.config;

import com.ultikits.plugins.chat.UltiChat;
import com.ultikits.ultitools.annotations.Autowired;
import com.ultikits.ultitools.testkit.UltiToolsTest;
import com.ultikits.ultitools.text.LocaleResolver;
import com.ultikits.ultitools.text.Messages;
import com.ultikits.ultitools.text.internal.ConfiguredLocaleResolver;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The check that tells an operator a key this module deleted is still sitting in their own file.
 * <p>
 * Deleting a {@code @ConfigEntry} stops the framework writing the key into a fresh file, but does
 * nothing to a file already on disk, so an upgraded server keeps the key and whatever value it held,
 * silently. A check that never fires and a server with no leftover key print the same empty console,
 * so every assertion that the check stays quiet is paired with a positive control over the same file
 * shape with the key present.
 */
@DisplayName("RemovedConfigKeys")
@UltiToolsTest(UltiChat.class)
class RemovedConfigKeysTest {

    @Autowired private Messages messages;
    @Autowired private LocaleResolver locales;

    private static final String ANNOUNCEMENTS_WITH_INTERVALS =
            "announcements:\n"
            + "  chat:\n    enabled: true\n    interval: 45\n    prefix: 'x'\n"
            + "  bossbar:\n    enabled: false\n    interval: 60\n    duration: 10\n"
            + "  title:\n    enabled: false\n    interval: 600\n    stay: 70\n";

    private static final String ANNOUNCEMENTS_WITHOUT_INTERVALS =
            "announcements:\n"
            + "  chat:\n    enabled: true\n    prefix: 'x'\n"
            + "  bossbar:\n    enabled: false\n    duration: 10\n"
            + "  title:\n    enabled: false\n    stay: 70\n";

    private static final String CHAT_WITH_MUTE_DURATION =
            "anti-spam:\n  enabled: true\n  cooldown: 2\n  mute-duration: 30\n  caps-limit: 70\n";

    private static final String CHAT_WITHOUT_MUTE_DURATION =
            "anti-spam:\n  enabled: true\n  cooldown: 2\n  caps-limit: 70\n";

    private final List<String> warnings = new ArrayList<String>();

    private File write(File dir, String relative, String body) throws IOException {
        File file = new File(dir, relative);
        file.getParentFile().mkdirs();
        Files.write(file.toPath(), body.getBytes(StandardCharsets.UTF_8));
        return file;
    }

    private void check(final File dir) {
        check(dir, "en");
    }

    private void check(final File dir, String language) {
        com.ultikits.ultitools.UltiTools.getInstance().getConfig().set("language", language);
        ((ConfiguredLocaleResolver) locales).reload();
        RemovedConfigKeys.warnAboutLeftovers(path -> new File(dir, path), warnings::add, messages);
    }

    @Test
    @DisplayName("A server path that contains a placeholder is named as written, not expanded")
    void pathIsNotReExpanded(@TempDir File parent) throws IOException {
        File dir = new File(parent, "srv{REASON}{KEY}");
        File file = write(dir, "config/chat.yml", CHAT_WITH_MUTE_DURATION);

        check(dir);

        assertThat(warnings).hasSize(1);
        assertThat(warnings.get(0)).contains(file.getPath()).contains("'anti-spam.mute-duration'");
    }

    @Test
    @DisplayName("Under language: zh the warning is the Chinese catalogue text, naming the file and the key")
    void warningFollowsTheLanguageSetting(@TempDir File dir) throws IOException {
        File file = write(dir, "config/chat.yml", CHAT_WITH_MUTE_DURATION);
        check(dir, "zh");

        assertThat(warnings).singleElement().satisfies(line -> assertThat(line)
                .contains(file.getPath(), "anti-spam.mute-duration", "旧版本"));
    }

    @Test
    @DisplayName("The announcement intervals are live keys again, so they are never reported (UltiKits/UltiChat#13)")
    void intervalsAreNotReported(@TempDir File dir) throws IOException {
        write(dir, "config/announcements.yml", ANNOUNCEMENTS_WITH_INTERVALS);
        // Control in the same run: a real leftover in the other file is still reported, so the
        // silence about the intervals is not a check that stopped reading files.
        write(dir, "config/chat.yml", CHAT_WITH_MUTE_DURATION);

        check(dir);

        assertThat(warnings).hasSize(1);
        assertThat(warnings.get(0)).contains("'anti-spam.mute-duration'");
        assertThat(String.join("\n", warnings)).doesNotContain("interval");
        assertThat(RemovedConfigKeys.removedKeys()).doesNotContainKey("config/announcements.yml");
    }

    @Test
    @DisplayName("POSITIVE CONTROL: a leftover anti-spam.mute-duration gets one warning saying no player was ever muted (UltiKits/UltiChat#15)")
    void warnsAboutLeftoverMuteDuration(@TempDir File dir) throws IOException {
        File file = write(dir, "config/chat.yml", CHAT_WITH_MUTE_DURATION);

        check(dir);

        assertThat(warnings).hasSize(1);
        assertThat(warnings.get(0)).contains("UltiChat").contains(file.getPath())
                .contains("'anti-spam.mute-duration'").contains("no longer reads")
                .contains("never muted").contains("UltiKits/UltiChat#30");
    }

    @Test
    @DisplayName("No warning when the files hold none of the removed keys")
    void quietOnACleanFile(@TempDir File dir) throws IOException {
        // Same file shapes as the positive controls, the removed keys taken out and nothing else changed.
        write(dir, "config/announcements.yml", ANNOUNCEMENTS_WITHOUT_INTERVALS);
        write(dir, "config/chat.yml", CHAT_WITHOUT_MUTE_DURATION);

        check(dir);

        assertThat(warnings).isEmpty();
    }

    @Test
    @DisplayName("No warning, and no failure, when the file does not exist")
    void quietWhenTheFileIsMissing(@TempDir File dir) {
        check(dir);

        assertThat(warnings).isEmpty();
    }

    @Test
    @DisplayName("An unparseable file is left to the framework's own load error rather than reported twice")
    void quietOnAnUnparseableFile(@TempDir File dir) throws IOException {
        write(dir, "config/announcements.yml", "announcements: [unclosed\n  chat: {");

        check(dir);

        assertThat(warnings).isEmpty();
    }
}
