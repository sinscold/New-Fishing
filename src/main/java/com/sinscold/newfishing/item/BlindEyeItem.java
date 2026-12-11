package com.sinscold.newfishing.item;

import com.mojang.datafixers.util.Pair;
import com.sinscold.newfishing.entity.BlindEye;
import com.sinscold.newfishing.registry.ModEntities;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.BuiltinStructures;
import net.minecraft.world.phys.Vec3;

/**
 * Слепое око: ПКМ запускает его. В Верхнем мире оно ведёт к ближайшему древнему городу, в Крае — к ближайшему городу Края;
 * в других измерениях, если город не найден или он ближе 20 блоков, око «потеряно» (см. BlindEye).
 */
public class BlindEyeItem extends Item {
    /** Радиус поиска в чанках, как у карт сокровищ. */
    private static final int SEARCH_RADIUS = 100;

    public BlindEyeItem(Properties properties) {
        super(properties);
    }

    /** Ближайший город для этого измерения или null (другие измерения, город не найден). */
    private static BlockPos locate(ServerLevel level, BlockPos from) {
        ResourceKey<Structure> key;
        if (level.dimension() == Level.OVERWORLD) {
            key = BuiltinStructures.ANCIENT_CITY;
        } else if (level.dimension() == Level.END) {
            key = BuiltinStructures.END_CITY;
        } else {
            return null;
        }
        Holder<Structure> structure = level.registryAccess().registryOrThrow(Registries.STRUCTURE).getHolder(key).orElse(null);
        if (structure == null) return null;
        Pair<BlockPos, Holder<Structure>> found = level.getChunkSource().getGenerator()
                .findNearestMapStructure(level, HolderSet.direct(structure), from, SEARCH_RADIUS, false);
        return found == null ? null : found.getFirst();
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (level instanceof ServerLevel server) {
            BlindEye eye = new BlindEye(ModEntities.BLIND_EYE.get(), level);
            Vec3 look = player.getLookAngle();
            eye.setPos(player.getX() + look.x * 1.5, player.getEyeY() - 0.2 + look.y * 1.5, player.getZ() + look.z * 1.5);
            BlockPos target = locate(server, player.blockPosition());
            if (target == null) {
                eye.setLost();
            } else {
                double dx = target.getX() + 0.5 - eye.getX();
                double dz = target.getZ() + 0.5 - eye.getZ();
                // око указывает, только пока цель дальше двух длин перелёта; ближе (оно прошло бы половину пути и больше) — потеряно
                if (Math.sqrt(dx * dx + dz * dz) <= BlindEye.FLIGHT * 2.0) {
                    eye.setLost();
                } else {
                    eye.setDirection(dx, dz);
                }
            }
            level.addFreshEntity(eye);
            level.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.ENDER_EYE_LAUNCH, SoundSource.NEUTRAL, 0.5F,
                    0.4F / (level.getRandom().nextFloat() * 0.4F + 0.8F));
            if (!player.getAbilities().instabuild) {
                stack.shrink(1);
            }
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide());
    }
}
