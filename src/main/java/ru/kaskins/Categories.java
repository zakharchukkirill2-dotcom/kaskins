package ru.kaskins;

import net.minecraft.item.Item;
import net.minecraft.item.Items;

import java.util.List;

/** Категории, по которым можно брать текстуры из разных ресурспаков. */
public final class Categories {
    public record Category(String id, String title, String section, Item icon, int minFiles) {}

    public static final List<Category> ALL = List.of(
            new Category("armor", "Броня", "Экипировка", Items.DIAMOND_CHESTPLATE, 2),
            new Category("tools", "Мечи и кирки", "Экипировка", Items.DIAMOND_SWORD, 2),
            new Category("items", "Предметы", "Экипировка", Items.GOLDEN_APPLE, 2),
            new Category("hud", "Сердца, еда, опыт", "Интерфейс", Items.APPLE, 2),
            new Category("inventory", "Инвентарь", "Интерфейс", Items.CHEST, 1),
            new Category("menu", "Кнопки и меню", "Интерфейс", Items.OAK_SIGN, 2)
    );

    private Categories() {}
}
