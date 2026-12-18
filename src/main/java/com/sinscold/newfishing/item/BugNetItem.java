package com.sinscold.newfishing.item;

import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/**
 * Сачок: удар (ЛКМ) по маленькому существу (см. CapturedMobs.isCatchable) ловит его в предмет «пойманный моб» вместо урона
 * (CapturedMobEvents.onAttack); остальных существ сачок бьёт как обычно. Ловит и раздатчик.
 */
public class BugNetItem extends Item {
    public BugNetItem(Properties properties) {
        super(properties);
    }

    /** Как у меча: в творческом режиме сачок блоки не ломает вовсе; в выживании ломает обычным зажатием. */
    @Override
    public boolean canAttackBlock(net.minecraft.world.level.block.state.BlockState state, net.minecraft.world.level.Level level,
            net.minecraft.core.BlockPos pos, Player player) {
        return !player.isCreative();
    }

    /** Ловит существо ударом игрока. Возвращает true, если удар надо отменить (пойман или нет места); false — бить как обычно. */
    public static boolean catchByHit(ItemStack stack, Player player, LivingEntity target, InteractionHand hand) {
        if (!CapturedMobs.isCatchable(target, player)) return false;
        if (player.level().isClientSide) return true;
        ItemStack captured = CapturedMobs.capture(target);
        if (captured.isEmpty()) return false;
        // сначала в инвентарь: выброшенный предмет тут же выпустил бы моба обратно
        if (!player.getInventory().add(captured)) {
            player.displayClientMessage(Component.translatable("message.newfishing.net_inventory_full"), true);
            return true;
        }
        CapturedMobs.dropLeash(target);
        target.discard();
        player.level().playSound(null, target.getX(), target.getY(), target.getZ(), SoundEvents.ITEM_PICKUP, SoundSource.PLAYERS, 0.8F, 1.2F);
        stack.hurtAndBreak(1, player, net.minecraft.world.entity.LivingEntity.getSlotForHand(hand));
        return true;
    }
}
