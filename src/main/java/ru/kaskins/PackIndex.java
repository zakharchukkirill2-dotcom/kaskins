package ru.kaskins;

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

/** Находит ресурспаки в папке resourcepacks, определяет, какие категории в них есть, и грузит картинки-превью. */
public final class PackIndex {
    public static final String BUILTIN_KEY = "builtin:blue";
    public static final String MIX_NAME = "kaskins_mix";

    public record Preview(Identifier id, int w, int h) {}

    public static final class Pack {
        public final String key;
        public final String name;
        public final Path path;
        public final boolean builtin;
        public final Map<String, Integer> counts = new HashMap<>();
        public final Map<String, List<Preview>> previews = new HashMap<>();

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

    // какие текстуры показывать в превью (первая найденная из каждой группы)
    private static final Map<String, List<String[]>> PREVIEW_SPECS = new HashMap<>();

    private static String[] item(String... names) {
        String[] out = new String[names.length];
        for (int i = 0; i < names.length; i++) out[i] = "textures/item/" + names[i] + ".png";
        return out;
    }

    private static String[] gear(String piece) {
        return item("diamond_" + piece, "netherite_" + piece, "iron_" + piece, "golden_" + piece,
                "chainmail_" + piece, "leather_" + piece, "stone_" + piece, "wooden_" + piece);
    }

    static {
        PREVIEW_SPECS.put("armor", List.of(gear("helmet"), gear("chestplate"), gear("leggings")));
        PREVIEW_SPECS.put("tools", List.of(gear("sword"), gear("pickaxe"), gear("axe")));
        PREVIEW_SPECS.put("items", List.of(item("golden_apple"), item("ender_pearl"), item("totem_of_undying")));
        PREVIEW_SPECS.put("hud", List.of(
                new String[]{"textures/gui/sprites/hud/heart/full.png"},
                new String[]{"textures/gui/sprites/hud/food_full.png"},
                new String[]{"textures/gui/sprites/hud/armor_full.png"}));
        PREVIEW_SPECS.put("inventory", List.<String[]>of(new String[]{"textures/gui/container/inventory.png"}));
        PREVIEW_SPECS.put("menu", List.of(
                new String[]{"textures/gui/sprites/widget/button.png"},
                new String[]{"textures/gui/sprites/widget/button_highlighted.png"}));
    }

    // ---------- к какой категории относится файл ----------

    private static String itemCategory(String name) {
        if (name.endsWith("_helmet") || name.endsWith("_chestplate") || name.endsWith("_leggings") || name.endsWith("_boots")) {
            return "armor";
        }
        if (name.endsWith("_sword") || name.endsWith("_pickaxe") || name.endsWith("_axe") || name.endsWith("_shovel")
                || name.endsWith("_hoe") || name.equals("mace") || name.startsWith("trident") || name.equals("bow")
                || name.startsWith("bow_pulling") || name.equals("crossbow") || name.startsWith("crossbow_")
                || name.equals("shield")) {
            return "tools";
        }
        return "items";
    }

    /** rel: путь внутри пака, например assets/minecraft/textures/item/diamond_sword.png */
    public static String categoryOf(String rel) {
        if (rel.endsWith(".mcmeta")) rel = rel.substring(0, rel.length() - 7);
        if (!rel.startsWith("assets/minecraft/")) return null;
        String p = rel.substring("assets/minecraft/".length());

        if (p.startsWith("textures/entity/equipment/humanoid/") || p.startsWith("textures/entity/equipment/humanoid_leggings/")) return "armor";
        if (p.startsWith("textures/entity/equipment/wings/")) return "items";
        if (p.startsWith("textures/gui/sprites/hud/")) return "hud";
        if (p.startsWith("textures/gui/container/")) return "inventory";
        if (p.startsWith("textures/gui/sprites/")) return "menu";
        if (p.startsWith("textures/gui/") && p.indexOf('/', 13) < 0) return "menu";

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

    private static void rescan(MinecraftClient mc, Path dir) {
        for (Pack old : cache) {
            for (List<Preview> l : old.previews.values()) {
                for (Preview pv : l) mc.getTextureManager().destroyTexture(pv.id());
            }
        }

        List<Pack> list = new ArrayList<>();
        FabricLoader.getInstance().getModContainer(KaSkinsClient.MOD_ID)
                .flatMap(c -> c.findPath("resourcepacks/kaskins_blue"))
                .ifPresent(p -> list.add(new Pack(BUILTIN_KEY, "KaSkins Голубой", p, true)));

        try (Stream<Path> s = Files.list(dir)) {
            for (Path f : (Iterable<Path>) s.sorted()::iterator) {
                String n = f.getFileName().toString();
                if (n.equals(MIX_NAME)) continue;
                if (Files.isRegularFile(f) && n.toLowerCase().endsWith(".zip")) {
                    list.add(new Pack("file:" + n, n.substring(0, n.length() - 4), f, false));
                } else if (Files.isDirectory(f)
                        && (Files.exists(f.resolve("pack.mcmeta")) || Files.isDirectory(f.resolve("assets")))) {
                    list.add(new Pack("file:" + n, n, f, false));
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
            for (Categories.Category c : Categories.ALL) {
                if (!pack.has(c)) continue;
                List<Preview> list = new ArrayList<>();
                int n = 0;
                for (String[] group : PREVIEW_SPECS.getOrDefault(c.id(), List.of())) {
                    for (String cand : group) {
                        Path file = root.resolve("assets/minecraft/" + cand);
                        if (Files.isRegularFile(file)) {
                            Preview pv = load(mc, pack, c.id(), n++, file);
                            if (pv != null) list.add(pv);
                            break;
                        }
                    }
                }
                pack.previews.put(c.id(), list);
            }
            return null;
        });
    }

    private static Preview load(MinecraftClient mc, Pack pack, String cat, int n, Path file) {
        try (InputStream in = Files.newInputStream(file)) {
            NativeImage img = NativeImage.read(in);
            int w = img.getWidth();
            int h = img.getHeight();
            NativeImageBackedTexture tex = new NativeImageBackedTexture(img);
            tex.setFilter(false, false);
            Identifier id = Identifier.of(KaSkinsClient.MOD_ID,
                    "dyn/" + Integer.toHexString(pack.key.hashCode()) + "_" + cat + "_" + n);
            mc.getTextureManager().registerTexture(id, tex);
            return new Preview(id, w, h);
        } catch (Exception e) {
            return null;
        }
    }

    private PackIndex() {}
}
