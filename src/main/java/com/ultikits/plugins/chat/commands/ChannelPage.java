package com.ultikits.plugins.chat.commands;

import com.ultikits.plugins.chat.service.ChannelService;
import com.ultikits.plugins.chat.text.LegacyConfigText;
import com.ultikits.ultitools.annotations.Autowired;
import com.ultikits.ultitools.annotations.Service;
import com.ultikits.ultitools.text.Arg;
import com.ultikits.ultitools.text.Messages;
import com.ultikits.ultitools.text.Text;
import com.ultikits.ultitools.ui.Choice;
import com.ultikits.ultitools.ui.ChoiceOption;
import com.ultikits.ultitools.ui.Layout;
import com.ultikits.ultitools.ui.UiPage;
import com.ultikits.ultitools.ui.UiService;
import com.ultikits.ultitools.ui.layout.Theme;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.entity.Player;

import java.util.List;
import java.util.Optional;

/** The page of {@code /ch}: the channels the player may use, one click to switch, and the answer on the page. */
@Service
public class ChannelPage {
    private static final int PER_PAGE = 8;
    /** A plain dialog button is one line of about 24 letters: the name, a separator and whom the channel reaches. */
    private static final int PLAIN_NAME = 12;

    @Autowired private ChannelService channels;
    @Autowired private UiService ui;
    @Autowired private Messages messages;

    private sealed interface Action { }

    private record Pick(String channel) implements Action { }

    private record Turn(int page) implements Action { }

    private enum Exit implements Action { CLOSE }

    private record State(int page, Text status) { }

    /** A channel as this player sees it; {@code name} keeps the colours the operator wrote. */
    private record Row(String id, Component name, String label, Text reach, Text hint, boolean locked, boolean current) { }

    public void open(Player viewer) {
        UiPage.of(new State(1, null)).<Action>view(state -> view(viewer, state))
                .on((state, action) -> act(viewer, state, action)).show(ui, viewer);
    }

    /**
     * Switches {@code player} to {@code channel} if it exists and the player may use it, for {@code /ch <name>} and for
     * a click, which can come long after the page was drawn.
     *
     * @return the answer for the player
     */
    Text switchTo(Player player, String channel) {
        if (channels.getChannelDef(channel) == null) {
            return Text.of(messages.key("chat.channel.not.found"), Arg.string("channel", channel));
        }
        if (!channels.hasChannelPermission(player, channel)) {
            return Text.of(messages.key("chat.channel.no.permission"), Arg.string("channel", channel));
        }
        channels.setPlayerChannel(player.getUniqueId(), channel);
        return Text.of(messages.key("chat.channel.switched"), Arg.component("display", name(channel, player)));
    }

    private Optional<State> act(Player viewer, State state, Action action) {
        if (!viewer.isOnline() || viewer.isDead() || action == Exit.CLOSE) {
            return UiPage.end();
        }
        if (action instanceof Turn(int page)) {
            return UiPage.next(new State(page, null));
        }
        String channel = ((Pick) action).channel();
        return UiPage.next(new State(state.page(), viewer.hasPermission("ultichat.channel") ? switchTo(viewer, channel)
                : Text.of(messages.key("chat.channel.no.permission"), Arg.string("channel", channel))));
    }

    private Component name(String channel, Player viewer) {
        return LegacyConfigText.sectionText(channels.getChannelDisplayName(channel, viewer));
    }

    /** The text without colours and styles: a panel cannot draw underlined or italic text. */
    private Text panel(Text text, Player viewer) {
        return Text.plain(PlainTextComponentSerializer.plainText().serialize(messages.render(text, viewer)));
    }

    private Row row(String id, Player viewer, String current) {
        Component name = name(id, viewer);
        String label = PlainTextComponentSerializer.plainText().serialize(name).replaceAll("\\R", " ").strip();
        if (label.isEmpty()) {
            name = Component.text(id);
            label = id;
        }
        var definition = channels.getChannelDef(id);
        var reach = ChannelService.reachOf(definition);
        Arg range = Arg.number("range", reach.range());
        Text shown;
        Text told;
        if (reach.range() > 0) {
            shown = Text.of(messages.key("chat.channels.reach.range"), range);
            told = Text.of(messages.key("chat.channels.hint.range"), range);
        } else if (reach.crossWorld()) {
            shown = Text.of(messages.key("chat.channels.reach.server"));
            told = Text.of(messages.key("chat.channels.hint.server"));
        } else {
            shown = Text.of(messages.key("chat.channels.reach.world"));
            told = Text.of(messages.key("chat.channels.hint.world"));
        }
        boolean locked = !ChannelService.isOpen(definition);
        var hint = locked ? messages.key("chat.channels.hint.restricted") : messages.key("chat.channels.hint.open");
        return new Row(id, name, label, shown, Text.of(hint, Arg.component("display", name), Arg.text("reach", told),
                Arg.string("channel", id)), locked, id.equals(current));
    }

    private Layout<Action> view(Player viewer, State state) {
        String current = channels.getPlayerChannel(viewer.getUniqueId());
        List<String> ids = channels.getAvailableChannels(viewer);
        int total = Math.max(1, Math.ceilDiv(ids.size(), PER_PAGE));
        int page = Math.clamp(state.page(), 1, total);
        List<Row> rows = ids.stream().skip((page - 1L) * PER_PAGE).limit(PER_PAGE)
                .map(id -> row(id, viewer, current)).toList();
        Text title = Text.of(messages.key("chat.channels.title"));
        Text count = Text.of(ids.size() == 1 ? messages.key("chat.channels.count.one") : messages.key("chat.channels.count"),
                Arg.number("count", ids.size()));
        Text empty = Text.of(messages.key("chat.channels.empty"));
        Text previous = Text.of(messages.key("chat.channels.previous"));
        Text next = Text.of(messages.key("chat.channels.next"));
        Text number = Text.plain(page + " / " + total);
        Action back = page > 1 ? new Turn(page - 1) : null;
        Action forward = page < total ? new Turn(page + 1) : null;

        var plain = Choice.<Action>builder(title).theme(Theme.DARK).columns(2);
        if (state.status() != null) plain.addBody(state.status());
        if (rows.isEmpty()) plain.addBody(empty).option(Exit.CLOSE, Text.of(messages.key("chat.channels.close")));
        else plain.addBody(Text.of(messages.key("chat.channel.current"), Arg.component("display", name(current, viewer))));
        if (total > 1) plain.addBody(number);
        for (Row row : rows) {
            plain.option(ChoiceOption.<Action>builder(new Pick(row.id()), shortName(row)).detail(row.reach())
                    .tooltip(row.hint()).build());
        }
        if (back != null) plain.option(back, previous);
        if (forward != null) plain.option(forward, next);

        boolean pager = total > 1;
        Text heading = panel(title, viewer);
        Text amount = panel(count, viewer);
        Text answer = state.status() == null ? null : panel(state.status(), viewer);
        Text none = panel(empty, viewer);
        Text badge = panel(Text.of(messages.key("chat.channels.current")), viewer);
        Text backName = panel(previous, viewer);
        Text nextName = panel(next, viewer);
        List<Row> drawn = rows.stream().map(row -> new Row(row.id(), row.name(), row.label(), panel(row.reach(), viewer),
                panel(row.hint(), viewer), row.locked(), row.current())).toList();
        return SignalPanel.page(heading, plain.build(), scope -> {
            var panel = new SignalPanel<Action>(scope, SignalPanel.WIDTH,
                    SignalPanel.height(scope, answer, Math.ceilDiv(drawn.size(), 2), pager));
            if (answer == null) panel.header(heading, amount);
            else panel.result(answer);
            if (drawn.isEmpty()) panel.empty(none);
            for (int i = 0; i < drawn.size(); i++) {
                Row row = drawn.get(i);
                panel.card(i, drawn.size(), pager, Text.plain(row.label()), row.reach(), row.current() ? badge : null,
                        row.locked(), "channel-" + row.id(), row.hint(), new Pick(row.id()));
            }
            if (pager) panel.pager(backName, back, number, nextName, forward);
            return panel.canvas.build();
        });
    }

    private static Text shortName(Row row) {
        String label = row.label();
        return label.codePointCount(0, label.length()) <= PLAIN_NAME ? Text.literal(row.name())
                : Text.plain(label.substring(0, label.offsetByCodePoints(0, PLAIN_NAME - 1)) + "...");
    }
}
