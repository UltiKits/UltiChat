package com.ultikits.plugins.chat.commands;

import com.ultikits.plugins.chat.service.ChannelService;
import com.ultikits.ultitools.annotations.Autowired;
import com.ultikits.ultitools.annotations.Service;
import com.ultikits.ultitools.text.Arg;
import com.ultikits.ultitools.text.Messages;
import com.ultikits.ultitools.text.Text;
import com.ultikits.ultitools.ui.Choice;
import com.ultikits.ultitools.ui.ChoiceOption;
import com.ultikits.ultitools.ui.Layout;
import com.ultikits.ultitools.ui.Notice;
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

    private record Pick(String channel, Component name) { }

    private record Turn(int page) { }

    private record State(int page, Answer answer) { }

    /** What a switch says to the player, and whether it happened. */
    record Answer(Text text, boolean done) { }

    /** A channel as this player sees it; {@code name} keeps the colours the operator wrote. */
    private record Row(String id, Component name, String label, Text reach, Text hint, boolean locked, boolean current) { }

    public void open(Player viewer) {
        UiPage.of(new State(1, null)).<Object>view(state -> view(viewer, state))
                .on((state, action) -> act(viewer, state, action)).show(ui, viewer);
    }

    /**
     * Switches {@code player} to {@code channel} if it exists and the player may use it, for {@code /ch <name>} and for
     * a click, which can come long after the page was drawn.
     *
     * @param named what the player called the channel, for the answer when it does not exist
     */
    Answer switchTo(Player player, String channel, Component named) {
        if (channels.getChannelDef(channel) == null) {
            return new Answer(Text.of(messages.key("chat.channel.not.found"), Arg.component("channel", named)), false);
        }
        if (!channels.hasChannelPermission(player, channel)) {
            return refused(player, channel);
        }
        channels.setPlayerChannel(player.getUniqueId(), channel);
        return new Answer(Text.of(messages.key("chat.channel.switched"),
                Arg.component("display", channels.displayName(channel, player))), true);
    }

    private Answer refused(Player player, String channel) {
        return new Answer(Text.of(messages.key("chat.channel.no.permission"),
                Arg.component("channel", channels.displayName(channel, player))), false);
    }

    private Optional<State> act(Player viewer, State state, Object action) {
        if (!viewer.isOnline() || viewer.isDead()) {
            return UiPage.end();
        }
        if (action instanceof Turn(int page)) {
            return UiPage.next(new State(page, null));
        }
        if (!(action instanceof Pick pick)) {
            return UiPage.end();
        }
        return UiPage.next(new State(state.page(), viewer.hasPermission("ultichat.channel")
                ? switchTo(viewer, pick.channel(), pick.name()) : refused(viewer, pick.channel())));
    }

    /** The text without colours and styles: a panel cannot draw underlined or italic text. */
    private Text panel(Text text, Player viewer) {
        return Text.plain(PlainTextComponentSerializer.plainText().serialize(messages.render(text, viewer)));
    }

    private Row row(String id, Player viewer, String current) {
        Component name = channels.displayName(id, viewer);
        String label = PlainTextComponentSerializer.plainText().serialize(name).replaceAll("\\R", " ").strip();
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

    private Layout<Object> view(Player viewer, State state) {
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
        Text number = Text.plain(page + "/" + total);
        Turn back = page > 1 ? new Turn(page - 1) : null;
        Turn forward = page < total ? new Turn(page + 1) : null;

        Answer result = state.answer();
        Text here = Text.of(messages.key("chat.channels.current"));

        Text leave = Text.of(messages.key("chat.channels.leave"));
        var plain = Choice.<Object>builder(title).theme(Theme.DARK).columns(2).cancel(leave);
        // One line above the buttons: with two, the keys of a full page need scrolling.
        if (result != null) plain.addBody(result.text());
        else plain.addBody(Text.of(messages.key("chat.channel.current"),
                Arg.component("display", channels.displayName(current, viewer))));
        if (total > 1) plain.addBody(number);
        for (Row row : rows) {
            plain.option(ChoiceOption.<Object>builder(new Pick(row.id(), row.name()), shortName(row))
                    .detail(row.current() ? here : row.reach())
                    .tooltip(row.hint()).build());
        }
        if (back != null) plain.option(back, previous);
        if (forward != null) plain.option(forward, next);

        boolean pager = total > 1;
        Text heading = panel(title, viewer);
        Text amount = panel(count, viewer);
        Text answer = result == null ? null : panel(result.text(), viewer);
        Text none = panel(empty, viewer);
        Text badge = panel(here, viewer);
        Text backName = panel(previous, viewer);
        Text nextName = panel(next, viewer);
        List<Row> drawn = rows.stream().map(row -> new Row(row.id(), row.name(), row.label(), panel(row.reach(), viewer),
                panel(row.hint(), viewer), row.locked(), row.current())).toList();
        return SignalPanel.page(heading, rows.isEmpty() ? nothing(title, result, empty, leave) : plain.build(), scope -> {
            var panel = new SignalPanel<Object>(scope, SignalPanel.WIDTH,
                    SignalPanel.height(answer != null, Math.ceilDiv(drawn.size(), 2), pager));
            panel.header(heading, amount);
            if (answer != null) panel.result(answer, result.done());
            if (drawn.isEmpty()) panel.empty(none);
            for (int i = 0; i < drawn.size(); i++) {
                Row row = drawn.get(i);
                panel.card(i, drawn.size(), pager, Text.plain(row.label()), row.reach(), row.current() ? badge : null,
                        row.locked(), "channel-" + row.id(), row.hint(), new Pick(row.id(), row.name()));
            }
            if (pager) panel.pager(backName, back, number, nextName, forward);
            return panel.canvas.build();
        });
    }

    /** A choice needs an option, so a player without a channel gets a notice. */
    private static Notice nothing(Text title, Answer result, Text empty, Text leave) {
        var notice = Notice.builder(title).theme(Theme.DARK).button(leave);
        if (result != null) notice.addBody(result.text());
        return notice.addBody(empty).build();
    }

    private static Text shortName(Row row) {
        String label = row.label();
        return label.codePointCount(0, label.length()) <= PLAIN_NAME ? Text.literal(row.name())
                : Text.plain(label.substring(0, label.offsetByCodePoints(0, PLAIN_NAME - 1)) + "...");
    }
}
