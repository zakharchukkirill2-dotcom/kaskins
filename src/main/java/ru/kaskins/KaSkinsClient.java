package ru.kaskins;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.resource.ResourceManagerHelper;
import net.fabricmc.fabric.api.resource.ResourcePackActivationType;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.ModContainer;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import org.lwjgl.glfw.GLFW;

public class KaSkinsClient implements ClientModInitializer {
    public static final String MOD_ID = "kaskins";

    private static KeyBinding openKey;

    @Override
    public void onInitializeClient() {
        ModContainer container = FabricLoader.getInstance().getModContainer(MOD_ID).orElseThrow();

        // Регистрируем все встроенные наборы текстур (по умолчанию выключены)
        for (Skins.Category category : Skins.CATEGORIES) {
            for (Skins.Variant variant : Skins.VARIANTS) {
                String packId = category.packId(variant.id());
                ResourceManagerHelper.registerBuiltinResourcePack(
                        Identifier.of(MOD_ID, packId),
                        container,
                        Text.literal("KaSkins: " + category.title() + " / " + variant.title()),
                        ResourcePackActivationType.NORMAL
                );
            }
        }

        openKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.kaskins.open",
                InputUtil.Type.KEYSYM,
                GLFW.GLFW_KEY_RIGHT_SHIFT,
                "category.kaskins"
        ));

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            while (openKey.wasPressed()) {
                if (client.currentScreen == null) {
                    client.setScreen(new SkinsScreen());
                }
            }
        });
    }
}
