package com.ultikits.plugins.chat.commands;

import com.ultikits.ultitools.text.Text;
import com.ultikits.ultitools.ui.Choice;
import com.ultikits.ultitools.ui.Layout;
import com.ultikits.ultitools.ui.UiIcon;
import com.ultikits.ultitools.ui.layout.BuildScope;
import com.ultikits.ultitools.ui.layout.Canvas;
import com.ultikits.ultitools.ui.layout.FontSize;
import com.ultikits.ultitools.ui.layout.LayoutPart;
import com.ultikits.ultitools.ui.layout.Node;
import com.ultikits.ultitools.ui.layout.Shape;
import com.ultikits.ultitools.ui.layout.Theme;
import com.ultikits.ultitools.ui.layout.UiComponent;
import org.bukkit.Material;

import java.util.ArrayList;
import java.util.List;

import static com.ultikits.ultitools.ui.layout.FontSize.BODY;
import static com.ultikits.ultitools.ui.layout.FontSize.MEDIUM;
import static com.ultikits.ultitools.ui.layout.FontSize.SMALL;
import static com.ultikits.ultitools.ui.layout.FontSize.TITLE;

/** Draws UltiChat's panels: a signal tower and a campfire at night. Coordinates are panel pixels. */
final class SignalPanel<A> {
    static final int WIDTH = 288;
    static final int MAX_HEIGHT = 162;
    private static final int INK = 0x151929, CARD = 0x252c41, WHITE = 0xfff9ee, MUTED = 0xc0c9df,
        SIGNAL = 0xb4beff, NIGHT = 0x2e335c, GOLD = 0xffdb87, GREEN = 0x91edb4;
    private static final int RESULT_LINES = 6;
    private static final int PAGER_TOP = 141;
    private static final Node<?> TOWER = tower();
    final Canvas.Builder<A> canvas;
    private final BuildScope scope;
    private int listTop = 31;

    SignalPanel(BuildScope scope, int width, int height) {
        this.scope = scope;
        canvas = Canvas.builder(width, height);
    }

    static <A> Layout<A> page(Text title, Choice<A> plain, UiComponent<A> drawing) {
        return Layout.<A>builder(title).theme(Theme.DARK).noTitle()
            .style(LayoutPart.PLATE, (style, state) -> style.fill(INK).border(0x57647d))
            .style(LayoutPart.LEAVE, (style, state) -> style.fill(CARD).textColor(MUTED)
                .border(0x0d1120).borderWidth(1).radius(0).bold(false))
            .fallback(plain).root(drawing).build();
    }

    /** The height of a page with {@code rows} rows of cards below a result of {@code text}, or a header for null. */
    static int height(BuildScope scope, Text text, int rows, boolean pager) {
        if (pager) return MAX_HEIGHT;
        int top = text == null ? 31 : resultHeight(wrap(scope, text).size()) + 4;
        return Math.min(MAX_HEIGHT, rows == 0 ? top + 57 : top + 1 + rows * 27);
    }

    private static int resultHeight(int lines) {
        return Math.max(27, lines * 9);
    }

    /** One line without the codes and line breaks that would hide text or turn the page into a plain dialog. */
    private static String clean(BuildScope scope, Text text) {
        return scope.plain(text).replaceAll("(?i)[&§](?:#[0-9a-f]{6}|[0-9a-fk-orx])", "").replaceAll("\\R", " ").strip();
    }

    private static List<Text> wrap(BuildScope scope, Text text) {
        String value = clean(scope, text);
        var lines = new ArrayList<Text>();
        for (int start = 0; start < value.length();) {
            int end = start;
            while (end < value.length()) {
                int next = value.offsetByCodePoints(end, 1);
                if (scope.width(Text.plain(value.substring(start, next)), SMALL, false) > 256) break;
                end = next;
            }
            lines.add(Text.plain(value.substring(start, end)));
            start = end;
        }
        return lines;
    }

    private Text fit(Text text, int width, FontSize size, boolean bold) {
        String value = clean(scope, text);
        if (scope.width(Text.plain(value), size, bold) <= width) return Text.plain(value);
        int end = 0;
        while (end < value.length()) {
            int next = value.offsetByCodePoints(end, 1);
            if (scope.width(Text.plain(value.substring(0, next) + "..."), size, bold) > width) break;
            end = next;
        }
        return Text.plain(value.substring(0, end) + "...");
    }

    @SuppressWarnings("unchecked") // The scene has no actions.
    void header(Text title, Text info) {
        info = fit(info, 120, BODY, false);
        int end = 281 - scope.width(info, BODY, false);
        title = fit(title, end - 33, TITLE, true);
        tile(0, 0, WIDTH, 26, NIGHT);
        if (end >= 186 && scope.width(title, TITLE, true) <= 80) canvas.at(108, 0, (Node<A>) TOWER);
        rect(1, 25, 286, 1, SIGNAL);
        rect(1, 24, 38, 1, SIGNAL);
        canvas.at(6, 5, Node.icon(UiIcon.item(Material.WRITABLE_BOOK), 16));
        label(27, 9, title, TITLE, WHITE, true);
        label(end, 9, info, BODY, SIGNAL, false);
    }

    /** Shows the whole result in place of the header. */
    void result(Text status) {
        var lines = wrap(scope, status);
        // Longer texts need the plain dialog, which shows them whole.
        if (lines.size() > RESULT_LINES) throw new IllegalArgumentException("Result exceeds the panel");
        int h = resultHeight(lines.size());
        listTop = h + 4;
        tile(0, 0, WIDTH, h, NIGHT);
        canvas.at(6, (h - 16) / 2, Node.icon(UiIcon.item(Material.WRITABLE_BOOK), 16));
        int y = (h - lines.size() * 9) / 2;
        for (Text line : lines) {
            label(26, y, line, SMALL, WHITE, false);
            y += 9;
        }
    }

    void empty(Text text) {
        Text line = fit(text, 276, BODY, false);
        label((WIDTH - scope.width(line, BODY, false)) / 2, listTop + 22, line, BODY, MUTED, false);
    }

    /** A channel: its name, whom it reaches, {@code badge} on the current one, a lock on one with a permission. */
    void card(int index, int count, boolean pager, Text name, Text reach, Text badge, boolean locked,
              String key, Text hint, A action) {
        int w = count == 1 ? WIDTH : 142;
        int rows = Math.ceilDiv(count, 2);
        int pitch = Math.min(27, ((pager ? PAGER_TOP : MAX_HEIGHT) - listTop) / rows);
        int h = Math.min(24, pitch - 1);
        int top = (h - 17) / 2;
        var c = new SignalPanel<A>(scope, w, h);
        c.tile(0, 0, w, h, badge == null ? CARD : NIGHT);
        c.rect(5, h / 2 - 6, 2, 12, badge == null ? SIGNAL : GREEN);
        int right = w - 7;
        if (badge != null) {
            Text mark = fit(badge, 50, BODY, false);
            right -= scope.width(mark, BODY, false);
            c.label(right, top, mark, BODY, GREEN, false);
            right -= 5;
        }
        c.label(12, top, fit(name, right - 12, MEDIUM, true), MEDIUM, WHITE, true);
        int edge = w - 7;
        if (locked) {
            edge -= 6;
            c.rect(edge + 1, top + 10, 4, 1, GOLD);
            c.rect(edge + 1, top + 11, 1, 2, GOLD);
            c.rect(edge + 4, top + 11, 1, 2, GOLD);
            c.rect(edge, top + 13, 6, 4, GOLD);
            c.rect(edge + 2, top + 14, 2, 2, INK);
            edge -= 4;
        }
        c.label(12, top + 10, fit(reach, edge - 12, SMALL, false), SMALL, MUTED, false);
        canvas.at(index % 2 * 146, listTop + index / 2 * pitch,
            Node.target(name, action, c.canvas.build()).key(key).hint(hint));
    }

    /** Page keys at the right; a null action draws a key that does nothing. */
    void pager(Text previous, A back, Text number, Text next, A forward) {
        pageKey(182, false, previous, back);
        label(235 - scope.width(number, BODY, false) / 2, PAGER_TOP + 4, number, BODY, WHITE, false);
        pageKey(261, true, next, forward);
    }

    private void pageKey(int x, boolean next, Text name, A action) {
        var b = new SignalPanel<A>(scope, 27, 16);
        b.tile(0, 0, 27, 16, action == null ? CARD : 0x30394f);
        int color = action == null ? 0x57647d : SIGNAL;
        int tail = next ? 12 : 14;
        b.rect(tail, 6, 1, 2, color);
        b.rect(tail, 9, 1, 2, color);
        b.rect(13, 7, 1, 3, color);
        b.rect(next ? 14 : 12, 8, 1, 1, color);
        Node<A> key = b.canvas.build();
        if (action != null) key = Node.target(name, action, key).key(next ? "pager.NEXT" : "pager.PREVIOUS");
        canvas.at(x, PAGER_TOP, key);
    }

    private void label(int x, int y, Text text, FontSize size, int color, boolean bold) {
        canvas.at(x, y, Node.<A>text(text).size(size).color(color).bold(bold));
    }

    private void rect(int x, int y, int w, int h, int color) {
        canvas.at(x, y, Shape.rectangle().width(w).height(h).fill(color).build());
    }

    private void tile(int x, int y, int w, int h, int color) {
        canvas.at(x, y, Shape.rectangle().width(w).height(h).radius(1).fill(color).build());
    }

    private static Node<?> tower() {
        var p = new SignalPanel<Void>(null, 76, 25);
        // Hills in two layers, a square moon and a few stars.
        p.rect(4, 15, 68, 10, 0x454c85);
        p.rect(12, 12, 22, 3, 0x454c85);
        p.rect(40, 11, 26, 4, 0x454c85);
        p.rect(8, 19, 60, 6, 0x6a73b3);
        p.rect(20, 17, 30, 2, 0x6a73b3);
        p.tile(18, 2, 8, 8, 0xffedba);
        for (int i = 0; i < 6; i++) {
            p.rect(3 + (i * 19 + 5) % 70, 2 + i * 5 % 9, i % 2 + 1, 1, i % 2 == 0 ? 0x6a73b3 : SIGNAL);
        }
        p.rect(0, 23, 76, 2, INK);
        // The tower: two legs that close in, cross bars, a mast with a lamp, and the waves it sends.
        for (int i = 0; i < 4; i++) {
            p.rect(48 + i, 19 - i * 4, 1, 4, INK);
            p.rect(56 - i, 19 - i * 4, 1, 4, INK);
            p.rect(48 + i, 19 - i * 4, 9 - 2 * i, 1, INK);
        }
        p.rect(52, 3, 1, 20, INK);
        p.rect(51, 2, 3, 2, 0xffdc81);
        for (int side : new int[]{-1, 1}) {
            p.rect(52 + side * 4, 1, 1, 4, SIGNAL);
            p.rect(52 + side * 7, 0, 1, 6, 0x8690d6);
        }
        // A hut with a lit window, the campfire and two firs.
        p.rect(60, 17, 9, 6, INK);
        p.rect(59, 16, 11, 1, INK);
        p.rect(61, 15, 7, 1, INK);
        p.rect(63, 19, 3, 2, 0xffdc81);
        p.rect(30, 22, 9, 1, 0x6e4a3a);
        p.rect(31, 19, 7, 3, 0xff9a5c);
        p.rect(33, 16, 3, 3, 0xff9a5c);
        p.rect(33, 19, 3, 3, GOLD);
        p.rect(34, 14, 1, 2, GOLD);
        for (int x : new int[]{6, 13}) {
            int h = x == 6 ? 15 : 11;
            p.rect(x, 23 - h, 1, h, INK);
            for (int k = 1; k <= 3; k++) p.rect(x - k, 23 - h + k * 3, 2 * k + 1, 3, INK);
        }
        return p.canvas.build();
    }
}
