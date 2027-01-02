package com.ultikits.plugins.chat.commands;

import com.google.gson.Gson;
import com.ultikits.plugins.chat.UltiChat;
import com.ultikits.plugins.chat.config.ChannelConfig;
import com.ultikits.plugins.chat.service.ChannelService;
import com.ultikits.ultitools.annotations.Autowired;
import com.ultikits.ultitools.testkit.UltiToolsTest;
import com.ultikits.ultitools.testkit.time.TestTime;
import com.ultikits.ultitools.testkit.ui.TestDialogs;
import com.ultikits.ultitools.testkit.ui.TestLayout;
import com.ultikits.ultitools.text.Messages;
import com.ultikits.ultitools.text.Text;
import com.ultikits.ultitools.ui.Layout;
import com.ultikits.ultitools.ui.UiPage;
import com.ultikits.ultitools.ui.UiService;
import com.ultikits.ultitools.ui.layout.BuildScope;
import com.ultikits.ultitools.ui.layout.Node;
import com.ultikits.ultitools.ui.layout.UiComponent;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockbukkit.mockbukkit.ServerMock;
import org.mockbukkit.mockbukkit.entity.PlayerMock;

import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

@UltiToolsTest(UltiChat.class)
class ChannelPageTest {
    private static final String STAFF = "ultichat.channel.staff";

    @Autowired private UltiChat module;
    @Autowired private ChannelPage page;
    @Autowired private ChannelService channels;
    @Autowired private ChannelConfig config;
    @Autowired private UiService ui;
    @Autowired private Messages messages;
    private Map<String, Map<String, Object>> shipped;
    private PlayerMock player;
    /** Shows what a player without the resource pack gets. */
    private boolean plain;
    /** The rectangles of the last page drawn. */
    private List<List<Object>> drawn;

    @BeforeEach
    void setUp(ServerMock server) throws Exception {
        shipped = config.getChannels();
        player = server.addPlayer();
        player.setLocale(Locale.ENGLISH);
        drain();
        useUi(Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[]{UiService.class}, (proxy, method, args) -> {
            if (args[1] instanceof UiPage<?, ?> shown) args[1] = checked(shown, (Player) args[0]);
            return method.invoke(ui, args);
        }));
    }

    @AfterEach
    void restore() throws Exception {
        config.setChannels(shipped);
        useUi(ui);
        set("messages", messages);
    }

    private void useUi(Object service) throws Exception {
        set("ui", service);
    }

    private void set(String name, Object value) throws Exception {
        var field = ChannelPage.class.getDeclaredField(name);
        field.setAccessible(true);
        field.set(page, value);
    }

    private void drain() {
        while (player.nextComponentMessage() != null) {
            continue;
        }
    }

    /** Checks every page that is drawn: it fits the panel and is small enough to send. */
    private <S, A> UiPage<S, A> checked(UiPage<S, A> shown, Player viewer) {
        return UiPage.of(shown.initial()).<A>view(state -> {
            var layout = (Layout<? extends A>) shown.view(state);
            var scope = TestLayout.scope(layout, viewer.locale(), text -> messages.render(text, viewer));
            var root = (Node.Stack<?>) ((UiComponent<?>) layout.root()).build(scope);
            assertThat(root.width()).isEqualTo(SignalPanel.WIDTH);
            assertThat(root.height()).isLessThanOrEqualTo(SignalPanel.MAX_HEIGHT);
            drawn = boxes(root, scope, 0, 0);
            int bytes = new Gson().toJson(tree(root, scope, root.width(), root.height())).getBytes(StandardCharsets.UTF_8).length;
            System.out.println("Layout JSON " + bytes);
            assertThat(bytes).isLessThan(120 * 1024);
            return plain ? (com.ultikits.ultitools.ui.UiIntent<? extends A>) layout.fallback() : layout;
        }).onAsync(shown::on);
    }

    private static List<String> clickable(TestLayout<?> layout) {
        return layout.targets().stream().filter(TestLayout.Target::clickable).map(TestLayout.Target::key).toList();
    }

    /** Every layer with its texts resolved; labels and boxes must stay inside their parent. */
    private static Object tree(Node<?> node, BuildScope scope, int width, int height) {
        return switch (node) {
            case UiComponent<?> component -> tree(component.build(scope), scope, width, height);
            case Node.Stack<?> stack -> {
                assertThat(stack.width()).isLessThanOrEqualTo(width);
                assertThat(stack.height()).isLessThanOrEqualTo(height);
                yield Map.of("width", stack.width(), "height", stack.height(), "layers", stack.layers().stream()
                        .map(at -> List.of(at.x(), at.y(),
                                tree(at.child(), scope, stack.width() - at.x(), stack.height() - at.y()))).toList());
            }
            case Node.Target<?> target -> Map.of("name", scope.plain(target.name()), "key", target.key(),
                    "hint", target.hint() == null ? "" : scope.plain(target.hint()),
                    "child", tree(target.child(), scope, width, height));
            case Node.Label<?> label -> {
                boolean bold = Boolean.TRUE.equals(label.bold());
                assertThat(scope.width(label.text(), label.size(), bold)).as(scope.plain(label.text()))
                        .isLessThanOrEqualTo(width);
                yield List.of(scope.plain(label.text()), label.size(), label.color(), bold);
            }
            case Node.Box<?> box -> {
                assertThat(box.style().width()).isLessThanOrEqualTo(width);
                assertThat(box.style().height()).isLessThanOrEqualTo(height);
                yield List.of(box.style(), tree(box.child(), scope, width, height));
            }
            case Node.Icon<?> icon -> List.of(icon.icon(), icon.size());
            case Node.Space<?> space -> List.of(space.width(), space.height());
            default -> throw new AssertionError(node);
        };
    }

    private static Map<String, Object> channel(String display, String permission, Object range, Object crossWorld) {
        return Map.of("display-name", display, "permission", permission, "range", range, "cross-world", crossWorld);
    }

    private TestLayout<?> layout(TestDialogs pages) {
        return pages.layout(player).orElseThrow(() -> new AssertionError("not drawn as a panel"));
    }

    private List<String> hints(TestDialogs pages) {
        return layout(pages).targets().stream().map(TestLayout.Target::hint).filter(java.util.Objects::nonNull).toList();
    }

    /** The rectangles of a drawing as x, y, width, height and colour, with the offsets of their parents added. */
    private static List<List<Object>> boxes(Node<?> node, BuildScope scope, int x, int y) {
        return switch (node) {
            case UiComponent<?> component -> boxes(component.build(scope), scope, x, y);
            case Node.Stack<?> stack -> stack.layers().stream()
                    .flatMap(at -> boxes(at.child(), scope, x + at.x(), y + at.y()).stream()).toList();
            case Node.Target<?> target -> boxes(target.child(), scope, x, y);
            case Node.Box<?> box -> List.of(List.of(x, y, box.style().width(), box.style().height(),
                    java.util.Objects.requireNonNullElse(box.style().fill(), -1)));
            default -> List.of();
        };
    }

    private void click(TestDialogs pages, ServerMock server, String key) {
        new TestTime(server).advance(Duration.ofMillis(400));
        pages.clickKey(player, key);
        new TestTime(server).advanceTicks(2);
    }

    private void run(ServerMock server, String command) {
        assertThat(server.dispatchCommand(player, command)).isTrue();
        new TestTime(server).advanceTicks(2);
    }

    private String current() {
        return channels.getPlayerChannel(player.getUniqueId());
    }

    @ParameterizedTest
    @CsvSource({"ch,en", "ch list,zh", "channel,zh"})
    void listsUsableChannelsAndSwitchesOnAClick(String command, String language, ServerMock server, TestDialogs pages) {
        boolean en = language.equals("en");
        player.setLocale(Locale.forLanguageTag(language));
        run(server, command);
        assertThat(player.nextComponentMessage()).isNull();
        assertThat(clickable(layout(pages))).containsExactly("channel-global", "channel-local");
        assertThat(layout(pages).lines()).containsExactly(en ? "Chat channels" : "聊天频道", en ? "2 channels" : "可用 2 个",
                en ? "Current" : "当前", en ? "[Global]" : "[全局]", en ? "Server-wide" : "全服",
                en ? "[Local]" : "[本地]", en ? "Within 100 blocks" : "100 格以内");
        assertThat(layout(pages).targets()).anyMatch(target -> target.hint() != null && target.hint().contains("/ch local")
                && target.hint().contains("100"));

        click(pages, server, "channel-local");
        assertThat(current()).isEqualTo("local");
        assertThat(layout(pages).lines()).containsExactly(en ? "Chat channels" : "聊天频道", en ? "2 channels" : "可用 2 个",
                en ? "Switched to channel: [Local]" : "已切换到频道: [本地]",
                en ? "[Global]" : "[全局]", en ? "Server-wide" : "全服",
                en ? "Current" : "当前", en ? "[Local]" : "[本地]", en ? "Within 100 blocks" : "100 格以内");
        assertThat(player.nextComponentMessage()).isNull();
    }

    @Test
    void aPermissionTakenWhileThePageIsOpenIsCheckedOnTheClick(ServerMock server, TestDialogs pages) {
        var grant = player.addAttachment(server.getPluginManager().getPlugin("UltiTools"), STAFF, true);
        run(server, "ch");
        assertThat(clickable(layout(pages))).contains("channel-staff");
        grant.remove();
        click(pages, server, "channel-staff");
        assertThat(current()).isEqualTo("global");
        assertThat(clickable(layout(pages))).containsExactly("channel-global", "channel-local");
        assertThat(String.join("", layout(pages).lines())).contains("You don't have permission for channel [Staff].");
    }

    @Test
    void theResultHasItsOwnBarBelowTheHeader(ServerMock server, TestDialogs pages) {
        run(server, "ch");
        List<Object> header = List.of(0, 0, 288, 26, 0x2e335c);
        assertThat(drawn).contains(header).noneMatch(box -> box.get(2).equals(288) && box.get(3).equals(14));
        click(pages, server, "channel-local");
        assertThat(drawn).contains(header, List.of(0, 30, 288, 14, 0x2e335c));
        config.setChannels(Map.of("local", shipped.get("local")));
        click(pages, server, "channel-global");
        assertThat(drawn).contains(header, List.of(0, 30, 288, 14, 0x4a2a35));
        assertThat(layout(pages).lines()).contains("Chat channels", "1 channel", "Channel '[Global]' not found.");
    }

    @Test
    void thePageKeysHaveTheCommonSizeAndArrow(ServerMock server, TestDialogs pages) {
        var defined = new LinkedHashMap<String, Map<String, Object>>();
        for (int i = 1; i <= 9; i++) defined.put("c" + i, channel("C" + i, "", -1, true));
        config.setChannels(defined);
        run(server, "ch");
        for (int key : new int[]{182, 261}) {
            assertThat(drawn).anyMatch(box -> box.subList(0, 4).equals(List.of(key, 141, 27, 16)));
            var arrow = drawn.stream().filter(box -> (int) box.get(0) > key && (int) box.get(0) < key + 27
                    && (int) box.get(1) > 141 && (int) box.get(3) == 1).toList();
            assertThat(arrow).hasSize(7);
            int left = arrow.stream().mapToInt(box -> (int) box.get(0)).min().orElseThrow();
            int right = arrow.stream().mapToInt(box -> (int) box.get(0) + (int) box.get(2)).max().orElseThrow();
            assertThat(List.of(left - key, right - left)).containsExactly(11, 5);
        }
        assertThat(layout(pages).lines()).contains("1/2");
    }

    @Test
    void theCommandPermissionIsCheckedOnTheClick(ServerMock server, TestDialogs pages) {
        run(server, "ch");
        player.addAttachment(server.getPluginManager().getPlugin("UltiTools"), "ultichat.channel", false);
        click(pages, server, "channel-local");
        assertThat(current()).isEqualTo("global");
        assertThat(String.join("", layout(pages).lines())).contains("You don't have permission for channel [Local].");
    }

    @Test
    void aChannelRemovedWhileThePageIsOpenIsRefused(ServerMock server, TestDialogs pages) {
        run(server, "ch");
        config.setChannels(Map.of("global", shipped.get("global")));
        click(pages, server, "channel-local");
        assertThat(current()).isEqualTo("global");
        assertThat(clickable(layout(pages))).containsExactly("channel-global");
        assertThat(String.join("", layout(pages).lines())).contains("Channel '[Local]' not found.");
    }

    @Test
    void namesWithCodesSymbolsOrNoTextStayOnThePanel(ServerMock server, TestDialogs pages) {
        var defined = new LinkedHashMap<String, Map<String, Object>>();
        defined.put("world", channel("&n&o&lWorld\nchat", "", 0, false));
        defined.put("blank", channel("&c", "", "far", "yes"));
        defined.put("star", channel("&6★ Trade ❤ 交易", "", -1, true));
        config.setChannels(defined);
        run(server, "ch");
        assertThat(layout(pages).lines()).contains("World chat", "Same world", "blank", "Server-wide");
        click(pages, server, "channel-star");
        assertThat(String.join("", layout(pages).lines())).contains("Trade", "交易");
        assertThat(current()).isEqualTo("star");
    }

    @ParameterizedTest
    @ValueSource(strings = {"en", "zh"})
    void turnsPagesAndKeepsThePageAfterASwitch(String language, ServerMock server, TestDialogs pages) {
        player.setLocale(Locale.forLanguageTag(language));
        player.addAttachment(server.getPluginManager().getPlugin("UltiTools"), STAFF, true);
        var defined = new LinkedHashMap<String, Map<String, Object>>();
        for (int i = 1; i <= 17; i++) {
            defined.put("c" + i, channel("&a[WWWWWWWWWWWWWWWWWWWWWWWWWWWWWW" + i + "]", i % 2 == 0 ? STAFF : "", 2_000_000_000, false));
        }
        config.setChannels(defined);
        channels.setPlayerChannel(player.getUniqueId(), "c1");
        run(server, "ch");
        assertThat(clickable(layout(pages))).hasSize(9).contains("channel-c8", "pager.NEXT").doesNotContain("pager.PREVIOUS");
        click(pages, server, "pager.NEXT");
        assertThat(layout(pages).lines()).contains("2/3");
        click(pages, server, "channel-c9");
        assertThat(current()).isEqualTo("c9");
        assertThat(layout(pages).lines()).contains("2/3");
        assertThat(hints(pages)).anyMatch(hint -> hint.contains("W".repeat(30) + "9]"));
        click(pages, server, "pager.NEXT");
        assertThat(clickable(layout(pages))).containsExactly("channel-c17", "pager.PREVIOUS");
        click(pages, server, "pager.PREVIOUS");
        config.setChannels(Map.of("c1", defined.get("c1")));
        click(pages, server, "pager.NEXT");
        assertThat(clickable(layout(pages))).containsExactly("channel-c1");
    }

    /** An operator can replace every text with a longer one and give it any style. */
    @ParameterizedTest
    @ValueSource(ints = {1, 3, 9})
    void longStyledTextsStayOnThePanel(int count, ServerMock server, TestDialogs pages) throws Exception {
        set("messages", Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[]{Messages.class}, (proxy, method, args) ->
                method.getName().equals("render") && args[0] instanceof Text.Translated
                        ? Component.text("&nLong label ".repeat(18) + "\nmore").decorate(TextDecoration.UNDERLINED)
                        : method.invoke(messages, args)));
        var defined = new LinkedHashMap<String, Map<String, Object>>();
        for (int i = 0; i < count; i++) {
            defined.put("c" + i, channel("&n[Underlined " + i + "]", "", 5, true));
        }
        config.setChannels(defined);
        channels.setPlayerChannel(player.getUniqueId(), "c0");
        run(server, "ch");
        var keys = clickable(layout(pages));
        assertThat(keys).contains("channel-c0").hasSize(count == 9 ? 9 : count);
        assertThat(layout(pages).lines()).allSatisfy(line -> assertThat(line).doesNotContain("&n", "\n"));
        click(pages, server, "channel-c0");
        assertThat(clickable(layout(pages))).isEqualTo(keys);
        assertThat(hints(pages)).as("a cut result is whole in its tooltip").contains("Long label ".repeat(18) + " more");
    }

    @Test
    void noUsableChannelSaysSo(ServerMock server, TestDialogs pages) {
        config.setChannels(Map.of("staff", shipped.get("staff")));
        run(server, "ch");
        assertThat(clickable(layout(pages))).isEmpty();
        assertThat(layout(pages).lines()).contains("There is no channel you can use.");
    }

    @Test
    void thePlainDialogHasTheSameChannelsAndAnswers(ServerMock server, TestDialogs pages) {
        plain = true;
        player.addAttachment(server.getPluginManager().getPlugin("UltiTools"), STAFF, true);
        var defined = new LinkedHashMap<>(shipped);
        defined.put("long", channel("&e[A very long channel name]", "", -1, false));
        config.setChannels(defined);
        run(server, "ch");
        var shown = pages.current(player).orElseThrow();
        assertThat(shown.title()).isEqualTo("Chat channels");
        assertThat(shown.body()).containsExactly("Current channel: [Global]");
        assertThat(shown.buttons()).containsExactly("[Global] · Current", "[Local] · Within 100 blocks",
                "[Staff] · Server-wide", "[A very lon... · Same world", "Leave");
        new TestTime(server).advance(Duration.ofMillis(400));
        pages.clickName(player, "[Staff] · Server-wide");
        new TestTime(server).advanceTicks(2);
        assertThat(current()).isEqualTo("staff");
        assertThat(pages.current(player).orElseThrow().body())
                .containsExactly("Switched to channel: [Staff]");
        assertThat(pages.current(player).orElseThrow().buttons()).contains("[Global] · Server-wide", "[Staff] · Current");
    }

    @Test
    void aLineBreakInANameIsASpaceInThePlainDialogAndInChat(ServerMock server, TestDialogs pages) {
        plain = true;
        config.setChannels(Map.of("global", channel("&aA\nB", "", -1, true)));
        run(server, "ch");
        var shown = pages.current(player).orElseThrow();
        assertThat(shown.body()).containsExactly("Current channel: A B");
        assertThat(shown.buttons()).contains("A B · Current");
        new TestTime(server).advance(Duration.ofMillis(400));
        pages.clickName(player, "A B · Current");
        new TestTime(server).advanceTicks(2);
        assertThat(pages.current(player).orElseThrow().body()).containsExactly("Switched to channel: A B");

        run(server, "ch global");
        assertThat(PlainTextComponentSerializer.plainText().serialize(player.nextComponentMessage()))
                .isEqualTo("Switched to channel: A B");
        assertThat(channels.displayName("global", player)).as("the colour stays")
                .isEqualTo(Component.text("A B", NamedTextColor.GREEN));
    }

    @Test
    void thePlainDialogWithoutAChannelCloses(ServerMock server, TestDialogs pages) {
        plain = true;
        config.setChannels(Map.of());
        run(server, "ch");
        assertThat(pages.current(player).orElseThrow().body()).containsExactly("There is no channel you can use.");
        assertThat(pages.current(player).orElseThrow().buttons()).as("the kit lists the only key twice").containsOnly("Leave");
        pages.click(player, com.ultikits.ultitools.ui.Ack.ACK);
        new TestTime(server).advanceTicks(2);
        assertThat(pages.current(player)).isEmpty();
    }

    @Test
    void aDeadPlayerDoesNotSwitch(ServerMock server, TestDialogs pages) {
        run(server, "ch");
        new TestTime(server).advance(Duration.ofMillis(400));
        player.setHealth(0);
        try {
            pages.clickKey(player, "channel-local");
        } catch (java.util.NoSuchElementException closed) {
            assertThat(pages.current(player)).isEmpty();
        }
        new TestTime(server).advanceTicks(2);
        assertThat(current()).isEqualTo("global");
    }
}
