package com.sinscold.newfishing.item;

import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/**
 * Железная удочка с приводом: с рук не рыбачит, работает только в раздатчике (IronRodDispenseBehavior, AutoFishingHook).
 * Детали вкладываются как в обычную удочку (RodModsEvents); в слот наживки помещается целая стопка.
 */
public class IronFishingRodItem extends Item {
    public IronFishingRodItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        if (!level.isClientSide) {
            player.displayClientMessage(Component.translatable("message.newfishing.iron_rod_hands"), true);
        }
        return InteractionResultHolder.fail(player.getItemInHand(hand));
    }
}
