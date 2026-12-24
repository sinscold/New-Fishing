package com.sinscold.newfishing.registry;

import com.sinscold.newfishing.NewFishing;
import com.sinscold.newfishing.block.CrateBlock;

import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class ModBlocks {
    public static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(NewFishing.MODID);

    public static final DeferredBlock<CrateBlock> WATER_CRATE = BLOCKS.register("water_crate",
            () -> new CrateBlock(BlockBehaviour.Properties.of().mapColor(MapColor.WOOD).strength(1.0F).sound(SoundType.WOOD).noOcclusion(), "water_crate"));
    public static final DeferredBlock<CrateBlock> LAVA_CRATE = BLOCKS.register("lava_crate",
            () -> new CrateBlock(BlockBehaviour.Properties.of().mapColor(MapColor.NETHER).strength(1.0F).sound(SoundType.NETHER_BRICKS).noOcclusion(), "lava_crate"));

    /** Новогодний подарок: ящик с таблицей chests/gift_crate.json (вылавливается в период ивента вместо водяного ящика). */
    public static final DeferredBlock<CrateBlock> GIFT_CRATE = BLOCKS.register("gift_crate",
            () -> new CrateBlock(BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_RED).strength(1.0F).sound(SoundType.WOOD).noOcclusion(), "gift_crate"));

    /** Новогодний венок (настенный). */
    public static final DeferredBlock<com.sinscold.newfishing.block.WreathBlock> WREATH = BLOCKS.register("wreath",
            () -> new com.sinscold.newfishing.block.WreathBlock(BlockBehaviour.Properties.of().mapColor(MapColor.PLANT).strength(0.2F)
                    .sound(SoundType.AZALEA_LEAVES).noCollission().noOcclusion().pushReaction(net.minecraft.world.level.material.PushReaction.DESTROY)));

    public static final DeferredBlock<com.sinscold.newfishing.block.BeerCrateBlock> BEER_CRATE = BLOCKS.register("beer_crate",
            () -> new com.sinscold.newfishing.block.BeerCrateBlock(BlockBehaviour.Properties.of().mapColor(MapColor.WOOD).strength(0.5F).sound(SoundType.WOOD).noOcclusion()));

    /** Трёхлистный клевер (луга): части как у розовых лепестков, иногда одна из них четырёхлистная. */
    public static final DeferredBlock<com.sinscold.newfishing.block.CloverBlock> CLOVER = BLOCKS.register("clover",
            () -> new com.sinscold.newfishing.block.CloverBlock(BlockBehaviour.Properties.ofFullCopy(net.minecraft.world.level.block.Blocks.PINK_PETALS)));

    /** Выеденные брёвна (жаркие биомы): сломав, получаешь жука. */
    public static final DeferredBlock<com.sinscold.newfishing.block.EatenLogBlock> EATEN_OAK_LOG = eatenLog("eaten_oak_log", net.minecraft.world.level.block.Blocks.OAK_LOG);
    public static final DeferredBlock<com.sinscold.newfishing.block.EatenLogBlock> EATEN_ACACIA_LOG = eatenLog("eaten_acacia_log", net.minecraft.world.level.block.Blocks.ACACIA_LOG);
    public static final DeferredBlock<com.sinscold.newfishing.block.EatenLogBlock> EATEN_JUNGLE_LOG = eatenLog("eaten_jungle_log", net.minecraft.world.level.block.Blocks.JUNGLE_LOG);

    private static DeferredBlock<com.sinscold.newfishing.block.EatenLogBlock> eatenLog(String name, net.minecraft.world.level.block.Block base) {
        return BLOCKS.register(name, () -> new com.sinscold.newfishing.block.EatenLogBlock(
                BlockBehaviour.Properties.ofFullCopy(base).strength(1.5F)));
    }

    /** Песок, в котором зарылся жук-убийца (выглядит как подозрительный песок): жук выпрыгивает на проходящего рядом. */
    public static final DeferredBlock<com.sinscold.newfishing.block.BuriedBeetleSandBlock> BURIED_BEETLE_SAND = BLOCKS.register("buried_beetle_sand",
            () -> new com.sinscold.newfishing.block.BuriedBeetleSandBlock(BlockBehaviour.Properties.ofFullCopy(net.minecraft.world.level.block.Blocks.SUSPICIOUS_SAND), false));

    /** То же для красного песка (выглядит как «подозрительный красный песок», рассыпается в красный песок). */
    public static final DeferredBlock<com.sinscold.newfishing.block.BuriedBeetleSandBlock> BURIED_BEETLE_RED_SAND = BLOCKS.register("buried_beetle_red_sand",
            () -> new com.sinscold.newfishing.block.BuriedBeetleSandBlock(BlockBehaviour.Properties.ofFullCopy(net.minecraft.world.level.block.Blocks.SUSPICIOUS_SAND)
                    .mapColor(net.minecraft.world.level.material.MapColor.COLOR_ORANGE), true));

    /** Смотритель: сигнал компаратору по числу рыбы в чанке. */
    public static final DeferredBlock<com.sinscold.newfishing.block.OverseerBlock> OVERSEER = BLOCKS.register("overseer",
            () -> new com.sinscold.newfishing.block.OverseerBlock(BlockBehaviour.Properties.of().mapColor(MapColor.STONE).strength(3.0F).requiresCorrectToolForDrops().sound(SoundType.STONE)));

    private ModBlocks() {}
}
