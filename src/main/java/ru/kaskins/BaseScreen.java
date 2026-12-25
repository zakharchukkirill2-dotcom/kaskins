package ru.kaskins;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.text.Style;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;

/** Общая основа окон мода: фиксированный холст 800x520, масштабируется под экран, и набор функций рисования. */
public abstract class BaseScreen extends Screen {
    protected static final Identifier FONT = Identifier.of(KaSkinsClient.MOD_ID, "ui");
    protected static final Identifier FONT_BOLD = Identifier.of(KaSkinsClient.MOD_ID, "ui_bold");

    protected static final int VW = 800;
    protected static final int VH = 520;

    protected static final int[] ACCENTS = {0xFFA78BFA, 0xFFFF6B6B, 0xFF5AA9FF, 0xFF4ADE9C, 0xFFFF7EC8, 0xFFFFB86B};

    protected static final int PANEL = 0xEA12131C;
    protected static final int PANEL_SOLID = 0xFF12131C;
    protected static final int PANEL_BORDER = 0x40FFFFFF;
    protected static final int INNER = 0xFF1B1D2A;
    protected static final int INNER_HOVER = 0xFF262939;
    protected static final int FIELD = 0xFF0E0F16;
    protected static final int TEXT = 0xFFEDEBFA;
    protected static final int SUBTLE = 0xFFC9C7DA;
    protected static final int MUTED = 0xFF8A889F;
    protected static final int DIVIDER = 0x26FFFFFF;

    protected float s = 1f;
    protected int ox = 0;
    protected int oy = 0;
    protected double vmx = -1;
    protected double vmy = -1;

    protected BaseScreen(Text title) {
        super(title);
    }

    // ---------- холст ----------

    protected void computeScale() {
        s = Math.min((this.width - 16f) / VW, (this.height - 16f) / VH);
        s = Math.max(0.3f, Math.min(s, 1.6f));
        ox = Math.round((this.width - VW * s) / 2f);
        oy = Math.round((this.height - VH * s) / 2f);
    }

    protected double vx(double mx) {
        return (mx - ox) / s;
    }

    protected double vy(double my) {
        return (my - oy) / s;
    }

    protected void beginCanvas(DrawContext ctx, int mx, int my) {
        ctx.fill(0, 0, this.width, this.height, 0x40000000);
        computeScale();
        vmx = vx(mx);
        vmy = vy(my);
        MatrixStack m = ctx.getMatrices();
        m.push();
        m.translate(ox, oy, 0);
        m.scale(s, s, 1f);
    }

    protected void endCanvas(DrawContext ctx) {
        ctx.getMatrices().pop();
    }

    // ---------- цвета ----------

    protected int accent() {
        try {
            int i = Integer.parseInt(Mixer.selection.getOrDefault("_accent", "0"));
            return ACCENTS[Math.max(0, Math.min(ACCENTS.length - 1, i))];
        } catch (Exception e) {
            return ACCENTS[0];
        }
    }

    protected static int soft(int argb, int alpha) {
        return (argb & 0x00FFFFFF) | (alpha << 24);
    }

    // ---------- текст ----------

    protected Text t(String str) {
        return Text.literal(str).setStyle(Style.EMPTY.withFont(FONT));
    }

    protected Text tb(String str) {
        return Text.literal(str).setStyle(Style.EMPTY.withFont(FONT_BOLD));
    }

    protected int tw(String str) {
        return this.textRenderer.getWidth(t(str));
    }

    protected int twb(String str) {
        return this.textRenderer.getWidth(tb(str));
    }

    /** Текст, вертикально отцентрованный относительно линии cy. */
    protected void textAt(DrawContext c, String str, int x, int cy, int color) {
        c.drawText(this.textRenderer, t(str), x, cy - 4, color, false);
    }

    protected void boldAt(DrawContext c, String str, int x, int cy, int color) {
        c.drawText(this.textRenderer, tb(str), x, cy - 4, color, false);
    }

    protected void centerAt(DrawContext c, String str, int cx, int cy, int color) {
        textAt(c, str, cx - tw(str) / 2, cy, color);
    }

    protected void centerBold(DrawContext c, String str, int cx, int cy, int color) {
        boldAt(c, str, cx - twb(str) / 2, cy, color);
    }

    protected String fit(String str, int maxW) {
        if (tw(str) <= maxW) return str;
        while (str.length() > 1 && tw(str + "…") > maxW) str = str.substring(0, str.length() - 1);
        return str + "…";
    }

    // ---------- фигуры ----------

    private static int inset(int i, int r) {
        if (i >= r) return 0;
        double dy = r - i - 0.5;
        return (int) Math.ceil(r - Math.sqrt(r * r - dy * dy));
    }

    protected static void rr(DrawContext c, int x, int y, int w, int h, int r, int color) {
        r = Math.max(0, Math.min(r, Math.min(w, h) / 2));
        for (int i = 0; i < r; i++) {
            int in = inset(i, r);
            c.fill(x + in, y + i, x + w - in, y + i + 1, color);
            c.fill(x + in, y + h - i - 1, x + w - in, y + h - i, color);
        }
        c.fill(x, y + r, x + w, y + h - r, color);
    }

    /** Скруглённая рамка толщиной 1 пиксель. */
    protected static void ring(DrawContext c, int x, int y, int w, int h, int r, int color) {
        r = Math.max(1, Math.min(r, Math.min(w, h) / 2));
        int r2 = Math.max(0, r - 1);
        int ih = h - 2;
        for (int row = 0; row < h; row++) {
            int io = row < r ? inset(row, r) : (row >= h - r ? inset(h - 1 - row, r) : 0);
            int oL = x + io;
            int oR = x + w - io;
            if (row == 0 || row == h - 1) {
                c.fill(oL, y + row, oR, y + row + 1, color);
                continue;
            }
            int irow = row - 1;
            int ii = irow < r2 ? inset(irow, r2) : (irow >= ih - r2 ? inset(ih - 1 - irow, r2) : 0);
            int iL = x + 1 + ii;
            int iR = x + w - 1 - ii;
            c.fill(oL, y + row, Math.max(oL + 1, iL), y + row + 1, color);
            c.fill(Math.min(oR - 1, iR), y + row, oR, y + row + 1, color);
        }
    }

    protected static void panel(DrawContext c, int x, int y, int w, int h, int r, int fill) {
        rr(c, x, y, w, h, r, fill);
        ring(c, x, y, w, h, r, PANEL_BORDER);
    }

    protected static boolean in(double mx, double my, int[] r) {
        return mx >= r[0] && mx < r[0] + r[2] && my >= r[1] && my < r[1] + r[3];
    }

    protected static boolean in(double mx, double my, int x, int y, int w, int h) {
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }

    protected static int[] rect(int x, int y, int w, int h) {
        return new int[]{x, y, w, h};
    }

    protected void drawCheck(DrawContext c, int x, int y, int color) {
        for (int i = 0; i < 3; i++) c.fill(x + i, y + 3 + i, x + i + 1, y + 4 + i, color);
        for (int i = 0; i < 5; i++) c.fill(x + 2 + i, y + 5 - i, x + 3 + i, y + 6 - i, color);
    }

    protected void drawCross(DrawContext c, int x, int y, int size, int color) {
        for (int i = 0; i < size; i++) {
            c.fill(x + i, y + i, x + i + 1, y + i + 1, color);
            c.fill(x + size - 1 - i, y + i, x + size - i, y + i + 1, color);
        }
    }

    protected void drawStar(DrawContext c, int cx, int cy, int color) {
        c.fill(cx - 1, cy - 6, cx + 1, cy + 6, color);
        c.fill(cx - 6, cy - 1, cx + 6, cy + 1, color);
        c.fill(cx - 3, cy - 3, cx + 3, cy + 3, color);
    }

    /** Кнопка-прямоугольник с текстом по центру. */
    protected void button(DrawContext c, int[] r, String label, boolean primary, int acc) {
        boolean hov = in(vmx, vmy, r);
        int bg = primary ? (hov ? soft(acc, 0xE6) : acc) : (hov ? INNER_HOVER : INNER);
        rr(c, r[0], r[1], r[2], r[3], 8, bg);
        centerBold(c, label, r[0] + r[2] / 2, r[1] + r[3] / 2, primary ? 0xFF0B0C12 : TEXT);
    }
}
