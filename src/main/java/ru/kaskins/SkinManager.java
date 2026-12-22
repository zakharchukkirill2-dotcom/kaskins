package ru.kaskins;

import net.minecraft.client.MinecraftClient;
import net.minecraft.resource.ResourcePackManager;
import net.minecraft.resource.ResourcePackProfile;

/** Включает и выключает встроенные наборы текстур мода и перезагружает ресурсы. */
public final class SkinManager {

    private static ResourcePackProfile find(ResourcePackManager manager, String packId) {
        for (ResourcePackProfile profile : manager.getProfiles()) {
            if (profile.getId().endsWith(packId)) return profile;
        }
        return null;
    }

    /** Какой вариант сейчас включён в категории (null = стандартный). */
    public static String active(Skins.Category category) {
        ResourcePackManager manager = MinecraftClient.getInstance().getResourcePackManager();
        for (Skins.Variant variant : Skins.VARIANTS) {
            String packId = category.packId(variant.id());
            for (ResourcePackProfile profile : manager.getEnabledProfiles()) {
                if (profile.getId().endsWith(packId)) return variant.id();
            }
        }
        return null;
    }

    /** Включает выбранный вариант (или стандартный, если variant == null). */
    public static void apply(Skins.Category category, String variant) {
        MinecraftClient client = MinecraftClient.getInstance();
        ResourcePackManager manager = client.getResourcePackManager();

        for (Skins.Variant v : Skins.VARIANTS) {
            ResourcePackProfile profile = find(manager, category.packId(v.id()));
            if (profile != null && manager.getEnabledProfiles().contains(profile)) {
                manager.disable(profile.getId());
            }
        }
        if (variant != null) {
            ResourcePackProfile profile = find(manager, category.packId(variant));
            if (profile != null) manager.enable(profile.getId());
        }
        client.options.refreshResourcePacks(manager);
    }

    private SkinManager() {}
}
