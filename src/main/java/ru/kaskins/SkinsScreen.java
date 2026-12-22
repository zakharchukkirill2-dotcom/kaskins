package ru.kaskins;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/** Окно выбора скинов: слева разделы, посередине карточки, справа просмотр. */
public class SkinsScreen extends Screen {
    private static final int ACCENT = 0xFF7CCBFF;
    private static final int BG = 0xF2101522;
    private static final int PANEL = 0xFF161B2D;
    private static final int CARD = 0xFF1C2238;
    private static final int CARD_HOVER = 0xFF283152;
    private static final int TEXT = 0xFFE8EEFF;
    private static final int MUTED = 0xFF8D97B5;

    private static final int PREVIEW_W = 96;
    private static final int PREVIEW_H = 64;
    private static final int CARD_W = 96;
    private static final int CARD_H = 84;
    private static final int GAP = 8;

    private int catIndex = 0;
    private int scroll = 0;
    private int scrollMax = 0;

    private final List<int[]> catRects = new ArrayList<>();
    private boolean hasHover = false;
    private String hoveredVariant = null;

    private int pw, ph, px, py, sideW, rightW;
    private int gx0, gy0, gx1, gy1;
    private int doneX, doneY, doneW, doneH;
    private int closeX, closeY;

    public SkinsScreen() {
        super(Text.literal("KaSkins"));
    }

    // ---------- вспомогательные функции рисования ----------

    private static void rounded(DrawContext c, int x, int y, int w, int h, int color) {
        c.fill(x + 1, y, x + w - 1, y + h, color);
        c.fill(x, y + 1, x + w, y + h - 1, color);
    }

    private static boolean in(double mx, double my, int x, int y, int w, int h) {
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }

    private void text(DrawContext c, String s, int x, int y, int color) {
        c.drawText(this.textRenderer, s, x, y, color, false);
    }

    private void centered(DrawContext c, String s, int cx, int y, int color) {
        c.drawText(this.textRenderer, s, cx - this.textRenderer.getWidth(s) / 2, y, color, false);
    }

    private void preview(DrawContext c, String packId, int x, int y, int w, int h) {
        Identifier id = Identifier.of(KaSkinsClient.MOD_ID, "textures/gui/preview/" + packId + ".png");
        c.drawTexture(RenderLayer::getGuiTextured, id, x, y, 0f, 0f, w, h, PREVIEW_W, PREVIEW_H, PREVIEW_W, PREVIEW_H);
    }

    // ---------- отрисовка ----------

    @Override
    public void render(DrawContext ctx, int mx, int my, float delta) {
        super.render(ctx, mx, my, delta);

        pw = Math.min(this.width - 16, 580);
        ph = Math.min(this.height - 16, 300);
        px = (this.width - pw) / 2;
        py = (this.height - ph) / 2;
        sideW = Math.min(120, pw / 4);
        rightW = Math.min(132, pw / 4);

        rounded(ctx, px, py, pw, ph, BG);
        ctx.drawBorder(px, py, pw, ph, 0x447CCBFF);

        drawSidebar(ctx, mx, my);

        Skins.Category cat = Skins.CATEGORIES.get(catIndex);
        String active = SkinManager.active(cat);
        drawGrid(ctx, mx, my, cat, active);
        drawRight(ctx, mx, my, cat, active);
    }

    private void drawSidebar(DrawContext ctx, int mx, int my) {
        rounded(ctx, px + 6, py + 6, sideW - 6, ph - 12, PANEL);
        text(ctx, "KaSkins", px + 14, py + 14, ACCENT);

        catRects.clear();
        int y = py + 34;
        String lastSection = "";
        for (int i = 0; i < Skins.CATEGORIES.size(); i++) {
            Skins.Category c = Skins.CATEGORIES.get(i);
            if (!c.section().equals(lastSection)) {
                lastSection = c.section();
                y += 4;
                text(ctx, lastSection, px + 14, y, MUTED);
                y += 13;
            }
            int rw = sideW - 14;
            boolean sel = i == catIndex;
            boolean hov = in(mx, my, px + 10, y - 2, rw, 14);
            if (sel) rounded(ctx, px + 10, y - 2, rw, 14, 0xFF2A3558);
            else if (hov) rounded(ctx, px + 10, y - 2, rw, 14, 0xFF202845);
            text(ctx, this.textRenderer.trimToWidth(c.title(), rw - 10), px + 15, y + 1, sel ? ACCENT : TEXT);
            catRects.add(new int[]{px + 10, y - 2, rw, 14, i});
            y += 16;
        }
    }

    private void drawGrid(DrawContext ctx, int mx, int my, Skins.Category cat, String active) {
        int cx = px + sideW + 6;
        int cw = pw - sideW - rightW - 18;
        text(ctx, cat.title(), cx + 8, py + 14, TEXT);
        ctx.fill(cx + 8, py + 28, cx + cw - 2, py + 29, 0x33FFFFFF);

        gx0 = cx;
        gx1 = cx + cw;
        gy0 = py + 34;
        gy1 = py + ph - 10;

        int cols = Math.max(1, (cw - 8 + GAP) / (CARD_W + GAP));
        int n = Skins.VARIANTS.size() + 1;
        int rows = (n + cols - 1) / cols;
        int contentH = rows * (CARD_H + GAP);
        scrollMax = Math.max(0, contentH - (gy1 - gy0));
        scroll = Math.max(0, Math.min(scroll, scrollMax));

        hasHover = false;
        hoveredVariant = null;

        ctx.enableScissor(gx0, gy0, gx1, gy1);
        for (int i = 0; i < n; i++) {
            int col = i % cols;
            int row = i / cols;
            int x = cx + 8 + col * (CARD_W + GAP);
            int y = gy0 - scroll + row * (CARD_H + GAP);

            String variant = i == 0 ? null : Skins.VARIANTS.get(i - 1).id();
            String title = i == 0 ? "Стандарт" : Skins.VARIANTS.get(i - 1).title();

            boolean hov = in(mx, my, x, y, CARD_W, CARD_H) && in(mx, my, gx0, gy0, gx1 - gx0, gy1 - gy0);
            boolean sel = Objects.equals(active, variant);
            if (hov) {
                hasHover = true;
                hoveredVariant = variant;
            }

            rounded(ctx, x, y, CARD_W, CARD_H, hov ? CARD_HOVER : CARD);
            if (sel) ctx.drawBorder(x, y, CARD_W, CARD_H, ACCENT);

            if (variant == null) {
                centered(ctx, "Без изменений", x + CARD_W / 2, y + 28, MUTED);
            } else {
                preview(ctx, cat.packId(variant), x + 4, y + 4, CARD_W - 8, 58);
            }
            centered(ctx, title, x + CARD_W / 2, y + CARD_H - 15, sel ? ACCENT : TEXT);
            if (sel) text(ctx, "✓", x + CARD_W - 12, y + 6, ACCENT);
        }
        ctx.disableScissor();

        if (scrollMax > 0) {
            int trackH = gy1 - gy0;
            int barH = Math.max(16, trackH * trackH / (trackH + scrollMax));
            int barY = gy0 + (trackH - barH) * scroll / scrollMax;
            ctx.fill(gx1 - 3, gy0, gx1 - 1, gy1, 0x33FFFFFF);
            ctx.fill(gx1 - 3, barY, gx1 - 1, barY + barH, ACCENT);
        }
    }

    private void drawRight(DrawContext ctx, int mx, int my, Skins.Category cat, String active) {
        int rx = px + pw - rightW;
        rounded(ctx, rx, py + 6, rightW - 6, ph - 12, PANEL);
        text(ctx, "Просмотр", rx + 10, py + 14, TEXT);

        closeX = px + pw - 20;
        closeY = py + 14;
        boolean closeHov = in(mx, my, closeX - 3, closeY - 3, 12, 12);
        text(ctx, "✕", closeX, closeY, closeHov ? ACCENT : MUTED);

        String shown = hasHover ? hoveredVariant : active;
        int boxW = rightW - 22;
        int pvW = boxW - 8;
        int pvH = pvW * PREVIEW_H / PREVIEW_W;
        rounded(ctx, rx + 8, py + 32, boxW, pvH + 8, CARD);
        if (shown == null) {
            centered(ctx, "Без изменений", rx + 8 + boxW / 2, py + 32 + 4 + pvH / 2 - 4, MUTED);
        } else {
            preview(ctx, cat.packId(shown), rx + 12, py + 36, pvW, pvH);
        }

        int y = py + 32 + pvH + 18;
        centered(ctx, shown == null ? "Стандарт" : Skins.variantTitle(shown), rx + 8 + boxW / 2, y, TEXT);
        y += 12;
        centered(ctx, cat.title(), rx + 8 + boxW / 2, y, MUTED);
        y += 16;
        ctx.fill(rx + 8, y, rx + 8 + boxW, y + 1, 0x33FFFFFF);
        y += 8;
        text(ctx, "Выбрано", rx + 10, y, MUTED);
        y += 11;
        text(ctx, active == null ? "Стандарт" : Skins.variantTitle(active), rx + 10, y, TEXT);

        doneW = boxW;
        doneH = 18;
        doneX = rx + 8;
        doneY = py + ph - 30;
        boolean doneHov = in(mx, my, doneX, doneY, doneW, doneH);
        rounded(ctx, doneX, doneY, doneW, doneH, doneHov ? 0xFFA5DCFF : ACCENT);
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
                Skins.Category cat = Skins.CATEGORIES.get(catIndex);
                if (!Objects.equals(SkinManager.active(cat), hoveredVariant)) {
                    SkinManager.apply(cat, hoveredVariant);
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
        if (keyCode == GLFW.GLFW_KEY_RIGHT_SHIFT) {
            this.close();
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }
}
