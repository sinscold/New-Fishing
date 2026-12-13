package com.sinscold.newfishing.item;

import java.util.function.Supplier;

import com.sinscold.newfishing.entity.Beetle;

import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.gameevent.GameEvent;
import net.neoforged.neoforge.common.DeferredSpawnEggItem;

/** Яйцо жука: жук появляется на той грани блока, на которую смотрит игрок (брюхом к блоку), а не просто в клетке рядом. */
public class BeetleSpawnEggItem extends DeferredSpawnEggItem {
    private final Supplier<? extends EntityType<? extends Beetle>> beetleType;

    public BeetleSpawnEggItem(Supplier<? extends EntityType<? extends Beetle>> type, int primary, int secondary, Properties properties) {
        super(type, primary, secondary, properties);
        this.beetleType = type;
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        if (!(context.getLevel() instanceof ServerLevel level)) return InteractionResult.SUCCESS;
        if (level.getBlockState(context.getClickedPos()).is(net.minecraft.world.level.block.Blocks.SPAWNER)) return super.useOn(context);
        Beetle beetle = beetleType.get().create(level);
        if (beetle == null) return InteractionResult.FAIL;
        ItemStack stack = context.getItemInHand();
        if (stack.has(DataComponents.CUSTOM_NAME)) beetle.setCustomName(stack.get(DataComponents.CUSTOM_NAME));
        beetle.placeOnFace(context.getClickedPos(), context.getClickedFace(), context.getClickLocation());
        level.addFreshEntity(beetle);
        level.gameEvent(context.getPlayer(), GameEvent.ENTITY_PLACE, context.getClickedPos());
        stack.consume(1, context.getPlayer());
        return InteractionResult.CONSUME;
    }
}
