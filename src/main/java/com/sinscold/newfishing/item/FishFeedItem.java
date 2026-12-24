package com.sinscold.newfishing.item;

import com.sinscold.newfishing.world.FishWaters;
import com.sinscold.newfishing.world.PoolScan;

import net.minecraft.core.BlockPos;
import net.minecraft.core.dispenser.BlockSource;
import net.minecraft.core.dispenser.OptionalDispenseItemBehavior;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.stats.Stats;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemUtils;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.DispenserBlock;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;

/** Ведро с прикормкой: ПКМ по воде бассейна кормит рыбу на игровой день, ведро остаётся. Работает и из раздатчика. */
public class FishFeedItem extends Item {
    public FishFeedItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        BlockHitResult hit = getPlayerPOVHitResult(level, player, ClipContext.Fluid.ANY);
        if (hit.getType() != HitResult.Type.BLOCK || !level.getFluidState(hit.getBlockPos()).is(net.minecraft.tags.FluidTags.WATER)) {
            return InteractionResultHolder.pass(stack);
        }
        if (!(level instanceof ServerLevel server)) return InteractionResultHolder.success(stack);
        PoolScan[] scan = new PoolScan[1];
        FishWaters.Feeding result = FishWaters.feed(server, hit.getBlockPos(), s -> scan[0] = s);
        if (result != FishWaters.Feeding.FED) {
            player.displayClientMessage(switch (result) {
                case STILL_FED -> Component.translatable("message.newfishing.still_fed");
                case NO_FISH -> Component.translatable("message.newfishing.nobody_to_feed");
                default -> describe(scan[0]);
            }, true);
            return InteractionResultHolder.fail(stack);
        }
        player.awardStat(Stats.ITEM_USED.get(this));
        return InteractionResultHolder.consume(ItemUtils.createFilledResult(stack, player, new ItemStack(Items.BUCKET)));
    }

    /** Почему это не бассейн, с координатами лишнего блока. */
    public static Component describe(PoolScan scan) {
        String key = "message.newfishing.pool." + scan.result().name().toLowerCase(java.util.Locale.ROOT);
        BlockPos at = scan.where();
        return Component.translatable(key, at.getX(), at.getY(), at.getZ());
    }

    /** Раздатчик сыплет корм в воду перед собой (или на блок ниже). Рыба ещё сыта — ведро остаётся полным. */
    public static class DispenseBehavior extends OptionalDispenseItemBehavior {
        @Override
        protected ItemStack execute(BlockSource source, ItemStack stack) {
            BlockPos front = source.pos().relative(source.state().getValue(DispenserBlock.FACING));
            BlockPos water = PoolScan.isWater(source.level(), front) ? front : front.below();
            this.setSuccess(FishWaters.feed(source.level(), water, s -> { }) == FishWaters.Feeding.FED);
            return this.isSuccess() ? this.consumeWithRemainder(source, stack, new ItemStack(Items.BUCKET)) : stack;
        }
    }
}
