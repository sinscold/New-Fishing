package com.sinscold.newfishing.item;

import java.util.List;

import javax.annotation.Nullable;

import com.sinscold.newfishing.world.FishWaters;
import com.sinscold.newfishing.world.PoolScan;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.dispenser.BlockSource;
import net.minecraft.core.dispenser.OptionalDispenseItemBehavior;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.stats.Stats;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemUtils;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.DispenserBlock;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;

/**
 * Ведро с прикормкой, действует игровой день в чанке, куда высыпано: в бассейне кормит рыбу для разведения, в любой воде
 * приманивает её (клюёт быстрее, сила рыбалки +1). Ведро остаётся. Работает и из раздатчика.
 */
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
        Component message = switch (result) {
            case FED -> fed(server, scan[0]);
            case LURED -> lured(scan[0]);
            case STILL_FED -> Component.translatable("message.newfishing.still_fed");
            case NO_FISH -> Component.translatable("message.newfishing.nobody_to_feed");
            case NO_WATER -> null;
        };
        if (message != null) player.displayClientMessage(message, true);
        if (!result.used()) return InteractionResultHolder.fail(stack);
        player.awardStat(Stats.ITEM_USED.get(this));
        return InteractionResultHolder.consume(ItemUtils.createFilledResult(stack, player, new ItemStack(Items.BUCKET)));
    }

    /** Сколько рыбы в бассейне, сколько поместится (зависит от его размера) и сколько мальков. */
    @Nullable
    private static Component fed(ServerLevel level, PoolScan scan) {
        int[] fish = FishWaters.poolFish(level, scan);
        return fish[1] == 0 ? null : Component.translatable("message.newfishing.pool_fed", fish[0], fish[1], fish[2]);
    }

    /** Рыба приманена; если вода похожа на недостроенный бассейн, ещё и что в нём не так (с координатами лишнего блока). */
    private static Component lured(PoolScan scan) {
        MutableComponent text = Component.translatable("message.newfishing.fish_lured");
        String problem = switch (scan.result()) {
            case NOT_STONE -> "not_stone";
            case NO_GATE -> "no_gate";
            case TOO_SMALL -> "too_small";
            default -> null;
        };
        if (problem == null) return text;
        BlockPos at = scan.where();
        return text.append(" ").append(Component.translatable("message.newfishing.pool." + problem, at.getX(), at.getY(), at.getZ()));
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.empty());
        tooltip.add(Component.translatable("tooltip.newfishing.feed_when_in_water").withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("tooltip.newfishing.bait_points", 1).withStyle(ChatFormatting.DARK_GREEN));
    }

    /** Раздатчик сыплет корм в воду перед собой (или на блок ниже). Рыба ещё сыта — ведро остаётся полным. */
    public static class DispenseBehavior extends OptionalDispenseItemBehavior {
        @Override
        protected ItemStack execute(BlockSource source, ItemStack stack) {
            BlockPos front = source.pos().relative(source.state().getValue(DispenserBlock.FACING));
            BlockPos water = PoolScan.isWater(source.level(), front) ? front : front.below();
            this.setSuccess(FishWaters.feed(source.level(), water, s -> { }).used());
            return this.isSuccess() ? this.consumeWithRemainder(source, stack, new ItemStack(Items.BUCKET)) : stack;
        }
    }
}
