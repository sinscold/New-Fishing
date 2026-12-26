package com.sinscold.newfishing;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.common.ModConfigSpec;

/**
 * Настройки мода (файл config/newfishing-common.toml; в игре: Моды → New Fishing → Настройки, или мод Configured).
 * Шансы групп лута ящиков, шансы вылавливания ящиков и список отключённых предметов ящиков.
 */
public final class Config {
    /** Настраиваемый шанс (ключ используется в таблицах лута ящиков через условие newfishing:config_chance). */
    public record ChanceKey(String key, double def) {}

    /** Все настраиваемые шансы ящиков: «секция.название». Значения по умолчанию совпадают с JSON-таблицами. */
    public static final List<ChanceKey> CHANCES = List.of(
            new ChanceKey("water.planks", 1.0), new ChanceKey("water.rotten_flesh", 1.0), new ChanceKey("water.produce", 1.0),
            new ChanceKey("water.treasure", 1.0), new ChanceKey("water.leather_armor", 0.1),
            new ChanceKey("water.rod_mod", 0.005),
            new ChanceKey("lava.materials_1", 0.5), new ChanceKey("lava.materials_2", 0.25),
            new ChanceKey("lava.materials_3", 0.125), new ChanceKey("lava.materials_4", 0.0625),
            new ChanceKey("lava.food", 0.75),
            new ChanceKey("lava.gear", 0.5), new ChanceKey("lava.gear_1", 0.1875), new ChanceKey("lava.gear_2", 0.1875),
            new ChanceKey("lava.gear_3", 0.0625), new ChanceKey("lava.gear_4", 0.0625),
            new ChanceKey("lava.tools", 0.5), new ChanceKey("lava.tools_1", 0.4375), new ChanceKey("lava.tools_2", 0.0625));

    private static final ModConfigSpec.Builder BUILDER = new ModConfigSpec.Builder();
    private static final Map<String, ModConfigSpec.DoubleValue> VALUES = new LinkedHashMap<>();

    public static final ModConfigSpec.DoubleValue WATER_CRATE_CHANCE;
    public static final ModConfigSpec.DoubleValue LAVA_CRATE_CHANCE;
    public static final ModConfigSpec.DoubleValue BEER_CRATE_CHANCE;
    public static final ModConfigSpec.DoubleValue GIFT_CHANCE;
    public static final ModConfigSpec.BooleanValue NEW_YEAR_ALWAYS;
    public static final ModConfigSpec.BooleanValue DEBUG_BEETLE_PATHS;
    public static final ModConfigSpec.BooleanValue REQUIRE_LIGHTER;
    public static final ModConfigSpec.DoubleValue SEA_URCHIN_CHANCE;
    public static final ModConfigSpec.DoubleValue PHANTOM_LINE_TRANSPARENCY;
    public static final ModConfigSpec.BooleanValue MINI_GAME_ENABLED;
    public static final ModConfigSpec.DoubleValue ROD_HEAVY_MAX;
    public static final ModConfigSpec.DoubleValue ROD_FULL_HEAVY_DISTANCE;
    public static final ModConfigSpec.DoubleValue ROD_DRIFT_NEAR;
    public static final ModConfigSpec.DoubleValue ROD_DRIFT_FAR;
    public static final ModConfigSpec.DoubleValue ROD_JITTER;
    public static final ModConfigSpec.DoubleValue ROD_MOUSE_SCALE;
    public static final ModConfigSpec.BooleanValue FISH_POPULATION;
    public static final ModConfigSpec.BooleanValue OBSERVER_COUNTS_FISH;
    public static final ModConfigSpec.ConfigValue<List<? extends String>> DISABLED_CRATE_ITEMS;
    public static final ModConfigSpec SPEC;

    static {
        BUILDER.push("crate_catch");
        WATER_CRATE_CHANCE = BUILDER.comment("Шанс, что выловленное «сокровище» превратится в водяной ящик (иначе исчезнет).")
                .defineInRange("waterCrateChance", 0.5, 0.0, 1.0);
        LAVA_CRATE_CHANCE = BUILDER.comment("Шанс выловить лавовый ящик при любой удачной поклёвке в лаве.")
                .defineInRange("lavaCrateChance", 0.05, 0.0, 1.0);
        BEER_CRATE_CHANCE = BUILDER.comment("Шанс выловить ящик пива при любой удачной поклёвке в воде.")
                .defineInRange("beerCrateChance", 0.01, 0.0, 1.0);
        GIFT_CHANCE = BUILDER.comment("Новогодний ивент (20 декабря — 10 января): шанс, что вместо водяного ящика выловится подарок.")
                .defineInRange("giftChance", 0.5, 0.0, 1.0);
        NEW_YEAR_ALWAYS = BUILDER.comment("Считать, что новогодний ивент идёт всегда (для проверки).")
                .define("newYearAlways", false);
        BUILDER.pop();

        BUILDER.push("debug");
        DEBUG_BEETLE_PATHS = BUILDER.comment("Отладка: рисовать маршруты жуков по стенам (линия по клеткам пути; зелёная — путь, красная точка — цель). Для одиночной игры и сервера.")
                .define("debugBeetlePaths", false);
        BUILDER.pop();

        BUILDER.push("fishing");
        MINI_GAME_ENABLED = BUILDER.comment("Мини-игра вытаскивания рыбы. Если выключена, рыба вытаскивается сразу при подсечке (ПКМ во время поклёвки), как в обычной рыбалке; обычная леска при этом рвётся 1 к 7. Проверяется на сервере (в одиночной игре — на вашем).")
                .define("miniGameEnabled", true);
        SEA_URCHIN_CHANCE = BUILDER.comment("Шанс, что рыба из тёплого океана окажется морским ежом.")
                .defineInRange("seaUrchinChance", 0.25, 0.0, 1.0);
        FISH_POPULATION = BUILDER.comment("Рыба в чанках кончается, если её вылавливать, и разводится в бассейнах. Если выключено, рыба в воде бесконечная.")
                .define("fishPopulation", true);
        OBSERVER_COUNTS_FISH = BUILDER.comment("Наблюдатель, смотрящий на источник воды, постоянно испускает сигнал по числу рыбы в чанке. Если выключено, наблюдатель полностью ванильный.")
                .define("observerCountsFish", true);
        BUILDER.pop();

        BUILDER.comment("Внешний вид (клиентские настройки).").push("visual");
        PHANTOM_LINE_TRANSPARENCY = BUILDER.comment("Прозрачность фантомной лески (0 = непрозрачная, 0.9 = еле видна).")
                .defineInRange("phantomLineTransparency", 0.1, 0.0, 0.9);
        BUILDER.pop();

        BUILDER.comment("Управление в мини-игре вытаскивания (клиентские настройки).").push("rod_fight");
        ROD_HEAVY_MAX = BUILDER.comment("Тяжесть: насколько можно ослабить ход мыши против рывка рыбы (0 = удочка не тяжелеет, 1 = полностью замирает). Чем дальше рыба и выше натяжение, тем сильнее.")
                .defineInRange("heavyMax", 0.8, 0.0, 1.0);
        ROD_FULL_HEAVY_DISTANCE = BUILDER.comment("Расстояние до рыбы (блоков), на котором удочка тяжелее всего.")
                .defineInRange("fullHeavyDistance", 15.0, 5.0, 100.0);
        ROD_DRIFT_NEAR = BUILDER.comment("Насколько бегущая рыба тянет удочку на свою сторону за тик, когда рыба рядом (0 = не тянет).")
                .defineInRange("driftNear", 0.006, 0.0, 0.05);
        ROD_DRIFT_FAR = BUILDER.comment("То же, когда рыба на расстоянии fullHeavyDistance и дальше.")
                .defineInRange("driftFar", 0.012, 0.0, 0.1);
        ROD_JITTER = BUILDER.comment("Случайные колебания удочки (за тик); умножаются на сложность рыбы (вода 1, лава 1,4, пустота 1,6). 0 = без колебаний.")
                .defineInRange("jitter", 0.008, 0.0, 0.05);
        ROD_MOUSE_SCALE = BUILDER.comment("Множитель чувствительности мыши при управлении удочкой в мини-игре (1 = как есть).")
                .defineInRange("mouseScale", 1.0, 0.1, 3.0);
        BUILDER.pop();

        BUILDER.push("misc");
        REQUIRE_LIGHTER = BUILDER.comment("Нужна ли зажигалка (огниво) в левой руке, чтобы закурить сигарету.")
                .define("requireLighter", true);
        BUILDER.pop();

        BUILDER.comment("Шансы групп и подгрупп лута ящиков (0 = никогда, 1 = всегда).").push("crate_loot_chances");
        String section = null;
        for (ChanceKey chance : CHANCES) {
            int dot = chance.key().indexOf('.');
            String group = chance.key().substring(0, dot);
            if (!group.equals(section)) {
                if (section != null) BUILDER.pop();
                BUILDER.push(group);
                section = group;
            }
            VALUES.put(chance.key(), BUILDER.defineInRange(chance.key().substring(dot + 1), chance.def(), 0.0, 1.0));
        }
        BUILDER.pop();
        BUILDER.pop();

        DISABLED_CRATE_ITEMS = BUILDER.comment("Предметы, которые никогда не появляются в ящиках. Например: \"minecraft:saddle\".")
                .defineListAllowEmpty("disabledCrateItems", List.of(), () -> "minecraft:dirt", Config::validItem);
        SPEC = BUILDER.build();
    }

    private Config() {}

    private static boolean validItem(Object value) {
        return value instanceof String id && ResourceLocation.tryParse(id) != null;
    }

    /** Текущий шанс по ключу (если настройки ещё не загружены или ключа нет, значение по умолчанию). */
    public static double chance(String key, double fallback) {
        ModConfigSpec.DoubleValue value = VALUES.get(key);
        try {
            return value != null ? value.get() : fallback;
        } catch (IllegalStateException e) {
            return fallback;
        }
    }

    public static double waterCrateChance() {
        try {
            return WATER_CRATE_CHANCE.get();
        } catch (IllegalStateException e) {
            return 0.5;
        }
    }

    public static double giftChance() {
        try {
            return GIFT_CHANCE.get();
        } catch (IllegalStateException e) {
            return 0.5;
        }
    }

    public static boolean debugBeetlePaths() {
        try {
            return DEBUG_BEETLE_PATHS.get();
        } catch (IllegalStateException e) {
            return false;
        }
    }

    public static boolean fishPopulation() {
        try {
            return FISH_POPULATION.get();
        } catch (IllegalStateException e) {
            return true;
        }
    }

    public static boolean observerCountsFish() {
        try {
            return OBSERVER_COUNTS_FISH.get();
        } catch (IllegalStateException e) {
            return true;
        }
    }

    public static boolean newYearAlways() {
        try {
            return NEW_YEAR_ALWAYS.get();
        } catch (IllegalStateException e) {
            return false;
        }
    }

    public static double beerCrateChance() {
        try {
            return BEER_CRATE_CHANCE.get();
        } catch (IllegalStateException e) {
            return 0.01;
        }
    }

    private static double value(ModConfigSpec.DoubleValue config, double fallback) {
        try {
            return config.get();
        } catch (IllegalStateException e) {
            return fallback;
        }
    }

    public static boolean miniGameEnabled() {
        try {
            return MINI_GAME_ENABLED.get();
        } catch (IllegalStateException e) {
            return true;
        }
    }

    public static double rodHeavyMax() { return value(ROD_HEAVY_MAX, 0.8); }
    public static double rodFullHeavyDistance() { return value(ROD_FULL_HEAVY_DISTANCE, 15.0); }
    public static double rodDriftNear() { return value(ROD_DRIFT_NEAR, 0.006); }
    public static double rodDriftFar() { return value(ROD_DRIFT_FAR, 0.012); }
    public static double rodJitter() { return value(ROD_JITTER, 0.008); }
    public static double seaUrchinChance() { return value(SEA_URCHIN_CHANCE, 0.25); }
    public static double phantomLineTransparency() { return value(PHANTOM_LINE_TRANSPARENCY, 0.1); }
    public static double rodMouseScale() { return value(ROD_MOUSE_SCALE, 1.0); }

    public static boolean requireLighter() {
        try {
            return REQUIRE_LIGHTER.get();
        } catch (IllegalStateException e) {
            return true;
        }
    }

    public static double lavaCrateChance() {
        try {
            return LAVA_CRATE_CHANCE.get();
        } catch (IllegalStateException e) {
            return 0.05;
        }
    }

    public static boolean isCrateItemDisabled(net.minecraft.world.item.ItemStack stack) {
        try {
            return DISABLED_CRATE_ITEMS.get().contains(BuiltInRegistries.ITEM.getKey(stack.getItem()).toString());
        } catch (IllegalStateException e) {
            return false;
        }
    }
}
