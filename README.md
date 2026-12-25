# KaSkins (Minecraft 1.21.4, Fabric)

Клиентский мод с окном выбора текстур в стиле SacredSkins (Right Shift).

* 17 разделов: талисманы, броня (незерит/алмаз), мечи, топоры, кирки, булавы, предметы, размер предметов,
  блеск чар, огонь, частицы, трава, небо, инвентарь, сердца и еда, кнопки и меню, шрифты.
* Больше 200 встроенных скинов (рисуются скриптом `tools/gen_skins.py` при сборке).
* «Студия»: пиксельный редактор, рисуешь свою текстуру и сохраняешь как скин (папка `resourcepacks/kaskins_studio`).
* Чужие ресурспаки из `resourcepacks` тоже появляются в списке скинов, можно брать из них отдельные категории.
* Выбор собирается в пак `resourcepacks/kaskins_mix` и включается автоматически.

Нужны: Minecraft 1.21.4, Fabric Loader 0.16+, Fabric API.

## Сборка
GitHub Actions (`.github/workflows/build.yml`): генерирует скины, собирает jar, результат в Artifacts.
Локально: `pip install pillow`, `python tools/gen_skins.py`, `gradle build` (JDK 21, Gradle 8.12+).

## Шрифты
Inter и шрифты скинов (Nunito, Rubik, Comfortaa, Montserrat, JetBrains Mono, Pacifico, Lobster, Press Start 2P)
распространяются по SIL Open Font License 1.1, тексты лицензий в `OFL-fonts.txt` и `OFL-Inter.txt`.
