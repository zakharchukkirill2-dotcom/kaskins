package ru.kaskins;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.item.ItemStack;
import net.minecraft.text.Style;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import net.minecraft.util.Util;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Окно выбора текстур. Рисуется на фиксированном холсте 800x460 и масштабируется под экран,
 * поэтому выглядит одинаково при любом «Масштабе интерфейса» Minecraft.
 */
public class SkinsScreen extends Screen {
    private static final Identifier FONT = Identifier.of(KaSkinsClient.MOD_ID, "ui");

    private static final int VW = 800;
    private static final int VH = 460;

    private static final int[] ACCENTS = {0xFFA78BFA, 0xFFFF6B6B, 0xFF5AA9FF, 0xFF4ADE9C, 0xFFFF7EC8, 0xFFFFB86B};

    private static final int PANEL = 0xFF13141D;
    private static final int PANEL_BORDER = 0xFF252838;
    private static final int INNER = 0xFF1B1D2A;
    private static final int INNER_HOVER = 0xFF262939;
    private static final int FIELD = 0xFF0E0F16;
    private static final int TEXT = 0xFFEDEBFA;
    private static final int SUBTLE = 0xFFC9C7DA;
    private static final int MUTED = 0xFF8A889F;
    private static final int DIVIDER = 0xFF262838;

    private static final int CARD_H = 104;
    private static final int GAP = 8;

    private int catIndex = 0;
    private int scrollRow = 0;
    private int maxScrollRow = 0;
    private int filter = 0; // 0 все, 1 встроенные, 2 мои
    private String query = "";
    private boolean searchFocus = false;
    private List<PackIndex.Pack> packs = new ArrayList<>();

    private boolean hasHover = false;
    private String hoverKey = null;
    private String status = "";
    private long statusUntil = 0;

    private float s = 1f;
    private int ox = 0;
    private int oy = 0;
    private double vmx = -1;
    private double vmy = -1;

    // области для кликов (в координатах холста): {x, y, w, h}
    private final List<int[]> catRects = new ArrayList<>();
    private final int[][] pillRects = new int[3][];
    private final int[][] dotRects = new int[ACCENTS.length][];
    private int[] rSearch = new int[4], rFolder = new int[4], rDone = new int[4], rReset = new int[4], rClose = new int[4], rGrid = new int[4];

    public SkinsScreen() {
        super(Text.literal("KaSkins"));
    }

    @Override
    protected void init() {
        try {
            if (this.client != null) packs = PackIndex.get(this.client);
        } catch (Exception e) {
            status = "Не удалось прочитать паки: " + e.getMessage();
            statusUntil = System.currentTimeMillis() + 5000;
        }
    }

    // ---------- масштаб холста ----------

    private void computeScale() {
        s = Math.min((this.width - 16f) / VW, (this.height - 16f) / VH);
        s = Math.max(0.3f, Math.min(s, 1.6f));
        ox = Math.round((this.width - VW * s) / 2f);
        oy = Math.round((this.height - VH * s) / 2f);
    }

    private double vx(double mx) {
        return (mx - ox) / s;
    }

    private double vy(double my) {
        return (my - oy) / s;
    }

    // ---------- вспомогательные функции рисования ----------

    private int accent() {
        try {
            int i = Integer.parseInt(Mixer.selection.getOrDefault("_accent", "0"));
            return ACCENTS[Math.max(0, Math.min(ACCENTS.length - 1, i))];
        } catch (Exception e) {
            return ACCENTS[0];
        }
    }

    private static int soft(int argb, int alpha) {
        return (argb & 0x00FFFFFF) | (alpha << 24);
    }

    private Text t(String str) {
        return Text.literal(str).setStyle(Style.EMPTY.withFont(FONT));
    }

    private int tw(String str) {
        return this.textRenderer.getWidth(t(str));
    }

    /** Текст, вертикально отцентрованный относительно линии cy. */
    private void textAt(DrawContext c, String str, int x, int cy, int color) {
        c.drawText(this.textRenderer, t(str), x, cy - 4, color, false);
    }

    private void centerAt(DrawContext c, String str, int cx, int cy, int color) {
        textAt(c, str, cx - tw(str) / 2, cy, color);
    }

    private String fit(String str, int maxW) {
        if (tw(str) <= maxW) return str;
        while (str.length() > 1 && tw(str + "…") > maxW) str = str.substring(0, str.length() - 1);
        return str + "…";
    }

    private static void rr(DrawContext c, int x, int y, int w, int h, int r, int color) {
        r = Math.max(0, Math.min(r, Math.min(w, h) / 2));
        for (int i = 0; i < r; i++) {
            double dy = r - i - 0.5;
            int inset = (int) Math.ceil(r - Math.sqrt(r * r - dy * dy));
            c.fill(x + inset, y + i, x + w - inset, y + i + 1, color);
            c.fill(x + inset, y + h - i - 1, x + w - inset, y + h - i, color);
        }
        c.fill(x, y + r, x + w, y + h - r, color);
    }

    /** Скруглённая панель с тонкой рамкой. */
    private static void panel(DrawContext c, int x, int y, int w, int h, int r, int border, int fill) {
        rr(c, x, y, w, h, r, border);
        rr(c, x + 1, y + 1, w - 2, h - 2, r - 1, fill);
    }

    private static boolean in(double mx, double my, int[] r) {
        return mx >= r[0] && mx < r[0] + r[2] && my >= r[1] && my < r[1] + r[3];
    }

    private static boolean in(double mx, double my, int x, int y, int w, int h) {
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }

    private static int[] rect(int x, int y, int w, int h) {
        return new int[]{x, y, w, h};
    }

    private void drawCheck(DrawContext c, int x, int y, int color) {
        for (int i = 0; i < 3; i++) c.fill(x + i, y + 3 + i, x + i + 1, y + 4 + i, color);
        for (int i = 0; i < 5; i++) c.fill(x + 2 + i, y + 5 - i, x + 3 + i, y + 6 - i, color);
    }

    private void drawCross(DrawContext c, int x, int y, int size, int color) {
        for (int i = 0; i < size; i++) {
            c.fill(x + i, y + i, x + i + 1, y + i + 1, color);
            c.fill(x + size - 1 - i, y + i, x + size - i, y + i + 1, color);
        }
    }

    private void drawStar(DrawContext c, int cx, int cy, int color) {
        c.fill(cx - 1, cy - 6, cx + 1, cy + 6, color);
        c.fill(cx - 6, cy - 1, cx + 6, cy + 1, color);
        c.fill(cx - 3, cy - 3, cx + 3, cy + 3, color);
    }

    private void drawPreview(DrawContext c, String catId, PackIndex.Pack pack, int x, int y, int w, int h) {
        List<PackIndex.Preview> list = pack == null ? null : pack.previews.get(catId);
        if (list == null || list.isEmpty()) {
            centerAt(c, "нет превью", x + w / 2, y + h / 2, MUTED);
            return;
        }
        switch (catId) {
            case "inventory" -> {
                PackIndex.Preview p = list.get(0);
                float f = p.w() / 256f;
                int rw = Math.round(176 * f);
                int rh = Math.round(166 * f);
                int dw = h * 176 / 166;
                c.drawTexture(RenderLayer::getGuiTextured, p.id(), x + (w - dw) / 2, y, 0f, 0f, dw, h, rw, rh, p.w(), p.h());
            }
            case "menu" -> {
                int by = y + Math.max(0, (h - (list.size() * 20 - 6)) / 2);
                for (PackIndex.Preview p : list) {
                    int rh = Math.max(1, p.w() / 10);
                    c.drawTexture(RenderLayer::getGuiTextured, p.id(), x + 2, by, 0f, 0f, w - 4, 14, p.w(), rh, p.w(), p.h());
                    by += 20;
                }
            }
            default -> {
                int gap = 4;
                int size = Math.min(h - 4, (w - 4 - (list.size() - 1) * gap) / list.size());
                size = Math.max(16, Math.min(size, 40));
                int total = list.size() * size + (list.size() - 1) * gap;
                int sx = x + (w - total) / 2;
                int sy = y + (h - size) / 2;
                for (PackIndex.Preview p : list) {
                    int side = Math.min(p.w(), p.h());
                    c.drawTexture(RenderLayer::getGuiTextured, p.id(), sx, sy, 0f, 0f, size, size, side, side, p.w(), p.h());
                    sx += size + gap;
                }
            }
        }
    }

    private PackIndex.Pack findPack(String key) {
        if (key == null) return null;
        for (PackIndex.Pack p : packs) {
            if (p.key.equals(key)) return p;
        }
        return null;
    }

    private List<PackIndex.Pack> entries(Categories.Category cat) {
        List<PackIndex.Pack> out = new ArrayList<>();
        for (PackIndex.Pack p : packs) {
            if (!p.has(cat)) continue;
            if (filter == 1 && !p.builtin) continue;
            if (filter == 2 && p.builtin) continue;
            if (!query.isEmpty() && !p.name.toLowerCase().contains(query.toLowerCase())) continue;
            out.add(p);
        }
        return out;
    }

    // ---------- отрисовка ----------

    @Override
    public void render(DrawContext ctx, int mx, int my, float delta) {
        ctx.fill(0, 0, this.width, this.height, 0x38000000);
        computeScale();
        vmx = vx(mx);
        vmy = vy(my);

        MatrixStack m = ctx.getMatrices();
        m.push();
        m.translate(ox, oy, 0);
        m.scale(s, s, 1f);

        int acc = accent();
        Categories.Category cat = Categories.ALL.get(catIndex);

        drawSidebar(ctx, acc);
        panel(ctx, 178, 0, 622, VH, 10, PANEL_BORDER, PANEL);
        ctx.fill(598, 16, 599, VH - 16, DIVIDER);
        drawCenter(ctx, acc, cat);
        drawRight(ctx, acc, cat);

        if (System.currentTimeMillis() < statusUntil && !status.isEmpty()) {
            int sw = tw(status) + 24;
            int sx = 194 + 394 / 2 - sw / 2;
            rr(ctx, sx, VH - 52, sw, 22, 7, soft(acc, 0xF0));
            centerAt(ctx, status, 194 + 394 / 2, VH - 41, 0xFF0B0C12);
        }
        m.pop();
    }

    private void drawSidebar(DrawContext ctx, int acc) {
        panel(ctx, 0, 0, 168, VH, 10, PANEL_BORDER, PANEL);
        drawStar(ctx, 26, 26, acc);
        textAt(ctx, "KaSkins", 44, 26, TEXT);

        catRects.clear();
        MatrixStack m = ctx.getMatrices();
        int y = 56;
        String lastSection = "";
        boolean first = true;
        for (int i = 0; i < Categories.ALL.size(); i++) {
            Categories.Category c = Categories.ALL.get(i);
            if (!c.section().equals(lastSection)) {
                lastSection = c.section();
                if (!first) y += 10;
                first = false;
                textAt(ctx, lastSection, 18, y + 8, MUTED);
                y += 20;
            }
            boolean sel = i == catIndex;
            int[] r = rect(8, y, 152, 26);
            if (sel) rr(ctx, r[0], r[1], r[2], r[3], 7, soft(acc, 0x3C));
            else if (in(vmx, vmy, r)) rr(ctx, r[0], r[1], r[2], r[3], 7, 0x14FFFFFF);

            m.push();
            m.translate(18, y + 5, 0);
            m.scale(0.9f, 0.9f, 1f);
            ctx.drawItem(new ItemStack(c.icon()), 0, 0);
            m.pop();
            textAt(ctx, fit(c.title(), 108), 42, y + 13, sel ? TEXT : SUBTLE);
            catRects.add(new int[]{r[0], r[1], r[2], r[3], i});
            y += 28;
        }

        // цвета акцента внизу
        int cur = 0;
        try {
            cur = Integer.parseInt(Mixer.selection.getOrDefault("_accent", "0"));
        } catch (Exception ignored) {
        }
        int dy = VH - 30;
        for (int i = 0; i < ACCENTS.length; i++) {
            int dx = 18 + i * 22;
            dotRects[i] = rect(dx - 3, dy - 3, 18, 18);
            if (i == cur) {
                rr(ctx, dx - 3, dy - 3, 18, 18, 9, 0xCCFFFFFF);
                rr(ctx, dx - 2, dy - 2, 16, 16, 8, PANEL);
            }
            rr(ctx, dx, dy, 12, 12, 6, ACCENTS[i]);
        }
    }

    private void drawCenter(DrawContext ctx, int acc, Categories.Category cat) {
        final int cx0 = 194, cx1 = 588;
        textAt(ctx, cat.title(), cx0, 26, TEXT);

        int sw = 124;
        rSearch = rect(cx1 - sw, 15, sw, 22);
        rr(ctx, rSearch[0], rSearch[1], rSearch[2], rSearch[3], 7, FIELD);
        if (searchFocus) {
            rr(ctx, rSearch[0] - 1, rSearch[1] - 1, rSearch[2] + 2, rSearch[3] + 2, 8, soft(acc, 0x99));
            rr(ctx, rSearch[0], rSearch[1], rSearch[2], rSearch[3], 7, FIELD);
        }
        int ix = rSearch[0] + 8, iy = rSearch[1] + 6;
        rr(ctx, ix, iy, 9, 9, 4, MUTED);
        rr(ctx, ix + 1, iy + 1, 7, 7, 3, FIELD);
        for (int i = 0; i < 3; i++) ctx.fill(ix + 7 + i, iy + 7 + i, ix + 8 + i, iy + 8 + i, MUTED);
        String shown = query.isEmpty() ? "Поиск паков" : fit(query, sw - 36);
        textAt(ctx, shown, rSearch[0] + 24, rSearch[1] + 11, query.isEmpty() ? MUTED : TEXT);
        if (searchFocus && (System.currentTimeMillis() / 500) % 2 == 0) {
            int cxp = rSearch[0] + 24 + (query.isEmpty() ? 0 : tw(fit(query, sw - 36)));
            ctx.fill(cxp, rSearch[1] + 6, cxp + 1, rSearch[1] + 16, TEXT);
        }

        String fl = "Папка паков";
        int fw = tw(fl) + 22;
        rFolder = rect(rSearch[0] - 8 - fw, 15, fw, 22);
        rr(ctx, rFolder[0], rFolder[1], rFolder[2], rFolder[3], 7, in(vmx, vmy, rFolder) ? INNER_HOVER : INNER);
        centerAt(ctx, fl, rFolder[0] + fw / 2, rFolder[1] + 11, TEXT);

        ctx.fill(cx0, 48, cx1, 49, DIVIDER);

        String[] labels = {"Все", "Встроенные", "Мои"};
        int x = cx0;
        for (int i = 0; i < 3; i++) {
            int w = tw(labels[i]) + 22;
            pillRects[i] = rect(x, 58, w, 22);
            boolean on = i == filter;
            rr(ctx, x, 58, w, 22, 7, on ? soft(acc, 0x3C) : (in(vmx, vmy, pillRects[i]) ? INNER_HOVER : INNER));
            centerAt(ctx, labels[i], x + w / 2, 69, on ? acc : MUTED);
            x += w + 6;
        }

        drawGrid(ctx, acc, cat, cx0, cx1);
    }

    private void drawGrid(DrawContext ctx, int acc, Categories.Category cat, int cx0, int cx1) {
        int gy0 = 92, gy1 = VH - 16;
        rGrid = rect(cx0, gy0, cx1 - cx0, gy1 - gy0);

        List<PackIndex.Pack> list = entries(cat);
        boolean withStd = query.isEmpty() && filter == 0;
        int n = list.size() + (withStd ? 1 : 0);
        int cols = 4;
        final int CARD_W = ((cx1 - cx0) - (cols - 1) * GAP) / cols;
        int rows = (n + cols - 1) / cols;
        int visibleRows = Math.max(1, (gy1 - gy0 + GAP) / (CARD_H + GAP));
        maxScrollRow = Math.max(0, rows - visibleRows);
        scrollRow = Math.max(0, Math.min(scrollRow, maxScrollRow));

        String selKey = Mixer.selection.get(cat.id());
        hasHover = false;
        hoverKey = null;

        for (int i = 0; i < n; i++) {
            int row = i / cols;
            if (row < scrollRow || row >= scrollRow + visibleRows) continue;
            int col = i % cols;
            int x = cx0 + col * (CARD_W + GAP);
            int y = gy0 + (row - scrollRow) * (CARD_H + GAP);

            PackIndex.Pack pack = (withStd && i == 0) ? null : list.get(i - (withStd ? 1 : 0));
            String key = pack == null ? null : pack.key;
            boolean hov = in(vmx, vmy, x, y, CARD_W, CARD_H);
            boolean sel = Objects.equals(selKey, key);
            if (hov) {
                hasHover = true;
                hoverKey = key;
            }

            int bg = hov ? INNER_HOVER : INNER;
            if (sel) {
                rr(ctx, x, y, CARD_W, CARD_H, 8, acc);
                rr(ctx, x + 1, y + 1, CARD_W - 2, CARD_H - 2, 7, bg);
            } else {
                rr(ctx, x, y, CARD_W, CARD_H, 8, bg);
            }

            if (pack == null) {
                centerAt(ctx, "Без изменений", x + CARD_W / 2, y + 36, MUTED);
            } else {
                drawPreview(ctx, cat.id(), pack, x + 6, y + 10, CARD_W - 12, 52);
            }
            String name = pack == null ? "Стандарт" : pack.name;
            centerAt(ctx, fit(name, CARD_W - 12), x + CARD_W / 2, y + 76, sel ? acc : TEXT);
            if (pack != null && pack.builtin) centerAt(ctx, "встроенный", x + CARD_W / 2, y + 90, MUTED);
            if (sel) {
                rr(ctx, x + CARD_W - 20, y + 6, 14, 14, 7, acc);
                drawCheck(ctx, x + CARD_W - 18, y + 8, 0xFF0B0C12);
            }
        }

        if (n == 0 || (n == 1 && withStd)) {
            centerAt(ctx, "Положи ресурспаки в папку resourcepacks", (cx0 + cx1) / 2, gy0 + CARD_H + 24, MUTED);
        }

        if (maxScrollRow > 0) {
            int trackH = gy1 - gy0;
            int thumbH = Math.max(24, trackH * visibleRows / rows);
            int thumbY = gy0 + (trackH - thumbH) * scrollRow / maxScrollRow;
            rr(ctx, cx1 + 5, gy0, 3, trackH, 1, 0xFF1E2030);
            rr(ctx, cx1 + 5, thumbY, 3, thumbH, 1, acc);
        }
    }

    private void drawRight(DrawContext ctx, int acc, Categories.Category cat) {
        int rx = 608, rw = 176;
        textAt(ctx, "Просмотр", rx, 26, TEXT);

        rClose = rect(rx + rw - 20, 16, 20, 20);
        boolean closeHov = in(vmx, vmy, rClose);
        if (closeHov) rr(ctx, rClose[0], rClose[1], 20, 20, 6, 0x1AFFFFFF);
        drawCross(ctx, rClose[0] + 6, rClose[1] + 6, 8, closeHov ? TEXT : MUTED);

        String selKey = Mixer.selection.get(cat.id());
        String shownKey = hasHover ? hoverKey : selKey;
        PackIndex.Pack shown = findPack(shownKey);

        int pvH = 128;
        rr(ctx, rx, 48, rw, pvH, 8, FIELD);
        for (int dx = 10; dx < rw - 4; dx += 10) {
            for (int dy = 10; dy < pvH - 4; dy += 10) ctx.fill(rx + dx, 48 + dy, rx + dx + 1, 48 + dy + 1, 0x18FFFFFF);
        }
        if (shown == null) {
            centerAt(ctx, "Без изменений", rx + rw / 2, 48 + pvH / 2, MUTED);
        } else {
            drawPreview(ctx, cat.id(), shown, rx + 8, 56, rw - 16, pvH - 16);
        }

        centerAt(ctx, fit(shown == null ? "Стандарт" : shown.name, rw), rx + rw / 2, 48 + pvH + 20, TEXT);
        centerAt(ctx, cat.title(), rx + rw / 2, 48 + pvH + 36, MUTED);
        ctx.fill(rx, 48 + pvH + 50, rx + rw, 48 + pvH + 51, DIVIDER);
        textAt(ctx, "Выбрано", rx, 48 + pvH + 68, MUTED);
        PackIndex.Pack selPack = findPack(selKey);
        textAt(ctx, fit(selPack == null ? "Стандарт" : selPack.name, rw), rx, 48 + pvH + 84, TEXT);

        rReset = rect(rx, VH - 16 - 24 - 8 - 26, rw, 26);
        rr(ctx, rReset[0], rReset[1], rReset[2], rReset[3], 8, in(vmx, vmy, rReset) ? INNER_HOVER : INNER);
        centerAt(ctx, "Сбросить", rx + rw / 2, rReset[1] + 13, TEXT);

        rDone = rect(rx, VH - 16 - 26, rw, 26);
        rr(ctx, rDone[0], rDone[1], rDone[2], rDone[3], 8, in(vmx, vmy, rDone) ? soft(acc, 0xE6) : acc);
        centerAt(ctx, "Готово", rx + rw / 2, rDone[1] + 13, 0xFF0B0C12);
    }

    // ---------- ввод ----------

    private void choose(Categories.Category cat, String key) {
        String cur = Mixer.selection.get(cat.id());
        if (Objects.equals(cur, key)) return;
        if (key == null) Mixer.selection.remove(cat.id());
        else Mixer.selection.put(cat.id(), key);
        Mixer.save();
        try {
            Mixer.apply(this.client);
            status = "Применено";
        } catch (Exception ex) {
            status = "Ошибка: " + ex.getMessage();
        }
        statusUntil = System.currentTimeMillis() + 3000;
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        computeScale();
        double x = vx(mx);
        double y = vy(my);
        if (button == 0) {
            for (int i = 0; i < dotRects.length; i++) {
                if (dotRects[i] != null && in(x, y, dotRects[i])) {
                    Mixer.selection.put("_accent", String.valueOf(i));
                    Mixer.save();
                    return true;
                }
            }
            for (int[] r : catRects) {
                if (in(x, y, r[0], r[1], r[2], r[3])) {
                    catIndex = r[4];
                    scrollRow = 0;
                    return true;
                }
            }
            for (int i = 0; i < pillRects.length; i++) {
                if (pillRects[i] != null && in(x, y, pillRects[i])) {
                    filter = i;
                    scrollRow = 0;
                    return true;
                }
            }
            searchFocus = in(x, y, rSearch);
            if (searchFocus) return true;

            if (in(x, y, rFolder)) {
                try {
                    Util.getOperatingSystem().open(this.client.getResourcePackDir().toFile());
                } catch (Exception ex) {
                    status = "Не удалось открыть папку";
                    statusUntil = System.currentTimeMillis() + 3000;
                }
                return true;
            }
            if (in(x, y, rDone) || in(x, y, rClose)) {
                this.close();
                return true;
            }
            Categories.Category cat = Categories.ALL.get(catIndex);
            if (in(x, y, rReset)) {
                choose(cat, null);
                return true;
            }
            if (hasHover && in(x, y, rGrid)) {
                choose(cat, hoverKey);
                return true;
            }
        }
        return super.mouseClicked(mx, my, button);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
        if (verticalAmount != 0) {
            scrollRow = Math.max(0, Math.min(maxScrollRow, scrollRow - (int) Math.signum(verticalAmount)));
        }
        return true;
    }

    @Override
    public boolean charTyped(char chr, int modifiers) {
        if (searchFocus && chr >= 32 && chr != 127 && query.length() < 40) {
            query += chr;
            scrollRow = 0;
            return true;
        }
        return super.charTyped(chr, modifiers);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (searchFocus) {
            if (keyCode == GLFW.GLFW_KEY_BACKSPACE) {
                if (!query.isEmpty()) query = query.substring(0, query.length() - 1);
                scrollRow = 0;
                return true;
            }
            if (keyCode == GLFW.GLFW_KEY_ENTER || keyCode == GLFW.GLFW_KEY_KP_ENTER) {
                searchFocus = false;
                return true;
            }
        } else if (keyCode == GLFW.GLFW_KEY_RIGHT_SHIFT) {
            this.close();
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }
}
