package ru.kaskins;

import net.minecraft.item.Item;
import net.minecraft.item.Items;

import java.util.List;

/** Разделы левого меню и категории скинов внутри них. */
public final class Categories {
    /** studio: какие текстуры можно рисовать в «Студии» (пусто = нельзя). */
    public record Category(String id, String tab, int minFiles, String[] studio) {}

    public record Entry(String title, String section, Item icon, List<Category> cats) {
        public boolean tabbed() {
            return cats.size() > 1;
        }
    }

    private static Category c(String id, String tab, int min, String... studio) {
        return new Category(id, tab, min, studio);
    }

    private static Entry e(String title, String section, Item icon, Category... cats) {
        return new Entry(title, section, icon, List.of(cats));
    }

    private static String[] gear(String tier) {
        return new String[]{"item/" + tier + "_helmet", "item/" + tier + "_chestplate", "item/" + tier + "_leggings", "item/" + tier + "_boots"};
    }

    public static final List<Entry> ENTRIES = List.of(
            e("Талисманы", "Экипировка", Items.TOTEM_OF_UNDYING, c("totem", "", 1, "item/totem_of_undying")),
            e("Броня", "Экипировка", Items.NETHERITE_CHESTPLATE,
                    new Category("armor_netherite", "Незерит", 1, gear("netherite")),
                    new Category("armor_diamond", "Алмаз", 1, gear("diamond"))),
            e("Мечи", "Экипировка", Items.DIAMOND_SWORD, c("sword", "", 1, "item/diamond_sword", "item/netherite_sword", "item/iron_sword",
                    "item/golden_sword", "item/stone_sword", "item/wooden_sword")),
            e("Топоры", "Экипировка", Items.DIAMOND_AXE, c("axe", "", 1, "item/diamond_axe", "item/netherite_axe", "item/iron_axe",
                    "item/golden_axe", "item/stone_axe", "item/wooden_axe")),
            e("Кирки и лопаты", "Экипировка", Items.DIAMOND_PICKAXE, c("tools", "", 1, "item/diamond_pickaxe", "item/diamond_shovel", "item/diamond_hoe",
                    "item/netherite_pickaxe", "item/netherite_shovel", "item/netherite_hoe", "item/iron_pickaxe", "item/iron_shovel", "item/iron_hoe")),
            e("Булавы", "Экипировка", Items.MACE, c("mace", "", 1, "item/mace")),
            e("Предметы", "Экипировка", Items.GOLDEN_APPLE, c("items", "", 2, "item/golden_apple", "item/enchanted_golden_apple", "item/ender_pearl",
                    "item/bow", "item/arrow", "item/shield")),
            e("Размер предметов", "Экипировка", Items.SPYGLASS, c("size", "", 1)),

            e("Блеск чар", "Эффекты", Items.ENCHANTED_BOOK, c("glint", "", 1)),
            e("Огонь", "Эффекты", Items.FLINT_AND_STEEL, c("fire", "", 1)),
            e("Частицы", "Эффекты", Items.FIREWORK_STAR, c("particles", "", 1)),

            e("Трава", "Мир", Items.GRASS_BLOCK, c("grass", "", 1)),
            e("Небо", "Мир", Items.CLOCK, c("sky", "", 1)),

            e("Инвентарь", "Интерфейс", Items.CHEST, c("inventory", "", 1)),
            e("Сердца и еда", "Интерфейс", Items.APPLE, c("hud", "", 2)),
            e("Кнопки и меню", "Интерфейс", Items.OAK_SIGN, c("menu", "", 2)),
            e("Шрифты", "Интерфейс", Items.WRITABLE_BOOK, c("font", "", 1))
    );

    public static Category byId(String id) {
        for (Entry en : ENTRIES) {
            for (Category c : en.cats()) {
                if (c.id().equals(id)) return c;
            }
        }
        return null;
    }

    private Categories() {}
}
