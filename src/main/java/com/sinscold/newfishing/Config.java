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
    public static final ModConfigSpec.BooleanValue REQUIRE_LIGHTER;
    public static final ModConfigSpec.DoubleValue SEA_URCHIN_CHANCE;
    public static final ModConfigSpec.BooleanValue MINI_GAME_ENABLED;
    public static final ModConfigSpec.DoubleValue ROD_CAMERA_ZONE;
    public static final ModConfigSpec.DoubleValue ROD_HEAVY_MAX;
    public static final ModConfigSpec.DoubleValue ROD_HEAVY_BASE;
    public static final ModConfigSpec.DoubleValue ROD_FULL_HEAVY_DISTANCE;
    public static final ModConfigSpec.DoubleValue ROD_DRIFT_NEAR;
    public static final ModConfigSpec.DoubleValue ROD_DRIFT_FAR;
    public static final ModConfigSpec.DoubleValue ROD_MOUSE_SCALE;
    public static final ModConfigSpec.ConfigValue<List<? extends String>> DISABLED_CRATE_ITEMS;
    public static final ModConfigSpec SPEC;

    static {
        BUILDER.push("crate_catch");
        WATER_CRATE_CHANCE = BUILDER.comment("Шанс, что выловленное «сокровище» превратится в водяной ящик (иначе исчезнет).")
                .defineInRange("waterCrateChance", 1.0, 0.0, 1.0);
        LAVA_CRATE_CHANCE = BUILDER.comment("Шанс выловить лавовый ящик при любой удачной поклёвке в лаве.")
                .defineInRange("lavaCrateChance", 0.10, 0.0, 1.0);
        BEER_CRATE_CHANCE = BUILDER.comment("Шанс выловить ящик пива при любой удачной поклёвке в воде.")
                .defineInRange("beerCrateChance", 0.01, 0.0, 1.0);
        BUILDER.pop();

        BUILDER.push("fishing");
        MINI_GAME_ENABLED = BUILDER.comment("Мини-игра вытаскивания рыбы. Если выключена, рыба вытаскивается сразу при подсечке (ПКМ во время поклёвки), как в обычной рыбалке; обычная леска при этом рвётся 1 к 7. Проверяется на сервере (в одиночной игре — на вашем).")
                .define("miniGameEnabled", true);
        SEA_URCHIN_CHANCE = BUILDER.comment("Шанс, что рыба из тёплого океана окажется морским ежом.")
                .defineInRange("seaUrchinChance", 0.25, 0.0, 1.0);
        BUILDER.pop();

        BUILDER.comment("Ощущение удочки в мини-игре вытаскивания (клиентские настройки: влияют на тяжесть хода мыши).").push("rod_fight");
        ROD_HEAVY_MAX = BUILDER.comment("Насколько можно ослабить ход мыши против рывка рыбы (0 = удочка не тяжелеет, 1 = полностью замирает).")
                .defineInRange("heavyMax", 0.8, 0.0, 1.0);
        ROD_HEAVY_BASE = BUILDER.comment("Доля тяжести у самого игрока (рыба рядом); остальное добавляет расстояние до рыбы.")
                .defineInRange("heavyBase", 0.12, 0.0, 1.0);
        ROD_FULL_HEAVY_DISTANCE = BUILDER.comment("Расстояние до рыбы (блоков), на котором удочка тяжелее всего.")
                .defineInRange("fullHeavyDistance", 40.0, 5.0, 100.0);
        ROD_DRIFT_NEAR = BUILDER.comment("Насколько бегущая рыба тянет удочку на свою сторону за тик, когда рыба рядом (0 = не тянет).")
                .defineInRange("driftNear", 0.003, 0.0, 0.05);
        ROD_DRIFT_FAR = BUILDER.comment("То же, когда рыба на расстоянии fullHeavyDistance и дальше.")
                .defineInRange("driftFar", 0.009, 0.0, 0.1);
        ROD_CAMERA_ZONE = BUILDER.comment("Камера в мини-игре: половина стороны «квадрата» вокруг поплавка (в градусах). Пока поплавок внутри, камера стоит; подошёл к краю — камера тянется за ним.")
                .defineInRange("cameraZone", 12.0, 2.0, 45.0);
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
            return 1.0;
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

    public static double rodCameraZone() { return value(ROD_CAMERA_ZONE, 12.0); }
    public static double seaUrchinChance() { return value(SEA_URCHIN_CHANCE, 0.25); }
    public static double rodHeavyMax() { return value(ROD_HEAVY_MAX, 0.8); }
    public static double rodHeavyBase() { return value(ROD_HEAVY_BASE, 0.12); }
    public static double rodFullHeavyDistance() { return value(ROD_FULL_HEAVY_DISTANCE, 40.0); }
    public static double rodDriftNear() { return value(ROD_DRIFT_NEAR, 0.003); }
    public static double rodDriftFar() { return value(ROD_DRIFT_FAR, 0.009); }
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
            return 0.10;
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
