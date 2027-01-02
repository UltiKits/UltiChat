package com.ultikits.plugins.chat;

import com.ultikits.ultitools.testkit.server.RealServer;
import com.ultikits.ultitools.testkit.server.UltiToolsServerTest;
import org.junit.jupiter.api.Test;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;

@UltiToolsServerTest(alsoInstall = {
        "target/paper-dependencies/PlaceholderAPI-2.12.3.jar",
        "target/paper-dependencies/ChatForwardingProbe.jar"
})
class UltiChatServerIT {
    @Test
    void packagedModuleRegistersCommandsAndServesItsPlaceholderExpansion(RealServer server) {
        server.assertModuleLoaded("UltiTools-Chat");
        server.assertCommandRegistered("uchat");
        server.assertCommandRegistered("ch");
        server.assertCommandRegistered("channel");
        assertThat(server.console("uchat reload")).containsAnyOf(
                "UltiChat configuration reloaded.", "UltiChat 配置已重新加载。");
        assertThat(server.console("ch")).contains("/ch list").doesNotContain("Unknown command", "未知指令");
        assertThat(server.console("uchat")).contains("/uchat reload").doesNotContain("Unknown command", "未知指令");
        assertThat(server.console("ch list")).containsAnyOf(
                "This command can only be used by players.", "此命令只能由玩家使用。");
        assertThat(server.console("channel list")).containsAnyOf(
                "This command can only be used by players.", "此命令只能由玩家使用。");
        assertThat(server.console("papi parse --null left_%ultichat_channel%_right"))
                .contains("left__right");
        assertThat(server.console("papi parse --null left_%ultichat_missing%_right"))
                .contains("left_%ultichat_missing%_right");
        server.assertNoErrors();
    }

    @Test
    void everyLegacySoundAliasTargetsARegisteredSoundOnPaper(RealServer server) {
        assertThat(server.console("chat-forwarding-probe sounds"))
                .contains("chat-forwarding-probe: 338 sound aliases resolve");
        server.assertNoErrors();
    }

    @Test
    void chatForwardersOnlyRespectAntispamWhenTheyObserveTheModernEvent(RealServer server) throws InterruptedException {
        assertThat(server.console("chat-forwarding-probe run")).contains("chat-forwarding-probe:");
        long deadline = System.nanoTime() + Duration.ofSeconds(10).toNanos();
        String status;
        do {
            status = server.console("chat-forwarding-probe status");
            if (!status.contains("chat-forwarding-probe: running")) {
                break;
            }
            Thread.sleep(50);
        } while (System.nanoTime() < deadline);
        assertThat(status).contains("chat-forwarding-probe: legacy:forwarding probe message"
                + " | modern:forwarding probe message | legacy:FORWARDING PROBE MESSAGE"
                + " | cancelled:FORWARDING PROBE MESSAGE");
        assertThat(status).doesNotContain("modern:FORWARDING PROBE MESSAGE");
        server.assertNoErrors();
    }
}
