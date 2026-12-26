package com.sinscold.newfishing.registry;

import com.sinscold.newfishing.NewFishing;

import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;

public final class ModTags {
    /** Что можно вставить в слот «леска». */
    public static final TagKey<Item> ROD_LINES = item("rod_lines");
    /** Настоящие рыболовные крючки: с ними удочку можно закинуть. */
    public static final TagKey<Item> ROD_HOOKS = item("rod_hooks");

    /** Приманки для езды: морковка и искажённый гриб вставляются в слот крючка вместо него (рыбачить с ними нельзя). */
    public static final TagKey<Item> ROD_RIDING_STICKS = item("rod_riding_sticks");

    /** Всё, что можно положить в слот наживки удочки. */
    public static final TagKey<Item> ROD_BAITS = item("rod_baits");
    /** Наживка по измерениям: верхний мир, Незер, Край (пустота). Наживка из `baits/any` работает везде. */
    public static final TagKey<Item> BAITS_OVERWORLD = item("baits/overworld");
    public static final TagKey<Item> BAITS_NETHER = item("baits/nether");
    public static final TagKey<Item> BAITS_END = item("baits/end");
    public static final TagKey<Item> BAITS_ANY = item("baits/any");

    /** Жаркие биомы, где в деревьях попадаются выеденные брёвна (жуки). */
    public static final TagKey<net.minecraft.world.level.biome.Biome> EATEN_LOG_BIOMES = biome("has_eaten_logs");

    /** Рыба из Незера (для статистики улова и будущей торговли). */
    public static final TagKey<Item> NETHER_FISH = item("nether_fish");
    public static final TagKey<Item> PEARLS = item("pearls");
    /** Что можно положить в мешочек безделушек (вещи, приносящие везение). */
    public static final TagKey<Item> LUCKY_TRINKETS = item("lucky_trinkets");

    /** Наживка, на которую с маленьким шансом клюёт старая сырая рыба (пасхалка). */
    public static final TagKey<Item> OLD_FISH_BAITS = item("baits/old_fish");

    /** Улов, который считается сокровищем (тратит 0,5 очка мусора чанка, прочий неживой улов — 0,1). */
    public static final TagKey<Item> FISHING_TREASURE = item("fishing_treasure");

    /** Рыба из пустоты Края. */
    public static final TagKey<Item> VOID_FISH = item("void_fish");
    /** Ножи (для разделки): ножи Farmer's Delight и, как запасной вариант, мечи. */
    public static final TagKey<Item> KNIVES = item("knives");

    /** Зажигалки для сигарет (в левой руке): огниво. */
    public static final TagKey<Item> LIGHTERS = item("lighters");

    /** Блоки сложной формы (воронка, котёл, компостер, кафедра, наковальня), по которым жуки ползают, как по целому кубу. */
    public static final TagKey<net.minecraft.world.level.block.Block> BEETLE_FULL_BLOCKS = TagKey.create(Registries.BLOCK,
            ResourceLocation.fromNamespaceAndPath(NewFishing.MODID, "beetle_full_blocks"));

    /** Блоки, от которых убегают зомби (череп скелета-иссушителя). */
    public static final TagKey<net.minecraft.world.level.block.Block> ZOMBIE_FEAR = TagKey.create(Registries.BLOCK,
            ResourceLocation.fromNamespaceAndPath(NewFishing.MODID, "zombie_fear"));

    /** Палки: ими выковыривают жуков и личинок из выеденных брёвен. */
    public static final TagKey<Item> POKING_STICKS = item("poking_sticks");

    private static TagKey<Item> item(String name) {
        return TagKey.create(Registries.ITEM, ResourceLocation.fromNamespaceAndPath(NewFishing.MODID, name));
    }

    private static TagKey<net.minecraft.world.level.biome.Biome> biome(String name) {
        return TagKey.create(Registries.BIOME, ResourceLocation.fromNamespaceAndPath(NewFishing.MODID, name));
    }

    private ModTags() {}

    /** Из чего могут быть дно и стенки бассейна для разведения рыбы. */
    public static final TagKey<net.minecraft.world.level.block.Block> POOL_LINING = TagKey.create(net.minecraft.core.registries.Registries.BLOCK,
            net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(com.sinscold.newfishing.NewFishing.MODID, "pool_lining"));
}
