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
        if (nearVillage(level, origin)) return false; // у деревень таких куч нет
        int wanted = 4 + random.nextInt(2);
        int placed = 0;
        for (int i = 0; i < 14 && placed < wanted; i++) {
            int x = origin.getX() + random.nextInt(5) - 2;
            int z = origin.getZ() + random.nextInt(5) - 2;
            BlockPos pos = new BlockPos(x, level.getHeight(Heightmap.Types.WORLD_SURFACE_WG, x, z) - 1, z);
            BlockState state = level.getBlockState(pos);
            if (state.is(Blocks.SAND) || state.is(Blocks.RED_SAND)) {
                Block buried = (state.is(Blocks.RED_SAND) ? ModBlocks.BURIED_BEETLE_RED_SAND : ModBlocks.BURIED_BEETLE_SAND).get();
                level.setBlock(pos, buried.defaultBlockState(), Block.UPDATE_CLIENTS);
                level.scheduleTick(pos, buried, 10 + random.nextInt(10)); // при генерации onPlace не вызывается
                placed++;
            }
        }
        if (placed > 0) { // до двух мёртвых кустов на соседних блоках песка
            int bushes = 1 + random.nextInt(2);
            for (int i = 0; i < 16 && bushes > 0; i++) {
                int x = origin.getX() + random.nextInt(9) - 4;
                int z = origin.getZ() + random.nextInt(9) - 4;
                BlockPos pos = new BlockPos(x, level.getHeight(Heightmap.Types.WORLD_SURFACE_WG, x, z) - 1, z);
                BlockState below = level.getBlockState(pos);
                if ((below.is(Blocks.SAND) || below.is(Blocks.RED_SAND)) && level.getBlockState(pos.above()).isAir()) {
                    level.setBlock(pos.above(), Blocks.DEAD_BUSH.defaultBlockState(), Block.UPDATE_CLIENTS);
                    bushes--;
                }
            }
        }
        return placed > 0;
    }

    /** Деревня в пределах ~48 блоков (проверка сеткой точек по частям структуры). */
    private static boolean nearVillage(WorldGenLevel level, BlockPos origin) {
        // менеджер структур привязан к региону генерации, иначе обращение к полному миру может зависнуть в потоке генерации
        net.minecraft.world.level.StructureManager manager = level.getLevel().structureManager();
        if (level instanceof net.minecraft.server.level.WorldGenRegion region) manager = manager.forWorldGenRegion(region);
        for (int dx = -16; dx <= 16; dx += 16) {
            for (int dz = -16; dz <= 16; dz += 16) {
                if (manager.getStructureWithPieceAt(origin.offset(dx, 0, dz), net.minecraft.tags.StructureTags.VILLAGE).isValid()) return true;
            }
        }
        return false;
    }
}
