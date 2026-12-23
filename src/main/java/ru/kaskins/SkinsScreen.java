package ru.kaskins;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.item.ItemStack;
import net.minecraft.text.Text;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/** Окно выбора: слева разделы, посередине паки с превью, справа просмотр выбранного. */
public class SkinsScreen extends Screen {
    private static final int ACCENT = 0xFF7CCBFF;
    private static final int BG = 0xF2101522;
    private static final int PANEL = 0xFF161B2D;
    private static final int CARD = 0xFF1C2238;
    private static final int CARD_HOVER = 0xFF283152;
    private static final int TEXT = 0xFFE8EEFF;
    private static final int MUTED = 0xFF8D97B5;

    private static final int CARD_W_MIN = 112;
    private static final int CARD_H = 100;
    private static final int GAP = 8;

    private int catIndex = 0;
    private int scroll = 0;
    private int scrollMax = 0;
    private String query = "";
    private TextFieldWidget search;
    private List<PackIndex.Pack> packs = new ArrayList<>();

    private final List<int[]> catRects = new ArrayList<>();
    private boolean hasHover = false;
    private String hoverKey = null;
    private String status = "";
    private long statusUntil = 0;

    private int pw, ph, px, py, sideW, rightW, cx, cw;
    private int gx0, gy0, gx1, gy1;
    private int doneX, doneY, doneW, doneH;
    private int closeX, closeY;

    public SkinsScreen() {
        super(Text.literal("KaSkins"));
    }

    private void layout() {
        pw = Math.min(this.width - 16, 620);
        ph = Math.min(this.height - 16, 320);
        px = (this.width - pw) / 2;
        py = (this.height - ph) / 2;
        sideW = Math.min(140, pw / 4 + 8);
        rightW = Math.min(150, pw / 4);
        cx = px + sideW + 6;
        cw = pw - sideW - rightW - 18;
        gx0 = cx;
        gx1 = cx + cw;
        gy0 = py + 40;
        gy1 = py + ph - 12;
    }

    @Override
    protected void init() {
        try {
            if (this.client != null) packs = PackIndex.get(this.client);
        } catch (Exception e) {
            status = "Не удалось прочитать паки: " + e.getMessage();
            statusUntil = System.currentTimeMillis() + 5000;
        }
        layout();
        search = new TextFieldWidget(this.textRenderer, cx + cw - 128, py + 10, 126, 16, Text.literal("Поиск"));
        search.setPlaceholder(Text.literal("Поиск паков..."));
        search.setChangedListener(s -> {
            query = s.toLowerCase();
            scroll = 0;
        });
        this.addDrawableChild(search);
    }

    // ---------- рисование ----------

    private static void round(DrawContext c, int x, int y, int w, int h, int color) {
        c.fill(x + 2, y, x + w - 2, y + h, color);
        c.fill(x, y + 2, x + w, y + h - 2, color);
        c.fill(x + 1, y + 1, x + w - 1, y + h - 1, color);
    }

    private static boolean in(double mx, double my, int x, int y, int w, int h) {
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }

    private void text(DrawContext c, String s, int x, int y, int color) {
        c.drawText(this.textRenderer, s, x, y, color, false);
    }

    private void centered(DrawContext c, String s, int cxm, int y, int color) {
        c.drawText(this.textRenderer, s, cxm - this.textRenderer.getWidth(s) / 2, y, color, false);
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
                int size = Math.min(h - 8, (w - 8) / list.size() - 6);
                size = Math.max(16, Math.min(size, 40));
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
            if (p.has(cat) && (query.isEmpty() || p.name.toLowerCase().contains(query))) out.add(p);
        }
        return out;
    }

    @Override
    public void render(DrawContext ctx, int mx, int my, float delta) {
        this.renderBackground(ctx, mx, my, delta);
        layout();

        round(ctx, px, py, pw, ph, BG);
        ctx.drawBorder(px, py, pw, ph, 0x447CCBFF);

        Categories.Category cat = Categories.ALL.get(catIndex);
        drawSidebar(ctx, mx, my);
        drawGrid(ctx, mx, my, cat);
        drawRight(ctx, mx, my, cat);
        search.render(ctx, mx, my, delta);

        if (System.currentTimeMillis() < statusUntil && !status.isEmpty()) {
            centered(ctx, status, cx + cw / 2, py + ph - 10, ACCENT);
        }
    }

    private void drawSidebar(DrawContext ctx, int mx, int my) {
        round(ctx, px + 6, py + 6, sideW - 6, ph - 12, PANEL);
        text(ctx, "KaSkins", px + 14, py + 14, ACCENT);

        catRects.clear();
        int y = py + 34;
        String lastSection = "";
        for (int i = 0; i < Categories.ALL.size(); i++) {
            Categories.Category c = Categories.ALL.get(i);
            if (!c.section().equals(lastSection)) {
                lastSection = c.section();
                y += 4;
                text(ctx, lastSection, px + 14, y, MUTED);
                y += 13;
            }
            int rw = sideW - 14;
            boolean sel = i == catIndex;
            boolean hov = in(mx, my, px + 10, y - 2, rw, 20);
            if (sel) round(ctx, px + 10, y - 2, rw, 20, 0xFF2A3558);
            else if (hov) round(ctx, px + 10, y - 2, rw, 20, 0xFF202845);
            ctx.drawItem(new ItemStack(c.icon()), px + 13, y - 1);
            text(ctx, this.textRenderer.trimToWidth(c.title(), rw - 28), px + 33, y + 4, sel ? ACCENT : TEXT);
            catRects.add(new int[]{px + 10, y - 2, rw, 20, i});
            y += 22;
        }
    }

    private void drawGrid(DrawContext ctx, int mx, int my, Categories.Category cat) {
        text(ctx, cat.title(), cx + 8, py + 14, TEXT);
        ctx.fill(cx + 8, py + 32, cx + cw - 2, py + 33, 0x33FFFFFF);

        List<PackIndex.Pack> list = entries(cat);
        boolean withStd = query.isEmpty();
        int n = list.size() + (withStd ? 1 : 0);
        int usable = cw - 16 - 6;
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
            int x = cx + 8 + col * (CARD_W + GAP);
            int y = gy0 - scroll + row * (CARD_H + GAP);

            PackIndex.Pack pack = (withStd && i == 0) ? null : list.get(i - (withStd ? 1 : 0));
            String key = pack == null ? null : pack.key;
            boolean hov = in(mx, my, x, y, CARD_W, CARD_H) && in(mx, my, gx0, gy0, gx1 - gx0, gy1 - gy0);
            boolean sel = Objects.equals(selKey, key);
            if (hov) {
                hasHover = true;
                hoverKey = key;
            }

            round(ctx, x, y, CARD_W, CARD_H, hov ? CARD_HOVER : CARD);
            if (sel) ctx.drawBorder(x, y, CARD_W, CARD_H, ACCENT);

            if (pack == null) {
                centered(ctx, "Без изменений", x + CARD_W / 2, y + 30, MUTED);
            } else {
                drawPreview(ctx, cat.id(), pack, x + 4, y + 4, CARD_W - 8, 62);
            }
            String name = pack == null ? "Стандарт" : pack.name;
            centered(ctx, this.textRenderer.trimToWidth(name, CARD_W - 10), x + CARD_W / 2, y + 72, sel ? ACCENT : TEXT);
            if (pack != null && pack.builtin) centered(ctx, "встроенный", x + CARD_W / 2, y + 84, MUTED);
            if (sel) {
                round(ctx, x + CARD_W - 17, y + 5, 12, 12, ACCENT);
                text(ctx, "✓", x + CARD_W - 14, y + 7, 0xFF0B1220);
            }
        }
        ctx.disableScissor();

        if (n == 1 && withStd) {
            centered(ctx, "Положи ресурспаки в папку resourcepacks", cx + cw / 2, gy0 + CARD_H + 14, MUTED);
        }

        if (scrollMax > 0) {
            int trackH = gy1 - gy0;
            int barH = Math.max(16, trackH * trackH / (trackH + scrollMax));
            int barY = gy0 + (trackH - barH) * scroll / scrollMax;
            ctx.fill(gx1 - 3, gy0, gx1 - 1, gy1, 0x33FFFFFF);
            ctx.fill(gx1 - 3, barY, gx1 - 1, barY + barH, ACCENT);
        }
    }

    private void drawRight(DrawContext ctx, int mx, int my, Categories.Category cat) {
        int rx = px + pw - rightW;
        round(ctx, rx, py + 6, rightW - 6, ph - 12, PANEL);
        text(ctx, "Просмотр", rx + 10, py + 14, TEXT);

        closeX = px + pw - 20;
        closeY = py + 14;
        boolean closeHov = in(mx, my, closeX - 3, closeY - 3, 12, 12);
        text(ctx, "✕", closeX, closeY, closeHov ? ACCENT : MUTED);

        String selKey = Mixer.selection.get(cat.id());
        String shownKey = hasHover ? hoverKey : selKey;
        PackIndex.Pack shown = findPack(shownKey);

        int boxW = rightW - 22;
        int pvH = Math.max(50, Math.min(100, ph - 170));
        round(ctx, rx + 8, py + 32, boxW, pvH + 8, CARD);
        if (shown == null) {
            centered(ctx, "Без изменений", rx + 8 + boxW / 2, py + 32 + 4 + pvH / 2 - 4, MUTED);
        } else {
            drawPreview(ctx, cat.id(), shown, rx + 12, py + 36, boxW - 8, pvH);
        }

        int y = py + 32 + pvH + 18;
        String shownName = shown == null ? "Стандарт" : shown.name;
        centered(ctx, this.textRenderer.trimToWidth(shownName, boxW), rx + 8 + boxW / 2, y, TEXT);
        y += 14;
        ctx.fill(rx + 8, y, rx + 8 + boxW, y + 1, 0x33FFFFFF);
        y += 8;
        text(ctx, "Выбрано", rx + 10, y, MUTED);
        y += 11;
        PackIndex.Pack selPack = findPack(selKey);
        text(ctx, this.textRenderer.trimToWidth(selPack == null ? "Стандарт" : selPack.name, boxW - 4), rx + 10, y, TEXT);
        y += 20;
        text(ctx, "Свои паки клади в", rx + 10, y, MUTED);
        y += 10;
        text(ctx, "папку resourcepacks", rx + 10, y, MUTED);

        doneW = boxW;
        doneH = 18;
        doneX = rx + 8;
        doneY = py + ph - 30;
        boolean doneHov = in(mx, my, doneX, doneY, doneW, doneH);
        round(ctx, doneX, doneY, doneW, doneH, doneHov ? 0xFFA5DCFF : ACCENT);
        centered(ctx, "Готово", doneX + doneW / 2, doneY + 5, 0xFF0B1220);
    }

    // ---------- ввод ----------

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (button == 0) {
            for (int[] r : catRects) {
                if (in(mx, my, r[0], r[1], r[2], r[3])) {
                    catIndex = r[4];
                    scroll = 0;
                    return true;
                }
            }
            if (in(mx, my, doneX, doneY, doneW, doneH) || in(mx, my, closeX - 3, closeY - 3, 12, 12)) {
                this.close();
                return true;
            }
            if (hasHover && in(mx, my, gx0, gy0, gx1 - gx0, gy1 - gy0)) {
                Categories.Category cat = Categories.ALL.get(catIndex);
                String cur = Mixer.selection.get(cat.id());
                if (!Objects.equals(cur, hoverKey)) {
                    if (hoverKey == null) Mixer.selection.remove(cat.id());
                    else Mixer.selection.put(cat.id(), hoverKey);
                    Mixer.save();
                    try {
                        Mixer.apply(this.client);
                        status = "Применено";
                    } catch (Exception ex) {
                        status = "Ошибка: " + ex.getMessage();
                    }
                    statusUntil = System.currentTimeMillis() + 3000;
                }
                return true;
            }
        }
        return super.mouseClicked(mx, my, button);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
        scroll = (int) Math.max(0, Math.min(scrollMax, scroll - verticalAmount * 16));
        return true;
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (keyCode == GLFW.GLFW_KEY_RIGHT_SHIFT && (search == null || !search.isFocused())) {
            this.close();
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }
}
