package com.sinscold.newfishing.event;

import com.sinscold.newfishing.NewFishing;
import com.sinscold.newfishing.entity.Beetle;

import com.sinscold.newfishing.block.BuriedBeetleSandBlock;
import com.sinscold.newfishing.item.CapturedMobs;
import com.sinscold.newfishing.registry.ModBlocks;
import com.sinscold.newfishing.registry.ModEntities;
import com.sinscold.newfishing.registry.ModItems;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.animal.Cat;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.living.LivingEntityUseItemEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingEvent;

/** Прыжок игрока стряхивает жуков, севших на его хитбокс (по событию, без проверок каждый тик). */
@EventBusSubscriber(modid = NewFishing.MODID)
public final class BeetleEvents {
    @SubscribeEvent
    public static void onJump(LivingEvent.LivingJumpEvent event) {
        if (!(event.getEntity() instanceof Player player) || player.level().isClientSide) return;
        for (Beetle beetle : player.level().getEntitiesOfClass(Beetle.class, player.getBoundingBox().inflate(0.6))) {
            beetle.shakeOff(player);
        }
    }

    /** Кошки охотятся на жуков (жуки их боятся, см. Beetle.scanCats). */
    @SubscribeEvent
    public static void onJoin(EntityJoinLevelEvent event) {
        if (event.getLevel().isClientSide) return;
        if (event.getEntity() instanceof Cat cat) {
            cat.targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(cat, Beetle.class, true));
        } else if (event.getEntity() instanceof net.minecraft.world.entity.animal.IronGolem || event.getEntity() instanceof net.minecraft.world.entity.animal.SnowGolem) {
            net.minecraft.world.entity.Mob golem = (net.minecraft.world.entity.Mob) event.getEntity(); // големы нападают на жуков-убийц
            golem.targetSelector.addGoal(3, new NearestAttackableTargetGoal<>(golem, Beetle.class, 10, true, false, e -> e instanceof Beetle b && b.isKiller()));
        }
    }

    /** Кистью песок с личинкой или жуком очищается примерно за 1,5 секунды: личинка возвращается предметом, жук-убийца попадает в инвентарь пойманным. */
    @SubscribeEvent
    public static void onBrush(LivingEntityUseItemEvent.Tick event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || !event.getItem().is(Items.BRUSH)) return;
        if (200 - event.getDuration() < 30) return;
        HitResult hit = player.pick(player.blockInteractionRange(), 1.0F, false);
        if (!(hit instanceof BlockHitResult block) || hit.getType() != HitResult.Type.BLOCK) return;
        BlockPos pos = block.getBlockPos();
        BlockState state = player.serverLevel().getBlockState(pos);
        if (!(state.getBlock() instanceof BuriedBeetleSandBlock)) return;
        player.serverLevel().setBlock(pos, BuriedBeetleSandBlock.plainOf(state), 3);
        ItemStack reward = state.getValue(BuriedBeetleSandBlock.LARVA)
                ? new ItemStack(ModItems.FAT_GRUB.get())
                : CapturedMobs.plain(ModEntities.KILLER_BEETLE.get(), null);
        if (!player.getInventory().add(reward)) player.drop(reward, false);
        player.serverLevel().playSound(null, pos, SoundEvents.BRUSH_SAND_COMPLETED, SoundSource.BLOCKS, 1.0F, 1.0F);
        event.getItem().hurtAndBreak(1, player, net.minecraft.world.entity.LivingEntity.getSlotForHand(player.getUsedItemHand()));
        player.stopUsingItem();
    }

    private BeetleEvents() {}
}
