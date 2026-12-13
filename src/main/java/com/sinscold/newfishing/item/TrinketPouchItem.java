package com.sinscold.newfishing.item;

import com.sinscold.newfishing.loot.LuckBonus;

import net.minecraft.world.entity.SlotAccess;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ClickAction;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.BundleItem;
import net.minecraft.world.item.ItemStack;

/**
 * Мешочек безделушек (пояс Curios): мешок, в который кладутся только вещи, приносящие везение (тег
 * `newfishing:lucky_trinkets`). Пока мешочек надет, их бонусы усиливают эффект «Удача» (LuckBonus.trinketMultiplier).
 */
public class TrinketPouchItem extends BundleItem {
    public TrinketPouchItem(Properties properties) {
        super(properties);
    }

    @Override
    public boolean overrideStackedOnOther(ItemStack pouch, Slot slot, ClickAction action, Player player) {
        ItemStack other = slot.getItem();
        if (action == ClickAction.SECONDARY && !other.isEmpty() && !LuckBonus.isTrinket(other)) return false;
        boolean changed = super.overrideStackedOnOther(pouch, slot, action, player);
        if (changed) LuckBonus.updatePouch(pouch);
        return changed;
    }

    @Override
    public boolean overrideOtherStackedOnMe(ItemStack pouch, ItemStack other, Slot slot, ClickAction action, Player player, SlotAccess access) {
        if (action == ClickAction.SECONDARY && !other.isEmpty() && !LuckBonus.isTrinket(other)) return false;
        boolean changed = super.overrideOtherStackedOnMe(pouch, other, slot, action, player, access);
        if (changed) LuckBonus.updatePouch(pouch);
        return changed;
    }

    /** ПКМ мешочком в руке высыпает содержимое: бонус пересчитывается. */
    @Override
    public net.minecraft.world.InteractionResultHolder<ItemStack> use(net.minecraft.world.level.Level level, Player player, net.minecraft.world.InteractionHand hand) {
        // ПКМ надевает мешочек на пояс; присев — высыпает содержимое, как мешок
        if (!player.isShiftKeyDown()) {
            if (!level.isClientSide && com.sinscold.newfishing.compat.CuriosCompat.equipToBelt(player, hand)) {
                return net.minecraft.world.InteractionResultHolder.success(player.getItemInHand(hand));
            }
            return net.minecraft.world.InteractionResultHolder.pass(player.getItemInHand(hand));
        }
        var result = super.use(level, player, hand);
        LuckBonus.updatePouch(player.getItemInHand(hand));
        return result;
    }
}
