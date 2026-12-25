package ru.kaskins;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.resource.Resource;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import org.lwjgl.glfw.GLFW;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/** «Студия»: пиксельный редактор. Берёт текущую текстуру предмета, даёт перерисовать и сохраняет как свой скин. */
public class StudioScreen extends BaseScreen {
    private static final int[] PALETTE = {
            0xFF000000, 0xFF3B3B4F, 0xFF6B6B80, 0xFFA5A5B8, 0xFFFFFFFF, 0xFFE63946, 0xFFFF7A00, 0xFFFFD60A,
            0xFF8CE99A, 0xFF2EC27E, 0xFF06D6A0, 0xFF00B4D8, 0xFF4895EF, 0xFF3A0CA3, 0xFF7209B7, 0xFFF72585,
            0xFF7F1D1D, 0xFFB45309, 0xFFCA8A04, 0xFF166534, 0xFF115E59, 0xFF1E3A8A, 0xFF4C1D95, 0xFF831843,
            0xFFFFC8DD, 0xFFFFD6A5, 0xFFFDFFB6, 0xFFCAFFBF, 0xFF9BF6FF, 0xFFA0C4FF, 0xFFBDB2FF, 0xFFFFADAD
    };
    private static final String[] TOOLS = {"Карандаш", "Ластик", "Заливка", "Пипетка"};

    // область холста
    private static final int AX = 208, AY = 60, AW = 360, AH = 380;
    private static final int RX = 584;

    private final SkinsScreen parent;
    private final Categories.Category cat;
    private final String[] targets;

    private int ti = 0;
    private int tool = 0;
    private int color = 0xFF4895EF;
    private boolean painting = false;
    private int slider = -1;
    private int lastX = -1, lastY = -1;

    private final Map<Integer, int[]> work = new HashMap<>();
    private final Map<Integer, int[]> dims = new HashMap<>();
    private final Map<Integer, ArrayDeque<int[]>> undo = new HashMap<>();
    private final Set<Integer> edited = new HashSet<>();

    private final List<int[]> listRects = new ArrayList<>();
    private final List<int[]> toolRects = new ArrayList<>();
    private final List<int[]> swatchRects = new ArrayList<>();
    private final int[][] sliderRects = new int[3][];
    private int[] rUndo = new int[4], rClear = new int[4], rSave = new int[4], rBack = new int[4], rClose = new int[4];
    private int canvasX, canvasY, cs = 8;

    private String status = "";
    private long statusUntil = 0;

    public StudioScreen(SkinsScreen parent, Categories.Category cat) {
        super(Text.literal("Студия"));
        this.parent = parent;
        this.cat = cat;
        this.targets = cat.studio();
    }

    @Override
    protected void init() {
        ensure(ti);
    }

    // ---------- данные ----------

    private void ensure(int idx) {
        if (work.containsKey(idx)) return;
        int w = 16, h = 16;
        int[] data = null;
        try {
            Identifier id = Identifier.of("minecraft", "textures/" + targets[idx] + ".png");
            Optional<Resource> r = this.client.getResourceManager().getResource(id);
            if (r.isPresent()) {
                try (InputStream in = r.get().getInputStream()) {
                    BufferedImage bi = ImageIO.read(in);
                    if (bi != null) {
                        w = bi.getWidth();
                        h = bi.getHeight();
                        data = new int[w * h];
                        bi.getRGB(0, 0, w, h, data, 0, w);
                    }
                }
            }
        } catch (Exception ignored) {
        }
        if (data == null) data = new int[w * h];
        work.put(idx, data);
        dims.put(idx, new int[]{w, h});
    }

    private int[] pix() {
        return work.get(ti);
    }

    private int iw() {
        return dims.get(ti)[0];
    }

    private int ih() {
        return dims.get(ti)[1];
    }

    private void pushUndo() {
        ArrayDeque<int[]> st = undo.computeIfAbsent(ti, k -> new ArrayDeque<>());
        st.push(pix().clone());
        while (st.size() > 30) st.removeLast();
        edited.add(ti);
    }

    private void doUndo() {
        ArrayDeque<int[]> st = undo.get(ti);
        if (st != null && !st.isEmpty()) work.put(ti, st.pop());
    }

    private String entryTitle() {
        for (Categories.Entry en : Categories.ENTRIES) {
            for (Categories.Category c : en.cats()) {
                if (c.id().equals(cat.id())) return c.tab().isEmpty() ? en.title() : en.title() + " · " + c.tab();
            }
        }
        return cat.id();
    }

    private String label(String t) {
        String n = t.substring(t.lastIndexOf('/') + 1).replace('_', ' ');
        return n;
    }

    private void toast(String msg) {
        status = msg;
        statusUntil = System.currentTimeMillis() + 3000;
    }

    // ---------- рисование ----------

    @Override
    public void render(DrawContext ctx, int mx, int my, float delta) {
        beginCanvas(ctx, mx, my);
        int acc = accent();
        panel(ctx, 0, 0, VW, VH, 10, PANEL);
        boldAt(ctx, "Студия · " + entryTitle(), 24, 28, TEXT);
        textAt(ctx, "Рисуй текстуру и сохраняй как свой скин", 24, 46, MUTED);

        rClose = rect(VW - 38, 16, 22, 22);
        boolean closeHov = in(vmx, vmy, rClose);
        if (closeHov) rr(ctx, rClose[0], rClose[1], 22, 22, 6, 0x1AFFFFFF);
        drawCross(ctx, rClose[0] + 7, rClose[1] + 7, 8, closeHov ? TEXT : MUTED);

        drawList(ctx, acc);
        drawCanvas(ctx, acc);
        drawTools(ctx, acc);

        if (System.currentTimeMillis() < statusUntil && !status.isEmpty()) {
            int sw = tw(status) + 28;
            rr(ctx, AX + AW / 2 - sw / 2, VH - 44, sw, 24, 8, soft(acc, 0xF0));
            centerBold(ctx, status, AX + AW / 2, VH - 32, 0xFF0B0C12);
        }
        endCanvas(ctx);
    }

    private void drawList(DrawContext ctx, int acc) {
        rr(ctx, 16, 60, 176, 440, 9, INNER);
        listRects.clear();
        for (int i = 0; i < targets.length && i < 17; i++) {
            int[] r = rect(22, 66 + i * 25, 164, 23);
            boolean sel = i == ti;
            if (sel) rr(ctx, r[0], r[1], r[2], r[3], 6, soft(acc, 0x3C));
            else if (in(vmx, vmy, r)) rr(ctx, r[0], r[1], r[2], r[3], 6, 0x14FFFFFF);
            textAt(ctx, fit(label(targets[i]), 130), 32, r[1] + 12, sel ? TEXT : SUBTLE);
            if (edited.contains(i)) rr(ctx, 168, r[1] + 8, 8, 8, 4, acc);
            listRects.add(new int[]{r[0], r[1], r[2], r[3], i});
        }
    }

    private void drawCanvas(DrawContext ctx, int acc) {
        rr(ctx, AX - 8, AY - 8, AW + 16, AH + 16, 9, FIELD);
        int w = iw(), h = ih();
        cs = Math.max(1, Math.min(AW / w, AH / h));
        canvasX = AX + (AW - cs * w) / 2;
        canvasY = AY + (AH - cs * h) / 2;
        int[] data = pix();
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                int px = canvasX + x * cs, py = canvasY + y * cs;
                ctx.fill(px, py, px + cs, py + cs, ((x + y) & 1) == 0 ? 0xFF2A2C3C : 0xFF222432);
                int c = data[y * w + x];
                if ((c >>> 24) != 0) ctx.fill(px, py, px + cs, py + cs, c);
            }
        }
        int hx = (int) Math.floor((vmx - canvasX) / cs);
        int hy = (int) Math.floor((vmy - canvasY) / cs);
        if (hx >= 0 && hy >= 0 && hx < w && hy < h) {
            ring(ctx, canvasX + hx * cs, canvasY + hy * cs, cs, cs, 1, 0xFFFFFFFF);
        }
        textAt(ctx, w + " × " + h, AX + 4, AY + AH + 22, MUTED);
    }

    private void drawTools(DrawContext ctx, int acc) {
        textAt(ctx, "Инструменты", RX, 70, MUTED);
        toolRects.clear();
        for (int i = 0; i < TOOLS.length; i++) {
            int[] r = rect(RX + (i % 2) * 104, 82 + (i / 2) * 30, 96, 24);
            boolean on = i == tool;
            rr(ctx, r[0], r[1], r[2], r[3], 7, on ? soft(acc, 0x4A) : (in(vmx, vmy, r) ? INNER_HOVER : INNER));
            centerBold(ctx, TOOLS[i], r[0] + 48, r[1] + 12, on ? acc : TEXT);
            toolRects.add(new int[]{r[0], r[1], r[2], r[3], i});
        }
        rUndo = rect(RX, 146, 96, 24);
        button(ctx, rUndo, "Отмена", false, acc);
        rClear = rect(RX + 104, 146, 96, 24);
        button(ctx, rClear, "Очистить", false, acc);

        textAt(ctx, "Цвет", RX, 190, MUTED);
        rr(ctx, RX, 200, 200, 24, 7, color);
        ring(ctx, RX, 200, 200, 24, 7, 0x55FFFFFF);
        String hex = String.format("#%06X", color & 0xFFFFFF);
        boolean light = ((color >> 16 & 255) * 3 + (color >> 8 & 255) * 5 + (color & 255)) > 1100;
        centerBold(ctx, hex, RX + 100, 212, light ? 0xFF0B0C12 : 0xFFFFFFFF);

        String[] names = {"R", "G", "B"};
        int[] shifts = {16, 8, 0};
        for (int i = 0; i < 3; i++) {
            int y = 238 + i * 20;
            textAt(ctx, names[i], RX, y + 6, MUTED);
            sliderRects[i] = rect(RX + 18, y, 182, 12);
            rr(ctx, RX + 18, y, 182, 12, 6, FIELD);
            int v = color >> shifts[i] & 255;
            int fillW = Math.max(6, 182 * v / 255);
            int tint = 0xFF000000 | (255 << (shifts[i]));
            rr(ctx, RX + 18, y, fillW, 12, 6, soft(tint, 0xCC));
            rr(ctx, RX + 18 + fillW - 6, y - 1, 12, 14, 6, 0xFFFFFFFF);
        }

        textAt(ctx, "Палитра", RX, 312, MUTED);
        swatchRects.clear();
        for (int i = 0; i < PALETTE.length; i++) {
            int[] r = rect(RX + (i % 8) * 25, 324 + (i / 8) * 25, 22, 22);
            rr(ctx, r[0], r[1], r[2], r[3], 5, PALETTE[i]);
            if ((PALETTE[i] | 0xFF000000) == color) ring(ctx, r[0] - 1, r[1] - 1, r[2] + 2, r[3] + 2, 6, 0xFFFFFFFF);
            else if (in(vmx, vmy, r)) ring(ctx, r[0], r[1], r[2], r[3], 5, 0x99FFFFFF);
            swatchRects.add(new int[]{r[0], r[1], r[2], r[3], i});
        }

        rSave = rect(RX, 438, 200, 32);
        button(ctx, rSave, "Сохранить как скин", true, acc);
        rBack = rect(RX, 476, 200, 28);
        button(ctx, rBack, "Назад", false, acc);
    }

    // ---------- рисование пикселей ----------

    private void setSliderFromMouse(int i, double x) {
        int[] shifts = {16, 8, 0};
        int v = (int) Math.max(0, Math.min(255, Math.round((x - sliderRects[i][0]) / sliderRects[i][2] * 255)));
        color = (0xFF << 24) | (color & ~(255 << shifts[i]) & 0xFFFFFF) | (v << shifts[i]);
    }

    private void floodFill(int x, int y, int newColor) {
        int[] d = pix();
        int w = iw(), h = ih();
        int target = d[y * w + x];
        if (target == newColor) return;
        ArrayDeque<int[]> q = new ArrayDeque<>();
        q.push(new int[]{x, y});
        while (!q.isEmpty()) {
            int[] p = q.pop();
            int cx = p[0], cy = p[1];
            if (cx < 0 || cy < 0 || cx >= w || cy >= h || d[cy * w + cx] != target) continue;
            d[cy * w + cx] = newColor;
            q.push(new int[]{cx + 1, cy});
            q.push(new int[]{cx - 1, cy});
            q.push(new int[]{cx, cy + 1});
            q.push(new int[]{cx, cy - 1});
        }
    }

    private void stroke(int x0, int y0, int x1, int y1) {
        int[] d = pix();
        int w = iw(), h = ih();
        int val = tool == 1 ? 0 : color;
        int dx = Math.abs(x1 - x0), dy = Math.abs(y1 - y0);
        int sx = x0 < x1 ? 1 : -1, sy = y0 < y1 ? 1 : -1;
        int err = dx - dy;
        int x = x0, y = y0;
        for (int guard = 0; guard < 4096; guard++) {
            if (x >= 0 && y >= 0 && x < w && y < h) d[y * w + x] = val;
            if (x == x1 && y == y1) break;
            int e2 = 2 * err;
            if (e2 > -dy) { err -= dy; x += sx; }
            if (e2 < dx) { err += dx; y += sy; }
        }
    }

    private void paintAt(double mx, double my, boolean first) {
        int x = (int) Math.floor((mx - canvasX) / cs);
        int y = (int) Math.floor((my - canvasY) / cs);
        int w = iw(), h = ih();
        if (x < 0 || y < 0 || x >= w || y >= h) return;
        if (first) {
            if (tool == 3) {
                int c = pix()[y * w + x];
                if ((c >>> 24) != 0) color = 0xFF000000 | (c & 0xFFFFFF);
                return;
            }
            pushUndo();
            if (tool == 2) {
                floodFill(x, y, color);
                return;
            }
            lastX = x;
            lastY = y;
            painting = true;
        }
        if ((tool == 0 || tool == 1) && painting) {
            stroke(lastX < 0 ? x : lastX, lastY < 0 ? y : lastY, x, y);
            lastX = x;
            lastY = y;
        }
    }

    // ---------- сохранение ----------

    private void save() {
        if (edited.isEmpty()) {
            toast("Сначала что-нибудь нарисуй");
            return;
        }
        try {
            Path root = this.client.getResourcePackDir().resolve(PackIndex.STUDIO_NAME);
            Files.createDirectories(root);
            Path meta = root.resolve("pack.mcmeta");
            if (!Files.exists(meta)) {
                Files.writeString(meta, "{\"pack\":{\"pack_format\":46,\"description\":\"KaSkins Studio\"}}");
            }
            for (int idx : edited) {
                int[] dm = dims.get(idx);
                BufferedImage out = new BufferedImage(dm[0], dm[1], BufferedImage.TYPE_INT_ARGB);
                out.setRGB(0, 0, dm[0], dm[1], work.get(idx), 0, dm[0]);
                Path file = root.resolve("assets/minecraft/textures/" + targets[idx] + ".png");
                Files.createDirectories(file.getParent());
                ImageIO.write(out, "png", file.toFile());
            }
            PackIndex.invalidate();
            Mixer.selection.put(cat.id(), "file:" + PackIndex.STUDIO_NAME);
            Mixer.save();
            Mixer.apply(this.client);
            parent.refreshPacks();
            parent.toast("Скин сохранён и применён");
            this.client.setScreen(parent);
        } catch (Exception ex) {
            toast("Ошибка: " + ex.getMessage());
        }
    }

    // ---------- ввод ----------

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        computeScale();
        double x = vx(mx), y = vy(my);
        if (button != 0) return super.mouseClicked(mx, my, button);

        for (int[] r : listRects) {
            if (in(x, y, r[0], r[1], r[2], r[3])) {
                ti = r[4];
                ensure(ti);
                return true;
            }
        }
        for (int[] r : toolRects) {
            if (in(x, y, r[0], r[1], r[2], r[3])) {
                tool = r[4];
                return true;
            }
        }
        for (int[] r : swatchRects) {
            if (in(x, y, r[0], r[1], r[2], r[3])) {
                color = PALETTE[r[4]] | 0xFF000000;
                return true;
            }
        }
        for (int i = 0; i < 3; i++) {
            if (sliderRects[i] != null && in(x, y, sliderRects[i][0] - 4, sliderRects[i][1] - 3, sliderRects[i][2] + 8, sliderRects[i][3] + 6)) {
                slider = i;
                setSliderFromMouse(i, x);
                return true;
            }
        }
        if (in(x, y, rUndo)) {
            doUndo();
            return true;
        }
        if (in(x, y, rClear)) {
            pushUndo();
            java.util.Arrays.fill(pix(), 0);
            return true;
        }
        if (in(x, y, rSave)) {
            save();
            return true;
        }
        if (in(x, y, rBack) || in(x, y, rClose)) {
            this.client.setScreen(parent);
            return true;
        }
        if (in(x, y, AX, AY, AW, AH)) {
            paintAt(x, y, true);
            return true;
        }
        return super.mouseClicked(mx, my, button);
    }

    @Override
    public boolean mouseDragged(double mx, double my, int button, double dx, double dy) {
        computeScale();
        double x = vx(mx), y = vy(my);
        if (slider >= 0) {
            setSliderFromMouse(slider, x);
            return true;
        }
        if (painting) {
            paintAt(x, y, false);
            return true;
        }
        return super.mouseDragged(mx, my, button, dx, dy);
    }

    @Override
    public boolean mouseReleased(double mx, double my, int button) {
        painting = false;
        slider = -1;
        lastX = -1;
        lastY = -1;
        return super.mouseReleased(mx, my, button);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (keyCode == GLFW.GLFW_KEY_Z && (modifiers & GLFW.GLFW_MOD_CONTROL) != 0) {
            doUndo();
            return true;
        }
        if (keyCode == GLFW.GLFW_KEY_ESCAPE) {
            this.client.setScreen(parent);
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }
}
