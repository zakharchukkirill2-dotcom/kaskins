package ru.kaskins;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.item.ItemStack;
import net.minecraft.text.Text;
import net.minecraft.util.Util;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/** Главное окно: слева разделы, посередине карточки скинов, справа просмотр. */
public class SkinsScreen extends BaseScreen {
    private static final int CARD_H = 92;
    private static final int GAP = 8;
    private static final int CX0 = 194;
    private static final int CX1 = 588;

    private int entryIndex = 0;
    private int tab = 0;
    private int scrollRow = 0;
    private int maxScrollRow = 0;
    private String query = "";
    private boolean searchFocus = false;
    private List<PackIndex.Pack> packs = new ArrayList<>();

    private boolean hasHover = false;
    private String hoverKey = null;
    private String status = "";
    private long statusUntil = 0;

    private final List<int[]> entryRects = new ArrayList<>();
    private final List<int[]> tabRects = new ArrayList<>();
    private final int[][] dotRects = new int[ACCENTS.length][];
    private int[] rSearch = new int[4], rStudio = new int[4], rFolder = new int[4], rDone = new int[4],
            rReset = new int[4], rClose = new int[4], rGrid = new int[4];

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

    public void toast(String msg) {
        status = msg;
        statusUntil = System.currentTimeMillis() + 3000;
    }

    public void refreshPacks() {
        if (this.client != null) packs = PackIndex.get(this.client);
    }

    // ---------- данные ----------

    private Categories.Entry entry() {
        return Categories.ENTRIES.get(entryIndex);
    }

    private Categories.Category cat() {
        List<Categories.Category> cs = entry().cats();
        return cs.get(Math.max(0, Math.min(tab, cs.size() - 1)));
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
            if (!query.isEmpty() && !p.name.toLowerCase().contains(query.toLowerCase())) continue;
            out.add(p);
        }
        return out;
    }

    // ---------- превью ----------

    private void drawPack(DrawContext c, PackIndex.Pack pack, String catId, int x, int y, int w, int h) {
        if (pack == null) {
            centerAt(c, "Без изменений", x + w / 2, y + h / 2, MUTED);
            return;
        }
        if (pack.builtin) {
            PackIndex.Preview cp = PackIndex.card(this.client, pack);
            if (cp != null) {
                int dw = w;
                int dh = w * cp.h() / cp.w();
                if (dh > h) {
                    dh = h;
                    dw = h * cp.w() / cp.h();
                }
                c.drawTexture(RenderLayer::getGuiTextured, cp.id(), x + (w - dw) / 2, y + (h - dh) / 2, 0f, 0f, dw, dh, cp.w(), cp.h(), cp.w(), cp.h());
                return;
            }
        }
        drawIcons(c, pack, catId, x, y, w, h);
    }

    private void drawIcons(DrawContext c, PackIndex.Pack pack, String catId, int x, int y, int w, int h) {
        List<PackIndex.Preview> list = pack.previews.get(catId);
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
                size = Math.max(16, Math.min(size, 44));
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

    // ---------- отрисовка ----------

    @Override
    public void render(DrawContext ctx, int mx, int my, float delta) {
        beginCanvas(ctx, mx, my);
        int acc = accent();
        Categories.Category cat = cat();

        drawSidebar(ctx, acc);
        panel(ctx, 178, 0, 622, VH, 10, PANEL);
        ctx.fill(598, 16, 599, VH - 16, DIVIDER);
        drawCenter(ctx, acc, cat);
        drawRight(ctx, acc, cat);

        if (System.currentTimeMillis() < statusUntil && !status.isEmpty()) {
            int sw = tw(status) + 28;
            int sx = (CX0 + CX1) / 2 - sw / 2;
            rr(ctx, sx, VH - 52, sw, 24, 8, soft(acc, 0xF0));
            centerBold(ctx, status, (CX0 + CX1) / 2, VH - 40, 0xFF0B0C12);
        }
        endCanvas(ctx);
    }

    private void drawSidebar(DrawContext ctx, int acc) {
        panel(ctx, 0, 0, 168, VH, 10, PANEL);
        drawStar(ctx, 26, 26, acc);
        boldAt(ctx, "KaSkins", 44, 26, TEXT);

        entryRects.clear();
        MatrixStack m = ctx.getMatrices();
        int y = 48;
        String lastSection = "";
        for (int i = 0; i < Categories.ENTRIES.size(); i++) {
            Categories.Entry en = Categories.ENTRIES.get(i);
            if (!en.section().equals(lastSection)) {
                lastSection = en.section();
                y += 4;
                textAt(ctx, lastSection, 18, y + 7, MUTED);
                y += 14;
            }
            boolean sel = i == entryIndex;
            int[] r = rect(8, y, 152, 19);
            if (sel) rr(ctx, r[0], r[1], r[2], r[3], 6, soft(acc, 0x3C));
            else if (in(vmx, vmy, r)) rr(ctx, r[0], r[1], r[2], r[3], 6, 0x14FFFFFF);

            m.push();
            m.translate(15, y + 3, 0);
            m.scale(0.8f, 0.8f, 1f);
            ctx.drawItem(new ItemStack(en.icon()), 0, 0);
            m.pop();
            textAt(ctx, fit(en.title(), 112), 36, y + 10, sel ? TEXT : SUBTLE);
            entryRects.add(new int[]{r[0], r[1], r[2], r[3], i});
            y += 19;
        }

        rFolder = rect(8, VH - 70, 152, 24);
        button(ctx, rFolder, "Папка паков", false, acc);

        ctx.fill(14, VH - 40, 154, VH - 39, DIVIDER);
        int cur = 0;
        try {
            cur = Integer.parseInt(Mixer.selection.getOrDefault("_accent", "0"));
        } catch (Exception ignored) {
        }
        int dy = VH - 28;
        for (int i = 0; i < ACCENTS.length; i++) {
            int dx = 18 + i * 22;
            dotRects[i] = rect(dx - 3, dy - 3, 18, 18);
            if (i == cur) {
                rr(ctx, dx - 3, dy - 3, 18, 18, 9, 0xCCFFFFFF);
                rr(ctx, dx - 2, dy - 2, 16, 16, 8, PANEL_SOLID);
            }
            rr(ctx, dx, dy, 12, 12, 6, ACCENTS[i]);
        }
    }

    private void drawCenter(DrawContext ctx, int acc, Categories.Category cat) {
        boldAt(ctx, entry().title(), CX0, 26, TEXT);

        int sw = 124;
        rSearch = rect(CX1 - sw, 15, sw, 22);
        rr(ctx, rSearch[0], rSearch[1], rSearch[2], rSearch[3], 8, FIELD);
        if (searchFocus) ring(ctx, rSearch[0], rSearch[1], rSearch[2], rSearch[3], 8, soft(acc, 0xCC));
        int ix = rSearch[0] + 8, iy = rSearch[1] + 6;
        rr(ctx, ix, iy, 9, 9, 4, MUTED);
        rr(ctx, ix + 1, iy + 1, 7, 7, 3, FIELD);
        for (int i = 0; i < 3; i++) ctx.fill(ix + 7 + i, iy + 7 + i, ix + 8 + i, iy + 8 + i, MUTED);
        String shown = query.isEmpty() ? "Поиск скинов" : fit(query, sw - 36);
        textAt(ctx, shown, rSearch[0] + 24, rSearch[1] + 11, query.isEmpty() ? MUTED : TEXT);
        if (searchFocus && (System.currentTimeMillis() / 500) % 2 == 0) {
            int cxp = rSearch[0] + 24 + (query.isEmpty() ? 0 : tw(fit(query, sw - 36)));
            ctx.fill(cxp, rSearch[1] + 6, cxp + 1, rSearch[1] + 16, TEXT);
        }

        boolean studio = cat.studio().length > 0;
        if (studio) {
            rStudio = rect(rSearch[0] - 8 - 84, 15, 84, 22);
            button(ctx, rStudio, "Студия", false, acc);
        } else {
            rStudio = new int[]{-100, -100, 0, 0};
        }

        ctx.fill(CX0, 48, CX1, 49, DIVIDER);

        tabRects.clear();
        int gy0 = 62;
        if (entry().tabbed()) {
            int x = CX0;
            for (int i = 0; i < entry().cats().size(); i++) {
                String lab = entry().cats().get(i).tab();
                int w = twb(lab) + 28;
                int[] r = rect(x, 58, w, 22);
                boolean on = i == tab;
                rr(ctx, r[0], r[1], r[2], r[3], 8, on ? soft(acc, 0x3C) : (in(vmx, vmy, r) ? INNER_HOVER : INNER));
                centerBold(ctx, lab, x + w / 2, 69, on ? acc : MUTED);
                tabRects.add(new int[]{r[0], r[1], r[2], r[3], i});
                x += w + 6;
            }
            gy0 = 92;
        }
        drawGrid(ctx, acc, cat, gy0);
    }

    private void drawGrid(DrawContext ctx, int acc, Categories.Category cat, int gy0) {
        int gy1 = VH - 16;
        rGrid = rect(CX0, gy0, CX1 - CX0, gy1 - gy0);

        List<PackIndex.Pack> list = entries(cat);
        boolean withStd = query.isEmpty();
        int n = list.size() + (withStd ? 1 : 0);
        int cols = 4;
        final int CARD_W = ((CX1 - CX0) - (cols - 1) * GAP) / cols;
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
            int x = CX0 + col * (CARD_W + GAP);
            int y = gy0 + (row - scrollRow) * (CARD_H + GAP);

            PackIndex.Pack pack = (withStd && i == 0) ? null : list.get(i - (withStd ? 1 : 0));
            String key = pack == null ? null : pack.key;
            boolean hov = in(vmx, vmy, x, y, CARD_W, CARD_H);
            boolean sel = Objects.equals(selKey, key);
            if (hov) {
                hasHover = true;
                hoverKey = key;
            }

            rr(ctx, x, y, CARD_W, CARD_H, 9, hov ? INNER_HOVER : INNER);
            ring(ctx, x, y, CARD_W, CARD_H, 9, sel ? acc : 0x12FFFFFF);
            if (sel) ring(ctx, x + 1, y + 1, CARD_W - 2, CARD_H - 2, 8, acc);

            drawPack(ctx, pack, cat.id(), x + 8, y + 8, CARD_W - 16, 54);
            String name = pack == null ? "Стандарт" : pack.name;
            centerBold(ctx, fit(name, CARD_W - 12), x + CARD_W / 2, y + CARD_H - 16, sel ? acc : TEXT);
            if (sel) {
                rr(ctx, x + CARD_W - 20, y + 6, 14, 14, 7, acc);
                drawCheck(ctx, x + CARD_W - 18, y + 8, 0xFF0B0C12);
            }
        }

        if (n == 1 && withStd) {
            centerAt(ctx, "Скинов для этого раздела пока нет", (CX0 + CX1) / 2, gy0 + CARD_H + 30, MUTED);
        }

        if (maxScrollRow > 0) {
            int trackH = gy1 - gy0;
            int thumbH = Math.max(24, trackH * visibleRows / rows);
            int thumbY = gy0 + (trackH - thumbH) * scrollRow / maxScrollRow;
            rr(ctx, CX1 + 5, gy0, 3, trackH, 1, 0xFF1E2030);
            rr(ctx, CX1 + 5, thumbY, 3, thumbH, 1, acc);
        }
    }

    private void drawRight(DrawContext ctx, int acc, Categories.Category cat) {
        int rx = 608, rw = 176;
        boldAt(ctx, "Просмотр", rx, 26, TEXT);

        rClose = rect(rx + rw - 20, 16, 20, 20);
        boolean closeHov = in(vmx, vmy, rClose);
        if (closeHov) rr(ctx, rClose[0], rClose[1], 20, 20, 6, 0x1AFFFFFF);
        drawCross(ctx, rClose[0] + 6, rClose[1] + 6, 8, closeHov ? TEXT : MUTED);

        String selKey = Mixer.selection.get(cat.id());
        String shownKey = hasHover ? hoverKey : selKey;
        PackIndex.Pack shown = findPack(shownKey);

        int pvH = 128;
        rr(ctx, rx, 48, rw, pvH, 9, FIELD);
        for (int dx = 10; dx < rw - 4; dx += 10) {
            for (int dy = 10; dy < pvH - 4; dy += 10) ctx.fill(rx + dx, 48 + dy, rx + dx + 1, 48 + dy + 1, 0x18FFFFFF);
        }
        drawPack(ctx, shown, cat.id(), rx + 8, 56, rw - 16, pvH - 16);

        String title = entry().tabbed() ? entry().title() + " · " + cat.tab() : entry().title();
        centerBold(ctx, fit(shown == null ? "Стандарт" : shown.name, rw), rx + rw / 2, 48 + pvH + 20, TEXT);
        centerAt(ctx, fit(title, rw), rx + rw / 2, 48 + pvH + 37, MUTED);
        ctx.fill(rx, 48 + pvH + 52, rx + rw, 48 + pvH + 53, DIVIDER);
        textAt(ctx, "Выбрано", rx, 48 + pvH + 70, MUTED);
        PackIndex.Pack selPack = findPack(selKey);
        boldAt(ctx, fit(selPack == null ? "Стандарт" : selPack.name, rw), rx, 48 + pvH + 87, TEXT);

        rReset = rect(rx, VH - 16 - 26 - 8 - 28, rw, 28);
        button(ctx, rReset, "Сбросить", false, acc);
        rDone = rect(rx, VH - 16 - 28, rw, 28);
        button(ctx, rDone, "Готово", true, acc);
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
            toast("Применено");
        } catch (Exception ex) {
            toast("Ошибка: " + ex.getMessage());
        }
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
            for (int[] r : entryRects) {
                if (in(x, y, r[0], r[1], r[2], r[3])) {
                    entryIndex = r[4];
                    tab = 0;
                    scrollRow = 0;
                    return true;
                }
            }
            for (int[] r : tabRects) {
                if (in(x, y, r[0], r[1], r[2], r[3])) {
                    tab = r[4];
                    scrollRow = 0;
                    return true;
                }
            }
            searchFocus = in(x, y, rSearch);
            if (searchFocus) return true;

            if (in(x, y, rStudio) && cat().studio().length > 0) {
                this.client.setScreen(new StudioScreen(this, cat()));
                return true;
            }
            if (in(x, y, rFolder)) {
                try {
                    Util.getOperatingSystem().open(this.client.getResourcePackDir().toFile());
                } catch (Exception ex) {
                    toast("Не удалось открыть папку");
                }
                return true;
            }
            if (in(x, y, rDone) || in(x, y, rClose)) {
                this.close();
                return true;
            }
            if (in(x, y, rReset)) {
                choose(cat(), null);
                return true;
            }
            if (hasHover && in(x, y, rGrid)) {
                choose(cat(), hoverKey);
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
