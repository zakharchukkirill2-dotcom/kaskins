package ru.kaskins;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.MinecraftClient;
import net.minecraft.resource.ResourcePackManager;
import net.minecraft.resource.ResourcePackProfile;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

/**
 * Собирает папку resourcepacks/kaskins_mix из выбранных категорий разных паков
 * (например, мечи из одного пака, броню из другого) и включает её поверх остальных.
 */
public final class Mixer {
    private static final Gson GSON = new Gson();

    /** категория -> ключ пака (нет записи = стандартные текстуры) */
    public static final Map<String, String> selection = new HashMap<>();

    private static Path cfg() {
        return FabricLoader.getInstance().getConfigDir().resolve("kaskins.json");
    }

    public static void load() {
        try {
            Path p = cfg();
            if (Files.exists(p)) {
                Map<String, String> m = GSON.fromJson(Files.readString(p), new TypeToken<Map<String, String>>() {}.getType());
                if (m != null) {
                    selection.clear();
                    selection.putAll(m);
                }
            }
        } catch (Exception ignored) {
        }
    }

    public static void save() {
        try {
            Files.writeString(cfg(), GSON.toJson(selection));
        } catch (IOException ignored) {
        }
    }

    public static void apply(MinecraftClient mc) throws IOException {
        Path mix = mc.getResourcePackDir().resolve(PackIndex.MIX_NAME);
        deleteTree(mix);
        Files.createDirectories(mix);
        Files.writeString(mix.resolve("pack.mcmeta"), "{\"pack\":{\"pack_format\":46,\"description\":\"KaSkins mix\"}}");

        List<PackIndex.Pack> packs = PackIndex.get(mc);
        for (Map.Entry<String, String> e : selection.entrySet()) {
            if (e.getKey().startsWith("_")) continue;
            PackIndex.Pack found = null;
            for (PackIndex.Pack p : packs) {
                if (p.key.equals(e.getValue())) found = p;
            }
            if (found != null) copyCategory(found, e.getKey(), mix);
        }

        ResourcePackManager manager = mc.getResourcePackManager();
        manager.scanPacks();
        String id = null;
        for (ResourcePackProfile p : manager.getProfiles()) {
            if (p.getId().endsWith(PackIndex.MIX_NAME)) id = p.getId();
        }
        if (id == null) return;

        boolean enabled = false;
        for (ResourcePackProfile p : manager.getEnabledProfiles()) {
            if (p.getId().equals(id)) enabled = true;
        }
        if (!enabled) {
            manager.enable(id);
            mc.options.refreshResourcePacks(manager);
        } else {
            mc.reloadResources();
        }
    }

    private static void copyCategory(PackIndex.Pack pack, String cat, Path mix) throws IOException {
        PackIndex.withRoot(pack, root -> {
            try (Stream<Path> s = Files.walk(root)) {
                for (Path f : (Iterable<Path>) s.filter(Files::isRegularFile)::iterator) {
                    String rel = root.relativize(f).toString().replace('\\', '/');
                    if (!cat.equals(PackIndex.categoryOf(rel))) continue;
                    Path dst = mix.resolve(rel);
                    Files.createDirectories(dst.getParent());
                    Files.copy(f, dst, StandardCopyOption.REPLACE_EXISTING);
                }
            }
            return null;
        });
    }

    private static void deleteTree(Path p) throws IOException {
        if (!Files.exists(p)) return;
        try (Stream<Path> s = Files.walk(p)) {
            for (Path f : (Iterable<Path>) s.sorted(Comparator.reverseOrder())::iterator) {
                Files.delete(f);
            }
        }
    }

    private Mixer() {}
}
