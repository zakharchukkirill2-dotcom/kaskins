package ru.kaskins;

import com.google.gson.JsonParser;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.texture.NativeImageBackedTexture;
import net.minecraft.util.Identifier;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.FileSystem;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

/** Встроенные скины мода и ресурспаки из папки resourcepacks: что в них есть и как их показать. */
public final class PackIndex {
    public static final String MIX_NAME = "kaskins_mix";
    public static final String STUDIO_NAME = "kaskins_studio";

    public record Preview(Identifier id, int w, int h) {}

    public static final class Pack {
        public final String key;
        public final String name;
        public final Path path;
        public final boolean builtin;
        public final Map<String, Integer> counts = new HashMap<>();
        public final Map<String, List<Preview>> previews = new HashMap<>();
        public Path cardPath;
        public Preview card;
        public boolean cardTried;

        Pack(String key, String name, Path path, boolean builtin) {
            this.key = key;
            this.name = name;
            this.path = path;
            this.builtin = builtin;
        }

        public boolean has(Categories.Category c) {
            return counts.getOrDefault(c.id(), 0) >= c.minFiles();
        }
    }

    @FunctionalInterface
    public interface RootFn<T> {
        T apply(Path root) throws IOException;
    }

    private static List<Pack> cache = new ArrayList<>();
    private static long stamp = Long.MIN_VALUE;

    public static void invalidate() {
        stamp = Long.MIN_VALUE;
    }

    // какие текстуры показывать в превью чужих паков (первая найденная из каждой группы)
    private static final Map<String, List<String[]>> PREVIEW_SPECS = new HashMap<>();

    private static String[] item(String... names) {
        String[] out = new String[names.length];
        for (int i = 0; i < names.length; i++) out[i] = "textures/item/" + names[i] + ".png";
        return out;
    }

    private static String[] gear(String piece) {
        return item("diamond_" + piece, "netherite_" + piece, "iron_" + piece, "golden_" + piece, "stone_" + piece, "wooden_" + piece);
    }

    private static String[] tierGear(String tier, String piece) {
        return item(tier + "_" + piece);
    }

    static {
        PREVIEW_SPECS.put("totem", List.<String[]>of(item("totem_of_undying")));
        PREVIEW_SPECS.put("armor_netherite", List.<String[]>of(tierGear("netherite", "helmet"), tierGear("netherite", "chestplate"), tierGear("netherite", "leggings")));
        PREVIEW_SPECS.put("armor_diamond", List.<String[]>of(tierGear("diamond", "helmet"), tierGear("diamond", "chestplate"), tierGear("diamond", "leggings")));
        PREVIEW_SPECS.put("sword", List.<String[]>of(item("diamond_sword"), item("netherite_sword")));
        PREVIEW_SPECS.put("axe", List.<String[]>of(item("diamond_axe"), item("netherite_axe")));
        PREVIEW_SPECS.put("tools", List.<String[]>of(gear("pickaxe"), gear("shovel"), gear("hoe")));
        PREVIEW_SPECS.put("mace", List.<String[]>of(item("mace")));
        PREVIEW_SPECS.put("items", List.<String[]>of(item("golden_apple"), item("enchanted_golden_apple"), item("ender_pearl")));
        PREVIEW_SPECS.put("fire", List.<String[]>of(new String[]{"textures/block/fire_0.png"}));
        PREVIEW_SPECS.put("glint", List.<String[]>of(new String[]{"textures/misc/enchanted_glint_item.png"}));
        PREVIEW_SPECS.put("particles", List.<String[]>of(new String[]{"textures/particle/critical_hit.png"}));
        PREVIEW_SPECS.put("grass", List.<String[]>of(new String[]{"textures/colormap/grass.png"}));
        PREVIEW_SPECS.put("sky", List.<String[]>of(new String[]{"textures/environment/sun.png"}));
        PREVIEW_SPECS.put("hud", List.<String[]>of(
                new String[]{"textures/gui/sprites/hud/heart/full.png"},
                new String[]{"textures/gui/sprites/hud/food_full.png"},
                new String[]{"textures/gui/sprites/hud/armor_full.png"}));
        PREVIEW_SPECS.put("inventory", List.<String[]>of(new String[]{"textures/gui/container/inventory.png"}));
        PREVIEW_SPECS.put("menu", List.<String[]>of(
                new String[]{"textures/gui/sprites/widget/button.png"},
                new String[]{"textures/gui/sprites/widget/button_highlighted.png"}));
    }

    // ---------- к какой категории относится файл ----------

    private static String itemCategory(String name) {
        if (name.equals("totem_of_undying")) return "totem";
        for (String tier : new String[]{"netherite", "diamond"}) {
            if (name.equals(tier + "_helmet") || name.equals(tier + "_chestplate") || name.equals(tier + "_leggings") || name.equals(tier + "_boots")) {
                return "armor_" + tier;
            }
        }
        if (name.endsWith("_helmet") || name.endsWith("_chestplate") || name.endsWith("_leggings") || name.endsWith("_boots")) return null;
        if (name.endsWith("_sword")) return "sword";
        if (name.endsWith("_axe")) return "axe";
        if (name.endsWith("_pickaxe") || name.endsWith("_shovel") || name.endsWith("_hoe")) return "tools";
        if (name.equals("mace")) return "mace";
        return "items";
    }

    /** rel: путь внутри пака, например assets/minecraft/textures/item/diamond_sword.png */
    public static String categoryOf(String rel) {
        if (rel.endsWith(".mcmeta")) rel = rel.substring(0, rel.length() - 7);
        if (!rel.startsWith("assets/minecraft/")) return null;
        String p = rel.substring("assets/minecraft/".length());

        if (p.startsWith("textures/entity/equipment/humanoid/") || p.startsWith("textures/entity/equipment/humanoid_leggings/")) {
            String n = p.substring(p.lastIndexOf('/') + 1);
            if (n.equals("netherite.png")) return "armor_netherite";
            if (n.equals("diamond.png")) return "armor_diamond";
            return null;
        }
        if (p.startsWith("textures/entity/equipment/wings/")) return "items";
        if (p.startsWith("textures/gui/sprites/hud/")) return "hud";
        if (p.startsWith("textures/gui/container/")) return "inventory";
        if (p.startsWith("textures/gui/sprites/")) return "menu";
        if (p.startsWith("textures/gui/") && p.indexOf('/', 13) < 0) return "menu";
        if (p.startsWith("textures/block/fire_0") || p.startsWith("textures/block/fire_1")) return "fire";
        if (p.startsWith("textures/misc/enchanted_glint")) return "glint";
        if (p.equals("textures/environment/sun.png") || p.equals("textures/environment/moon_phases.png")) return "sky";
        if (p.equals("textures/colormap/grass.png") || p.equals("textures/colormap/foliage.png")) return "grass";
        if (p.startsWith("textures/particle/")) return "particles";
        if (p.startsWith("font/")) return "font";
        if (p.equals("models/item/generated.json") || p.equals("models/item/handheld.json")) return "size";

        String name = null;
        if (p.startsWith("textures/item/") && p.endsWith(".png")) name = p.substring(14, p.length() - 4);
        else if (p.startsWith("models/item/") && p.endsWith(".json")) name = p.substring(12, p.length() - 5);
        else if (p.startsWith("items/") && p.endsWith(".json")) name = p.substring(6, p.length() - 5);
        if (name == null || name.contains("/")) return null;
        return itemCategory(name);
    }

    // ---------- доступ к содержимому пака ----------

    private static Path findRoot(Path r) throws IOException {
        if (Files.isDirectory(r.resolve("assets"))) return r;
        try (Stream<Path> s = Files.list(r)) {
            for (Path d : (Iterable<Path>) s::iterator) {
                if (Files.isDirectory(d) && Files.isDirectory(d.resolve("assets"))) return d;
            }
        }
        return r;
    }

    public static <T> T withRoot(Pack pack, RootFn<T> fn) throws IOException {
        if (pack.builtin || Files.isDirectory(pack.path)) {
            return fn.apply(findRoot(pack.path));
        }
        try (FileSystem fs = FileSystems.newFileSystem(pack.path, (ClassLoader) null)) {
            return fn.apply(findRoot(fs.getPath("/")));
        }
    }

    // ---------- сканирование ----------

    public static List<Pack> get(MinecraftClient mc) {
        Path dir = mc.getResourcePackDir();
        long st = stampOf(dir);
        if (st != stamp) {
            rescan(mc, dir);
            stamp = st;
        }
        return cache;
    }

    private static long stampOf(Path dir) {
        long s = 17;
        try (Stream<Path> st = Files.list(dir)) {
            for (Path f : (Iterable<Path>) st.sorted()::iterator) {
                String n = f.getFileName().toString();
                if (n.equals(MIX_NAME)) continue;
                s = s * 31 + n.hashCode();
                try {
                    s = s * 31 + Files.getLastModifiedTime(f).toMillis();
                } catch (IOException ignored) {
                }
            }
        } catch (IOException ignored) {
        }
        return s;
    }

    private static String cleanName(Path p) {
        String n = p.getFileName().toString();
        while (n.endsWith("/")) n = n.substring(0, n.length() - 1);
        return n;
    }

    private static void rescan(MinecraftClient mc, Path dir) {
        for (Pack old : cache) {
            for (List<Preview> l : old.previews.values()) {
                for (Preview pv : l) mc.getTextureManager().destroyTexture(pv.id());
            }
            if (old.card != null) mc.getTextureManager().destroyTexture(old.card.id());
        }

        List<Pack> list = new ArrayList<>();

        // встроенные скины мода
        FabricLoader.getInstance().getModContainer(KaSkinsClient.MOD_ID)
                .flatMap(c -> c.findPath("skins"))
                .ifPresent(skins -> {
                    try (Stream<Path> s = Files.list(skins)) {
                        for (Path d : (Iterable<Path>) s.sorted()::iterator) {
                            if (!Files.isDirectory(d)) continue;
                            String dn = cleanName(d);
                            String name = dn;
                            try {
                                Path meta = d.resolve("meta.json");
                                if (Files.exists(meta)) {
                                    name = JsonParser.parseString(Files.readString(meta)).getAsJsonObject().get("name").getAsString();
                                }
                            } catch (Exception ignored) {
                            }
                            Pack p = new Pack("builtin:" + dn, name, d, true);
                            Path prev = d.resolve("preview.png");
                            if (Files.exists(prev)) p.cardPath = prev;
                            list.add(p);
                        }
                    } catch (IOException ignored) {
                    }
                });

        // паки игрока
        try (Stream<Path> s = Files.list(dir)) {
            for (Path f : (Iterable<Path>) s.sorted()::iterator) {
                String n = cleanName(f);
                if (n.equals(MIX_NAME)) continue;
                String shown = n.equals(STUDIO_NAME) ? "Моя студия" : null;
                if (Files.isRegularFile(f) && n.toLowerCase().endsWith(".zip")) {
                    list.add(new Pack("file:" + n, shown != null ? shown : n.substring(0, n.length() - 4), f, false));
                } else if (Files.isDirectory(f)
                        && (Files.exists(f.resolve("pack.mcmeta")) || Files.isDirectory(f.resolve("assets")))) {
                    list.add(new Pack("file:" + n, shown != null ? shown : n, f, false));
                }
            }
        } catch (IOException ignored) {
        }

        for (Pack p : list) {
            try {
                indexPack(mc, p);
            } catch (Exception ignored) {
                // битый пак просто пропускаем
            }
        }
        cache = list;
    }

    private static void indexPack(MinecraftClient mc, Pack pack) throws IOException {
        withRoot(pack, root -> {
            try (Stream<Path> s = Files.walk(root)) {
                for (Path f : (Iterable<Path>) s.filter(Files::isRegularFile)::iterator) {
                    String cat = categoryOf(root.relativize(f).toString().replace('\\', '/'));
                    if (cat != null) pack.counts.merge(cat, 1, Integer::sum);
                }
            }
            if (pack.builtin) return null;
            for (Categories.Entry en : Categories.ENTRIES) {
                for (Categories.Category c : en.cats()) {
                    if (!pack.has(c)) continue;
                    List<Preview> list = new ArrayList<>();
                    int n = 0;
                    for (String[] group : PREVIEW_SPECS.getOrDefault(c.id(), List.of())) {
                        for (String cand : group) {
                            Path file = root.resolve("assets/minecraft/" + cand);
                            if (Files.isRegularFile(file)) {
                                Preview pv = load(mc, pack.key, c.id(), n++, file);
                                if (pv != null) list.add(pv);
                                break;
                            }
                        }
                    }
                    pack.previews.put(c.id(), list);
                }
            }
            return null;
        });
    }

    private static Preview load(MinecraftClient mc, String key, String cat, int n, Path file) {
        try (InputStream in = Files.newInputStream(file)) {
            NativeImage img = NativeImage.read(in);
            int w = img.getWidth();
            int h = img.getHeight();
            NativeImageBackedTexture tex = new NativeImageBackedTexture(img);
            tex.setFilter(false, false);
            Identifier id = Identifier.of(KaSkinsClient.MOD_ID, "dyn/" + Integer.toHexString(key.hashCode()) + "_" + cat + "_" + n);
            mc.getTextureManager().registerTexture(id, tex);
            return new Preview(id, w, h);
        } catch (Exception e) {
            return null;
        }
    }

    /** Картинка-превью встроенного скина (грузится при первом показе). */
    public static Preview card(MinecraftClient mc, Pack pack) {
        if (pack.card == null && !pack.cardTried && pack.cardPath != null) {
            pack.cardTried = true;
            pack.card = load(mc, pack.key, "card", 0, pack.cardPath);
        }
        return pack.card;
    }

    private PackIndex() {}
}
