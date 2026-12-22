package ru.kaskins;

import java.util.List;

/** Описание категорий и вариантов цвета. Каждая пара «категория + вариант» это один встроенный набор текстур. */
public final class Skins {
    public record Variant(String id, String title) {}

    public record Category(String id, String title, String section) {
        /** Имя встроенного ресурспака, например ks_tools_pink */
        public String packId(String variant) {
            return "ks_" + id + "_" + variant;
        }
    }

    public static final List<Variant> VARIANTS = List.of(
            new Variant("blue", "Голубой"),
            new Variant("pink", "Розовый"),
            new Variant("emerald", "Изумрудный"),
            new Variant("gold", "Золотой"),
            new Variant("violet", "Фиолетовый"),
            new Variant("red", "Алый")
    );

    public static final List<Category> CATEGORIES = List.of(
            new Category("armor", "Броня", "Экипировка"),
            new Category("tools", "Мечи и инструменты", "Экипировка"),
            new Category("items", "Предметы", "Экипировка"),
            new Category("hud", "Сердца, еда, опыт", "Интерфейс"),
            new Category("inventory", "Инвентарь", "Интерфейс"),
            new Category("menu", "Кнопки и меню", "Интерфейс")
    );

    public static String variantTitle(String id) {
        for (Variant v : VARIANTS) {
            if (v.id().equals(id)) return v.title();
        }
        return "Стандарт";
    }

    private Skins() {}
}
