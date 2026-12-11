package com.sinscold.newfishing.item;

import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/** Сачок: ПКМ по маленькому существу (см. CapturedMobs.isCatchable) ловит его в предмет «пойманный моб»; ловит и раздатчик. */
public class BugNetItem extends Item {
    public BugNetItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResult interactLivingEntity(ItemStack stack, Player player, LivingEntity target, InteractionHand hand) {
        if (!CapturedMobs.isCatchable(target)) return InteractionResult.PASS;
        if (player.level().isClientSide) return InteractionResult.SUCCESS;
        ItemStack captured = CapturedMobs.capture(target);
        if (captured.isEmpty()) return InteractionResult.PASS;
        // сначала в инвентарь: выброшенный предмет тут же выпустил бы моба обратно
        if (!player.getInventory().add(captured)) {
            player.displayClientMessage(Component.translatable("message.newfishing.net_inventory_full"), true);
            return InteractionResult.FAIL;
        }
        CapturedMobs.dropLeash(target);
        target.discard();
        player.level().playSound(null, target.getX(), target.getY(), target.getZ(), SoundEvents.ITEM_PICKUP, SoundSource.PLAYERS, 0.8F, 1.2F);
        stack.hurtAndBreak(1, player, net.minecraft.world.entity.LivingEntity.getSlotForHand(hand));
        return InteractionResult.SUCCESS;
    }
}
