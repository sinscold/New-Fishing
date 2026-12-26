package com.sinscold.newfishing.registry;

import com.sinscold.newfishing.NewFishing;
import com.sinscold.newfishing.item.BlindEyeItem;
import com.sinscold.newfishing.item.VoidPikeFilletItem;

import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Rarity;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

/** Все предметы мода. Этап 1: только простые предметы, логика (кейсы, удочка) придёт позже. */
public final class ModItems {
    public static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(NewFishing.MODID);

    // --- Сумка для наживки (пояс Curios): предмет есть, только если установлен Curios ---
    public static final DeferredItem<Item> BAIT_BAG = net.neoforged.fml.ModList.get() != null && net.neoforged.fml.ModList.get().isLoaded("curios")
            ? ITEMS.register("bait_bag", () -> new com.sinscold.newfishing.item.BaitBagItem(new Item.Properties().stacksTo(1)))
            : null;

    // --- Рыбы из лавы (не горят: их вылавливают из лавы) ---
    public static final DeferredItem<Item> LAVACARP = ITEMS.registerSimpleItem("lavacarp",
            new Item.Properties().fireResistant());
    public static final DeferredItem<Item> OBSIDIAN_CATFISH = ITEMS.registerSimpleItem("obsidian_catfish",
            new Item.Properties().fireResistant());

    // --- Филе сома (разделка ножом — этап 6; пока еда, решение можно поменять) ---
    public static final DeferredItem<Item> OBSIDIAN_CATFISH_FILLET = ITEMS.registerSimpleItem("obsidian_catfish_fillet",
            new Item.Properties().fireResistant()
                    .food(new FoodProperties.Builder().nutrition(2).saturationModifier(0.1f).build())); // как сырая треска
    public static final DeferredItem<Item> COOKED_OBSIDIAN_CATFISH_FILLET = ITEMS.registerSimpleItem("cooked_obsidian_catfish_fillet",
            new Item.Properties().fireResistant()
                    .food(new FoodProperties.Builder().nutrition(5).saturationModifier(0.6f).build())); // как жареная треска

    // --- Пасхалка: та самая рыба, которая была в игре до трески и лосося (редко ловится на червяка, жарится, еда крестьян) ---
    public static final DeferredItem<Item> OLD_FISH = ITEMS.registerSimpleItem("old_fish",
            new Item.Properties().food(new FoodProperties.Builder().nutrition(2).saturationModifier(0.1f).build()));
    public static final DeferredItem<Item> COOKED_OLD_FISH = ITEMS.registerSimpleItem("cooked_old_fish",
            new Item.Properties().food(new FoodProperties.Builder().nutrition(5).saturationModifier(0.6f).build()));

    // --- Спрут: ловится и падает с убитых спрутов вместо чернильных мешков; ножом — мясо и мешки, мясо жарится ---
    public static final DeferredItem<Item> SQUID = ITEMS.registerSimpleItem("squid");
    public static final DeferredItem<Item> SQUID_MEAT = ITEMS.registerSimpleItem("squid_meat",
            new Item.Properties().food(new FoodProperties.Builder().nutrition(2).saturationModifier(0.1f).build()));
    public static final DeferredItem<Item> COOKED_SQUID_MEAT = ITEMS.registerSimpleItem("cooked_squid_meat",
            new Item.Properties().food(new FoodProperties.Builder().nutrition(5).saturationModifier(0.6f).build()));

    // --- Гарпун: стреляет снарядом на цепи и подтягивает цель; падает только с утопленника с гарпуном ---
    public static final DeferredItem<Item> HARPOON = ITEMS.register("harpoon",
            () -> new com.sinscold.newfishing.item.HarpoonItem(new Item.Properties().durability(250).rarity(Rarity.RARE)));

    // --- Разведение рыбы: прикормка для бассейна и Смотритель (скрыт: его роль у наблюдателя, см. ObserverFish) ---
    public static final DeferredItem<Item> FISH_FEED_BUCKET = ITEMS.register("fish_feed_bucket",
            () -> new com.sinscold.newfishing.item.FishFeedItem(new Item.Properties().stacksTo(1).craftRemainder(net.minecraft.world.item.Items.BUCKET)));
    public static final DeferredItem<BlockItem> OVERSEER = ITEMS.registerSimpleBlockItem("overseer", ModBlocks.OVERSEER);

    // --- Морской ёж (ловится в тёплом океане) и наживка из него ---
    public static final DeferredItem<Item> SEA_URCHIN = ITEMS.registerSimpleItem("sea_urchin");
    public static final DeferredItem<Item> URCHIN_PULP = ITEMS.registerSimpleItem("urchin_pulp",
            new Item.Properties().food(new FoodProperties.Builder().nutrition(2).saturationModifier(0.75f).fast().build()));

    // --- Устрица (коралловый риф, пляж, пустыня): разделывается на мясо мидии, иногда с жемчугом ---
    public static final DeferredItem<Item> OYSTER = ITEMS.registerSimpleItem("oyster");
    public static final DeferredItem<Item> MUSSEL_MEAT = ITEMS.registerSimpleItem("mussel_meat",
            new Item.Properties().food(new FoodProperties.Builder().nutrition(2).saturationModifier(0.2f).build()));
    /** Жемчуг трёх видов (из устрицы: белый 10%, чёрный 5%, розовый 1%): для зелья удачи и перламутровых крючков. */
    public static final DeferredItem<Item> WHITE_PEARL = ITEMS.registerSimpleItem("white_pearl",
            new Item.Properties().rarity(Rarity.UNCOMMON));
    public static final DeferredItem<Item> BLACK_PEARL = ITEMS.registerSimpleItem("black_pearl",
            new Item.Properties().rarity(Rarity.RARE));
    public static final DeferredItem<Item> PINK_PEARL = ITEMS.registerSimpleItem("pink_pearl",
            new Item.Properties().rarity(Rarity.EPIC));

    // --- Рыба пустоты Края (ловится на фантомную леску) ---
    public static final DeferredItem<Item> PHANTOM_RAY = ITEMS.registerSimpleItem("phantom_ray");
    public static final DeferredItem<Item> VOID_PIKE = ITEMS.registerSimpleItem("void_pike");
    public static final DeferredItem<Item> VOID_PIKE_FILLET = ITEMS.register("void_pike_fillet",
            () -> new VoidPikeFilletItem(new Item.Properties().food(new FoodProperties.Builder().nutrition(8).saturationModifier(0.8f).alwaysEdible().build())));
    public static final DeferredItem<Item> VOID_PIKE_GUTS = ITEMS.registerSimpleItem("void_pike_guts");

    // --- Край ---
    public static final DeferredItem<Item> BLIND_EYE = ITEMS.register("blind_eye", () -> new BlindEyeItem(new Item.Properties()));
    /** Эндер-поплавок (слепое око + обычный крючок). Назначение уточняется (вопрос 26). */
    public static final DeferredItem<Item> ENDER_HOOK = ITEMS.registerSimpleItem("ender_hook");

    // --- Детали удочки (механика установки — этап 2) ---
    public static final DeferredItem<Item> FISHING_LINE = ITEMS.registerSimpleItem("fishing_line");
    public static final DeferredItem<Item> FISHING_HOOK = ITEMS.registerSimpleItem("fishing_hook");

    // --- Новогодние предметы (подарки): еда и рескины лески и крючка ---
    public static final DeferredItem<Item> CANDY_CANE = ITEMS.registerSimpleItem("candy_cane",
            new Item.Properties().food(new FoodProperties.Builder().nutrition(3).saturationModifier(0.3f).fast().build()));
    public static final DeferredItem<Item> GINGERBREAD_MAN = ITEMS.registerSimpleItem("gingerbread_man",
            new Item.Properties().food(new FoodProperties.Builder().nutrition(5).saturationModifier(0.5f).build()));
    /** Горячее молоко: печь из ведра молока (4 шт.), 2 сытости и 6 насыщения, «Комфорт» FD. */
    public static final DeferredItem<Item> HOT_MILK = ITEMS.register("hot_milk",
            () -> new com.sinscold.newfishing.item.HotMilkItem(new Item.Properties().stacksTo(16)
                    .food(new FoodProperties.Builder().nutrition(2).saturationModifier(1.5f).alwaysEdible().build())));
    /** Гирляндовая леска: рескин обычной лески (свойства те же), редкая. */
    public static final DeferredItem<Item> GARLAND_LINE = ITEMS.registerSimpleItem("garland_line",
            new Item.Properties().rarity(Rarity.RARE));
    /** Ёлочная игрушка: рескин обычного крючка (свойства те же, поплавок рисуется шаром), редкая. */
    public static final DeferredItem<Item> ORNAMENT_HOOK = ITEMS.registerSimpleItem("ornament_hook",
            new Item.Properties().rarity(Rarity.RARE));
    public static final DeferredItem<Item> NETHERITE_HOOK = ITEMS.registerSimpleItem("netherite_hook",
            new Item.Properties().fireResistant().rarity(Rarity.UNCOMMON));
    /** Перламутровые крючки: сила рыбалки 2, эффект «Удача» на рыбалке сильнее на 15% / 30% / 50%. */
    public static final DeferredItem<Item> WHITE_PEARL_HOOK = ITEMS.registerSimpleItem("white_pearl_hook",
            new Item.Properties().rarity(Rarity.UNCOMMON));
    public static final DeferredItem<Item> BLACK_PEARL_HOOK = ITEMS.registerSimpleItem("black_pearl_hook",
            new Item.Properties().rarity(Rarity.RARE));
    public static final DeferredItem<Item> PINK_PEARL_HOOK = ITEMS.registerSimpleItem("pink_pearl_hook",
            new Item.Properties().rarity(Rarity.EPIC));
    /** Механический поплавок (эндер-поплавок + редстоун + редстоуновый факел): обязателен для железной удочки с приводом. */
    public static final DeferredItem<Item> MECHANICAL_HOOK = ITEMS.registerSimpleItem("mechanical_hook",
            new Item.Properties().rarity(Rarity.UNCOMMON));
    /** Железная удочка с приводом: рыбачит только в раздатчике (AutoFishingHook), нерушимая, не зачаровывается. */
    public static final DeferredItem<Item> IRON_FISHING_ROD = ITEMS.register("iron_fishing_rod",
            () -> new com.sinscold.newfishing.item.IronFishingRodItem(new Item.Properties().stacksTo(1).fireResistant()
                    // нерушимая (прочности нет вовсе, поэтому и чарами не улучшается), урон в руке 3: база игрока 1 + 2
                    .attributes(net.minecraft.world.item.component.ItemAttributeModifiers.builder()
                            .add(net.minecraft.world.entity.ai.attributes.Attributes.ATTACK_DAMAGE,
                                    new net.minecraft.world.entity.ai.attributes.AttributeModifier(net.minecraft.resources.ResourceLocation.withDefaultNamespace("base_attack_damage"),
                                            2.0, net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.ADD_VALUE),
                                    net.minecraft.world.entity.EquipmentSlotGroup.MAINHAND)
                            .add(net.minecraft.world.entity.ai.attributes.Attributes.ATTACK_SPEED,
                                    new net.minecraft.world.entity.ai.attributes.AttributeModifier(net.minecraft.resources.ResourceLocation.withDefaultNamespace("base_attack_speed"),
                                            -2.4, net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.ADD_VALUE),
                                    net.minecraft.world.entity.EquipmentSlotGroup.MAINHAND)
                            .build())));
    public static final DeferredItem<Item> PHANTOM_LINE = ITEMS.registerSimpleItem("phantom_line");
    public static final DeferredItem<Item> NETHERITE_LINE = ITEMS.registerSimpleItem("netherite_line",
            new Item.Properties().fireResistant().rarity(Rarity.UNCOMMON));

    // --- Наживка (слот наживки удочки) ---
    public static final DeferredItem<Item> BEGINNER_BAIT = ITEMS.registerSimpleItem("beginner_bait");
    public static final DeferredItem<Item> AMATEUR_BAIT = ITEMS.registerSimpleItem("amateur_bait");
    public static final DeferredItem<Item> PRO_BAIT = ITEMS.registerSimpleItem("pro_bait",
            new Item.Properties().rarity(Rarity.UNCOMMON));
    /** Личинка (подзол, 20%) и червяк (земля 5%, дёрн 10%) выкапываются лопатой; жук из выеденных брёвен в жарких биомах. */
    public static final DeferredItem<Item> FAT_GRUB = ITEMS.register("fat_grub", () -> new com.sinscold.newfishing.item.FatGrubItem(new Item.Properties()
            .food(new FoodProperties.Builder().nutrition(2).saturationModifier(0.1f).fast().build())));
    public static final DeferredItem<Item> WORM = ITEMS.registerSimpleItem("worm");
    public static final DeferredItem<net.minecraft.world.item.BlockItem> BURIED_BEETLE_SAND = ITEMS.registerSimpleBlockItem("buried_beetle_sand", ModBlocks.BURIED_BEETLE_SAND);
    public static final DeferredItem<net.minecraft.world.item.BlockItem> BURIED_BEETLE_RED_SAND = ITEMS.registerSimpleBlockItem("buried_beetle_red_sand", ModBlocks.BURIED_BEETLE_RED_SAND);

    /** Яйца призыва жука и жука-убийцы (прежний предмет «жук» заменён существом). */
    public static final DeferredItem<net.neoforged.neoforge.common.DeferredSpawnEggItem> BEETLE_SPAWN_EGG = ITEMS.register("beetle_spawn_egg",
            () -> new com.sinscold.newfishing.item.BeetleSpawnEggItem(ModEntities.BEETLE, 0x4F8F2F, 0xB6E04C, new Item.Properties()));
    public static final DeferredItem<net.neoforged.neoforge.common.DeferredSpawnEggItem> KILLER_BEETLE_SPAWN_EGG = ITEMS.register("killer_beetle_spawn_egg",
            () -> new com.sinscold.newfishing.item.BeetleSpawnEggItem(ModEntities.KILLER_BEETLE, 0x2B1F1F, 0xB02020, new Item.Properties()));

    // --- Блоки с наживкой ---
    // --- Клевер и вещи, приносящие везение (мешочек безделушек) ---
    public static final DeferredItem<BlockItem> CLOVER = ITEMS.registerSimpleBlockItem("clover", ModBlocks.CLOVER);
    public static final DeferredItem<Item> FOUR_LEAF_CLOVER = ITEMS.register("four_leaf_clover",
            () -> new com.sinscold.newfishing.item.FourLeafCloverItem(ModBlocks.CLOVER.get(), new Item.Properties().rarity(Rarity.RARE)));
    /** Подковка: сокровище данжей и деревень (1 к 50). */
    public static final DeferredItem<Item> HORSESHOE = ITEMS.registerSimpleItem("horseshoe",
            new Item.Properties().stacksTo(16).rarity(Rarity.UNCOMMON));
    /** Набор подков для лошади (4 подковки): броня лошади без защиты, +25% к скорости. */
    public static final DeferredItem<Item> HORSESHOE_ARMOR = ITEMS.register("horseshoe_armor",
            () -> new net.minecraft.world.item.AnimalArmorItem(ModArmorMaterials.HORSESHOES, net.minecraft.world.item.AnimalArmorItem.BodyType.EQUESTRIAN,
                    false, new Item.Properties().stacksTo(1).rarity(Rarity.UNCOMMON)));
    /** Мешочек безделушек (пояс Curios): предмет есть, только если установлен Curios. */
    public static final DeferredItem<Item> TRINKET_POUCH = net.neoforged.fml.ModList.get() != null && net.neoforged.fml.ModList.get().isLoaded("curios")
            ? ITEMS.register("trinket_pouch", () -> new com.sinscold.newfishing.item.TrinketPouchItem(new Item.Properties().stacksTo(1)
                    .component(net.minecraft.core.component.DataComponents.BUNDLE_CONTENTS, net.minecraft.world.item.component.BundleContents.EMPTY)))
            : null;

    public static final DeferredItem<BlockItem> EATEN_OAK_LOG = ITEMS.registerSimpleBlockItem("eaten_oak_log", ModBlocks.EATEN_OAK_LOG);
    public static final DeferredItem<BlockItem> EATEN_ACACIA_LOG = ITEMS.registerSimpleBlockItem("eaten_acacia_log", ModBlocks.EATEN_ACACIA_LOG);
    public static final DeferredItem<BlockItem> EATEN_JUNGLE_LOG = ITEMS.registerSimpleBlockItem("eaten_jungle_log", ModBlocks.EATEN_JUNGLE_LOG);

    // --- Материалы для лески (рецепты в recipe/ и data/newfishing/recipe/) ---
    public static final DeferredItem<Item> GOLD_STRING = ITEMS.registerSimpleItem("gold_string");
    public static final DeferredItem<Item> NETHERITE_DUST = ITEMS.registerSimpleItem("netherite_dust",
            new Item.Properties().fireResistant());

    // --- Ящики (открытие по ПКМ — этап 5) ---
    public static final DeferredItem<BlockItem> WATER_CRATE = ITEMS.registerSimpleBlockItem("water_crate", ModBlocks.WATER_CRATE,
            new Item.Properties().stacksTo(16));
    public static final DeferredItem<BlockItem> LAVA_CRATE = ITEMS.registerSimpleBlockItem("lava_crate", ModBlocks.LAVA_CRATE,
            new Item.Properties().stacksTo(16).fireResistant());

    /** Новогодний подарок (ящик с таблицей chests/gift_crate.json, не запертый). */
    public static final DeferredItem<BlockItem> GIFT_CRATE = ITEMS.registerSimpleBlockItem("gift_crate", ModBlocks.GIFT_CRATE,
            new Item.Properties().stacksTo(16).rarity(Rarity.UNCOMMON));

    /** Венок на стену, новогодний колпак для питомцев, уродливый свитер для игрока (всё из подарков). */
    public static final DeferredItem<BlockItem> WREATH = ITEMS.registerSimpleBlockItem("wreath", ModBlocks.WREATH,
            new Item.Properties().rarity(Rarity.UNCOMMON));
    public static final DeferredItem<Item> SANTA_HAT = ITEMS.register("santa_hat",
            () -> new net.minecraft.world.item.ArmorItem(ModArmorMaterials.SANTA_HAT, net.minecraft.world.item.ArmorItem.Type.HELMET,
                    new Item.Properties().stacksTo(1).rarity(Rarity.UNCOMMON)
                            .durability(net.minecraft.world.item.ArmorItem.Type.HELMET.getDurability(15))));
    public static final DeferredItem<Item> UGLY_SWEATER = ITEMS.register("ugly_sweater",
            () -> new net.minecraft.world.item.ArmorItem(ModArmorMaterials.UGLY_SWEATER, net.minecraft.world.item.ArmorItem.Type.CHESTPLATE,
                    new Item.Properties().stacksTo(1).rarity(Rarity.RARE)
                            .durability(net.minecraft.world.item.ArmorItem.Type.CHESTPLATE.getDurability(15))));

    /** Карамельная удочка: обычная удочка с custom_model_data 1 (рескин, свойства те же). */
    public static net.minecraft.world.item.ItemStack candyRod() {
        net.minecraft.world.item.ItemStack stack = new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.FISHING_ROD);
        stack.set(net.minecraft.core.component.DataComponents.CUSTOM_MODEL_DATA, new net.minecraft.world.item.component.CustomModelData(1));
        stack.set(net.minecraft.core.component.DataComponents.ITEM_NAME, net.minecraft.network.chat.Component.translatable("item.newfishing.candy_rod"));
        stack.set(net.minecraft.core.component.DataComponents.RARITY, Rarity.RARE);
        return stack;
    }

    /** Запертые ящики: их и вылавливают; замок снимается ПКМ топором после установки. */
    public static final DeferredItem<Item> LOCKED_WATER_CRATE = ITEMS.register("locked_water_crate",
            () -> new com.sinscold.newfishing.item.LockedCrateItem(ModBlocks.WATER_CRATE.get(), new Item.Properties().stacksTo(1)));
    public static final DeferredItem<Item> LOCKED_LAVA_CRATE = ITEMS.register("locked_lava_crate",
            () -> new com.sinscold.newfishing.item.LockedCrateItem(ModBlocks.LAVA_CRATE.get(), new Item.Properties().stacksTo(1).fireResistant()));

    /** Ящик пива (6 бутылок, как торт) и бутылка пива. */
    public static final DeferredItem<BlockItem> BEER_CRATE = ITEMS.registerSimpleBlockItem("beer_crate", ModBlocks.BEER_CRATE,
            new Item.Properties().stacksTo(1));
    public static final DeferredItem<Item> BEER_BOTTLE = ITEMS.register("beer_bottle",
            () -> new com.sinscold.newfishing.item.BeerBottleItem(new Item.Properties().stacksTo(16).craftRemainder(net.minecraft.world.item.Items.GLASS_BOTTLE)
                    .food(new FoodProperties.Builder().nutrition(0).saturationModifier(0.0F).alwaysEdible().build())));

    /** Пачка сигарет (секретный дроп из лавы): как мешок, 20 сигарет. Сигарета: стакаются свежие, надкуренная нет. */
    public static final DeferredItem<Item> CIGARETTE_PACK = ITEMS.register("cigarette_pack",
            () -> new com.sinscold.newfishing.item.CigarettePackItem(new Item.Properties().stacksTo(1).fireResistant()));
    public static final DeferredItem<Item> CIGARETTE = ITEMS.register("cigarette",
            () -> new com.sinscold.newfishing.item.CigaretteItem(new Item.Properties().stacksTo(1)
                    .food(new FoodProperties.Builder().nutrition(0).saturationModifier(0.0F).alwaysEdible().build())));

    /** Сачок: ПКМ по маленькому существу ловит его в предмет «пойманный моб». */
    public static final DeferredItem<Item> BUG_NET = ITEMS.register("bug_net",
            () -> new com.sinscold.newfishing.item.BugNetItem(new Item.Properties().stacksTo(1).durability(128)));
    /** Пойманный моб (один предмет на все виды: данные в компоненте newfishing:captured_mob). Без данных стакается до 16. */
    public static final DeferredItem<Item> CAPTURED_MOB = ITEMS.register("captured_mob",
            () -> new com.sinscold.newfishing.item.CapturedMobItem(new Item.Properties().stacksTo(16)));

    private ModItems() {}
}
