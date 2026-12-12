package com.sinscold.newfishing.world;

import com.mojang.serialization.Codec;
import com.sinscold.newfishing.registry.ModBlocks;

import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;

/** Плоская куча из 4–5 блоков «песка с жуком-убийцей» на поверхности пустыни или пляжа (вместо обычного песка). */
public class BuriedBeetlesFeature extends Feature<NoneFeatureConfiguration> {
    public BuriedBeetlesFeature() {
        super(NoneFeatureConfiguration.CODEC);
    }

    @Override
    public boolean place(FeaturePlaceContext<NoneFeatureConfiguration> context) {
        WorldGenLevel level = context.level();
        RandomSource random = context.random();
        BlockPos origin = context.origin();
        int wanted = 4 + random.nextInt(2);
        int placed = 0;
        for (int i = 0; i < 14 && placed < wanted; i++) {
            int x = origin.getX() + random.nextInt(5) - 2;
            int z = origin.getZ() + random.nextInt(5) - 2;
            BlockPos pos = new BlockPos(x, level.getHeight(Heightmap.Types.WORLD_SURFACE_WG, x, z) - 1, z);
            BlockState state = level.getBlockState(pos);
            if (state.is(Blocks.SAND) || state.is(Blocks.RED_SAND)) {
                Block buried = ModBlocks.BURIED_BEETLE_SAND.get();
                level.setBlock(pos, buried.defaultBlockState(), Block.UPDATE_CLIENTS);
                level.scheduleTick(pos, buried, 10 + random.nextInt(10)); // при генерации onPlace не вызывается
                placed++;
            }
        }
        return placed > 0;
    }
}
