package ru.kaskins;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.item.ItemStack;
import net.minecraft.text.Style;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import net.minecraft.util.Util;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/** Окно выбора текстур: слева разделы, справа большая панель с карточками и просмотром. */
public class SkinsScreen extends Screen {
    private static final Identifier FONT = Identifier.of(KaSkinsClient.MOD_ID, "ui");

    private static final int[] ACCENTS = {0xFFA78BFA, 0xFFFF6B6B, 0xFF5AA9FF, 0xFF4ADE9C, 0xFFFF7EC8, 0xFFFFB86B};

    private static final int PANEL = 0xEB13151E;
    private static final int PANEL_SOLID = 0xFF13151E;
    private static final int INNER = 0xFF1C1E2B;
    private static final int INNER_HOVER = 0xFF282B3D;
    private static final int FIELD = 0xFF0F1118;
    private static final int TEXT = 0xFFEDEBFA;
    private static final int MUTED = 0xFF8D8BA3;
    private static final int DIVIDER = 0x26FFFFFF;

    private static final int CARD_W_MIN = 108;
    private static final int CARD_H = 96;
    private static final int GAP = 8;

    private int catIndex = 0;
    private int scroll = 0;
    private int scrollMax = 0;
    private int filter = 0; // 0 все, 1 встроенные, 2 мои
    private String query = "";
    private boolean searchFocus = false;
    private List<PackIndex.Pack> packs = new ArrayList<>();

    private boolean hasHover = false;
    private String hoverKey = null;
    private String status = "";
    private long statusUntil = 0;

    // области для кликов: {x, y, w, h}
    private final List<int[]> catRects = new ArrayList<>();
    private final int[][] pillRects = new int[3][];
    private final int[][] dotRects = new int[ACCENTS.length][];
    private int[] rSearch = new int[4], rFolder = new int[4], rDone = new int[4], rReset = new int[4], rClose = new int[4], rGrid = new int[4];

    private int pw, ph, px, py, lw, mainX, mainW, rightW, centerX, centerW, rightX;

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

    // ---------- вспомогательные функции ----------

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

    private Text t(String s) {
        return Text.literal(s).setStyle(Style.EMPTY.withFont(FONT));
    }

    private int tw(String s) {
        return this.textRenderer.getWidth(t(s));
    }

    private void text(DrawContext c, String s, int x, int y, int color) {
        c.drawText(this.textRenderer, t(s), x, y, color, false);
    }

    private void centered(DrawContext c, String s, int cx, int y, int color) {
        text(c, s, cx - tw(s) / 2, y, color);
    }

    private String fit(String s, int maxW) {
        if (tw(s) <= maxW) return s;
        while (s.length() > 1 && tw(s + "…") > maxW) s = s.substring(0, s.length() - 1);
        return s + "…";
    }

    /** Скруглённый прямоугольник с радиусом r. */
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
            centered(c, "нет превью", x + w / 2, y + h / 2 - 4, MUTED);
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
                    c.drawTexture(RenderLayer::getGuiTextured, p.id(), x + 4, by, 0f, 0f, w - 8, 14, p.w(), rh, p.w(), p.h());
                    by += 20;
                }
            }
            default -> {
                int size = Math.min(h - 6, (w - 8) / list.size() - 6);
                size = Math.max(16, Math.min(size, 44));
                int total = list.size() * size + (list.size() - 1) * 6;
                int sx = x + (w - total) / 2;
                int sy = y + (h - size) / 2;
                for (PackIndex.Preview p : list) {
                    int side = Math.min(p.w(), p.h());
                    c.drawTexture(RenderLayer::getGuiTextured, p.id(), sx, sy, 0f, 0f, size, size, side, side, p.w(), p.h());
                    sx += size + 6;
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
        // без размытия: мир остаётся виден, лишь чуть притемнён
        ctx.fill(0, 0, this.width, this.height, 0x38000000);

        pw = Math.min(this.width - 24, 720);
        ph = Math.min(this.height - 24, 380);
        px = (this.width - pw) / 2;
        py = (this.height - ph) / 2;
        lw = Math.min(150, pw * 22 / 100);
        mainX = px + lw + 8;
        mainW = pw - lw - 8;
        rightW = Math.min(172, mainW * 30 / 100);
        rightX = mainX + mainW - rightW;
        centerX = mainX + 14;
        centerW = rightX - 8 - centerX;

        int acc = accent();
        Categories.Category cat = Categories.ALL.get(catIndex);

        drawSidebar(ctx, mx, my, acc);

        rr(ctx, mainX, py, mainW, ph, 8, PANEL);
        ctx.fill(rightX - 7, py + 12, rightX - 6, py + ph - 12, DIVIDER);

        drawCenter(ctx, mx, my, acc, cat);
        drawRight(ctx, mx, my, acc, cat);

        if (System.currentTimeMillis() < statusUntil && !status.isEmpty()) {
            int sw = tw(status) + 20;
            int sx = centerX + centerW / 2 - sw / 2;
            rr(ctx, sx, py + ph - 30, sw, 18, 6, soft(acc, 0xE0));
            centered(ctx, status, centerX + centerW / 2, py + ph - 25, 0xFF0B0C12);
        }
    }

    private void drawSidebar(DrawContext ctx, int mx, int my, int acc) {
        rr(ctx, px, py, lw, ph, 8, PANEL);
        drawStar(ctx, px + 18, py + 20, acc);
        text(ctx, "KaSkins", px + 32, py + 16, TEXT);

        catRects.clear();
        int y = py + 42;
        String lastSection = "";
        for (int i = 0; i < Categories.ALL.size(); i++) {
            Categories.Category c = Categories.ALL.get(i);
            if (!c.section().equals(lastSection)) {
                lastSection = c.section();
                y += 4;
                text(ctx, lastSection, px + 14, y, MUTED);
                y += 14;
            }
            boolean sel = i == catIndex;
            int[] r = rect(px + 6, y - 3, lw - 12, 20);
            if (sel) rr(ctx, r[0], r[1], r[2], r[3], 5, soft(acc, 0x3A));
            else if (in(mx, my, r)) rr(ctx, r[0], r[1], r[2], r[3], 5, 0x14FFFFFF);
            ctx.drawItem(new ItemStack(c.icon()), px + 10, y - 1);
            text(ctx, fit(c.title(), lw - 40), px + 32, y + 1, sel ? TEXT : 0xFFC9C7DA);
            catRects.add(new int[]{r[0], r[1], r[2], r[3], i});
            y += 22;
        }

        // цвета акцента внизу
        int dy = py + ph - 22;
        int dx = px + 14;
        int cur = 0;
        try {
            cur = Integer.parseInt(Mixer.selection.getOrDefault("_accent", "0"));
        } catch (Exception ignored) {
        }
        for (int i = 0; i < ACCENTS.length; i++) {
            dotRects[i] = rect(dx - 2, dy - 2, 16, 16);
            if (i == cur) {
                rr(ctx, dx - 2, dy - 2, 16, 16, 8, 0xAAFFFFFF);
                rr(ctx, dx - 1, dy - 1, 14, 14, 7, PANEL_SOLID);
            }
            rr(ctx, dx, dy, 12, 12, 6, ACCENTS[i]);
            dx += Math.max(15, (lw - 28) / ACCENTS.length);
        }
    }

    private void drawCenter(DrawContext ctx, int mx, int my, int acc, Categories.Category cat) {
        text(ctx, cat.title(), centerX, py + 16, TEXT);

        // поиск
        int sw = Math.min(130, centerW / 3);
        rSearch = rect(centerX + centerW - sw, py + 10, sw, 20);
        rr(ctx, rSearch[0], rSearch[1], rSearch[2], rSearch[3], 6, FIELD);
        if (searchFocus) ctx.drawBorder(rSearch[0], rSearch[1], rSearch[2], rSearch[3], soft(acc, 0xAA));
        int ix = rSearch[0] + 7, iy = rSearch[1] + 6;
        rr(ctx, ix, iy, 8, 8, 4, MUTED);
        rr(ctx, ix + 1, iy + 1, 6, 6, 3, FIELD);
        for (int i = 0; i < 3; i++) ctx.fill(ix + 7 + i, iy + 7 + i, ix + 8 + i, iy + 8 + i, MUTED);
        String shown = query.isEmpty() ? "Поиск паков" : fit(query, sw - 30);
        text(ctx, shown, rSearch[0] + 22, rSearch[1] + 6, query.isEmpty() ? MUTED : TEXT);
        if (searchFocus && (System.currentTimeMillis() / 500) % 2 == 0) {
            int cxp = rSearch[0] + 22 + (query.isEmpty() ? 0 : tw(fit(query, sw - 30)));
            ctx.fill(cxp, rSearch[1] + 5, cxp + 1, rSearch[1] + 15, TEXT);
        }

        // кнопка «Папка паков»
        String fl = "Папка паков";
        int fw = tw(fl) + 18;
        rFolder = rect(rSearch[0] - 8 - fw, py + 10, fw, 20);
        rr(ctx, rFolder[0], rFolder[1], rFolder[2], rFolder[3], 6, in(mx, my, rFolder) ? INNER_HOVER : INNER);
        centered(ctx, fl, rFolder[0] + fw / 2, rFolder[1] + 6, TEXT);

        ctx.fill(centerX, py + 38, centerX + centerW, py + 39, DIVIDER);

        // фильтры-пилюли
        String[] labels = {"Все", "Встроенные", "Мои"};
        int x = centerX;
        for (int i = 0; i < 3; i++) {
            int w = tw(labels[i]) + 18;
            pillRects[i] = rect(x, py + 46, w, 18);
            boolean on = i == filter;
            rr(ctx, x, py + 46, w, 18, 6, on ? soft(acc, 0x38) : (in(mx, my, pillRects[i]) ? INNER_HOVER : INNER));
            centered(ctx, labels[i], x + w / 2, py + 51, on ? acc : MUTED);
            x += w + 6;
        }

        drawGrid(ctx, mx, my, acc, cat);
    }

    private void drawGrid(DrawContext ctx, int mx, int my, int acc, Categories.Category cat) {
        int gx0 = centerX, gx1 = centerX + centerW, gy0 = py + 72, gy1 = py + ph - 12;
        rGrid = rect(gx0, gy0, gx1 - gx0, gy1 - gy0);

        List<PackIndex.Pack> list = entries(cat);
        boolean withStd = query.isEmpty() && filter == 0;
        int n = list.size() + (withStd ? 1 : 0);
        int usable = centerW - 8;
        int cols = Math.max(1, (usable + GAP) / (CARD_W_MIN + GAP));
        final int CARD_W = (usable - (cols - 1) * GAP) / cols;
        int rows = (n + cols - 1) / cols;
        int contentH = rows * (CARD_H + GAP);
        scrollMax = Math.max(0, contentH - (gy1 - gy0));
        scroll = Math.max(0, Math.min(scroll, scrollMax));

        String selKey = Mixer.selection.get(cat.id());
        hasHover = false;
        hoverKey = null;

        ctx.enableScissor(gx0, gy0, gx1, gy1);
        for (int i = 0; i < n; i++) {
            int col = i % cols;
            int row = i / cols;
            int x = gx0 + col * (CARD_W + GAP);
            int y = gy0 - scroll + row * (CARD_H + GAP);

            PackIndex.Pack pack = (withStd && i == 0) ? null : list.get(i - (withStd ? 1 : 0));
            String key = pack == null ? null : pack.key;
            boolean hov = in(mx, my, x, y, CARD_W, CARD_H) && in(mx, my, rGrid);
            boolean sel = Objects.equals(selKey, key);
            if (hov) {
                hasHover = true;
                hoverKey = key;
            }

            if (sel) {
                rr(ctx, x, y, CARD_W, CARD_H, 7, acc);
                rr(ctx, x + 1, y + 1, CARD_W - 2, CARD_H - 2, 6, hov ? INNER_HOVER : INNER);
            } else {
                rr(ctx, x, y, CARD_W, CARD_H, 7, hov ? INNER_HOVER : INNER);
            }

            if (pack == null) {
                centered(ctx, "Без изменений", x + CARD_W / 2, y + 28, MUTED);
            } else {
                drawPreview(ctx, cat.id(), pack, x + 6, y + 8, CARD_W - 12, 56);
            }
            String name = pack == null ? "Стандарт" : pack.name;
            centered(ctx, fit(name, CARD_W - 12), x + CARD_W / 2, y + 72, sel ? acc : TEXT);
            if (pack != null && pack.builtin) centered(ctx, "встроенный", x + CARD_W / 2, y + 83, MUTED);
            if (sel) {
                rr(ctx, x + CARD_W - 20, y + 6, 14, 14, 7, acc);
                drawCheck(ctx, x + CARD_W - 18, y + 8, 0xFF0B0C12);
            }
        }
        ctx.disableScissor();

        if (n == 0 || (n == 1 && withStd)) {
            centered(ctx, "Положи ресурспаки в папку resourcepacks", centerX + centerW / 2, gy0 + CARD_H + 16, MUTED);
        }

        if (scrollMax > 0) {
            int trackH = gy1 - gy0;
            int barH = Math.max(18, trackH * trackH / (trackH + scrollMax));
            int barY = gy0 + (trackH - barH) * scroll / scrollMax;
            rr(ctx, gx1 + 1, barY, 3, barH, 1, soft(acc, 0xCC));
        }
    }

    private void drawRight(DrawContext ctx, int mx, int my, int acc, Categories.Category cat) {
        int rx = rightX;
        text(ctx, "Просмотр", rx + 6, py + 16, TEXT);

        rClose = rect(mainX + mainW - 26, py + 10, 18, 18);
        boolean closeHov = in(mx, my, rClose);
        if (closeHov) rr(ctx, rClose[0], rClose[1], 18, 18, 5, 0x1AFFFFFF);
        drawCross(ctx, rClose[0] + 5, rClose[1] + 5, 8, closeHov ? TEXT : MUTED);

        String selKey = Mixer.selection.get(cat.id());
        String shownKey = hasHover ? hoverKey : selKey;
        PackIndex.Pack shown = findPack(shownKey);

        int boxW = rightW - 12;
        int pvH = Math.max(70, Math.min(130, ph * 38 / 100));
        rr(ctx, rx + 2, py + 40, boxW, pvH, 7, FIELD);
        for (int dx = 8; dx < boxW - 4; dx += 9) {
            for (int dy = 8; dy < pvH - 4; dy += 9) ctx.fill(rx + 2 + dx, py + 40 + dy, rx + 3 + dx, py + 41 + dy, 0x16FFFFFF);
        }
        if (shown == null) {
            centered(ctx, "Без изменений", rx + 2 + boxW / 2, py + 40 + pvH / 2 - 4, MUTED);
        } else {
            drawPreview(ctx, cat.id(), shown, rx + 8, py + 46, boxW - 12, pvH - 12);
        }

        int y = py + 40 + pvH + 10;
        centered(ctx, fit(shown == null ? "Стандарт" : shown.name, boxW), rx + 2 + boxW / 2, y, TEXT);
        y += 13;
        centered(ctx, cat.title(), rx + 2 + boxW / 2, y, MUTED);
        y += 16;
        ctx.fill(rx + 2, y, rx + 2 + boxW, y + 1, DIVIDER);
        y += 8;
        text(ctx, "Выбрано", rx + 6, y, MUTED);
        y += 12;
        PackIndex.Pack selPack = findPack(selKey);
        text(ctx, fit(selPack == null ? "Стандарт" : selPack.name, boxW - 8), rx + 6, y, TEXT);

        rDone = rect(rx + 2, py + ph - 32, boxW, 22);
        rr(ctx, rDone[0], rDone[1], rDone[2], rDone[3], 7, in(mx, my, rDone) ? soft(acc, 0xE6) : acc);
        centered(ctx, "Готово", rDone[0] + boxW / 2, rDone[1] + 7, 0xFF0B0C12);

        rReset = rect(rx + 2, py + ph - 60, boxW, 22);
        rr(ctx, rReset[0], rReset[1], rReset[2], rReset[3], 7, in(mx, my, rReset) ? INNER_HOVER : INNER);
        centered(ctx, "Сбросить", rReset[0] + boxW / 2, rReset[1] + 7, TEXT);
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
        if (button == 0) {
            for (int i = 0; i < dotRects.length; i++) {
                if (dotRects[i] != null && in(mx, my, dotRects[i])) {
                    Mixer.selection.put("_accent", String.valueOf(i));
                    Mixer.save();
                    return true;
                }
            }
            for (int[] r : catRects) {
                if (in(mx, my, r[0], r[1], r[2], r[3])) {
                    catIndex = r[4];
                    scroll = 0;
                    return true;
                }
            }
            for (int i = 0; i < pillRects.length; i++) {
                if (pillRects[i] != null && in(mx, my, pillRects[i])) {
                    filter = i;
                    scroll = 0;
                    return true;
                }
            }
            searchFocus = in(mx, my, rSearch);
            if (searchFocus) return true;

            if (in(mx, my, rFolder)) {
                try {
                    Util.getOperatingSystem().open(this.client.getResourcePackDir().toFile());
                } catch (Exception ex) {
                    status = "Не удалось открыть папку";
                    statusUntil = System.currentTimeMillis() + 3000;
                }
                return true;
            }
            if (in(mx, my, rDone) || in(mx, my, rClose)) {
                this.close();
                return true;
            }
            Categories.Category cat = Categories.ALL.get(catIndex);
            if (in(mx, my, rReset)) {
                choose(cat, null);
                return true;
            }
            if (hasHover && in(mx, my, rGrid)) {
                choose(cat, hoverKey);
                return true;
            }
        }
        return super.mouseClicked(mx, my, button);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
        scroll = (int) Math.max(0, Math.min(scrollMax, scroll - verticalAmount * 18));
        return true;
    }

    @Override
    public boolean charTyped(char chr, int modifiers) {
        if (searchFocus && chr >= 32 && chr != 127 && query.length() < 40) {
            query += chr;
            scroll = 0;
            return true;
        }
        return super.charTyped(chr, modifiers);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (searchFocus) {
            if (keyCode == GLFW.GLFW_KEY_BACKSPACE) {
                if (!query.isEmpty()) query = query.substring(0, query.length() - 1);
                scroll = 0;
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
