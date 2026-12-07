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
        return super.overrideStackedOnOther(pouch, slot, action, player);
    }

    @Override
    public boolean overrideOtherStackedOnMe(ItemStack pouch, ItemStack other, Slot slot, ClickAction action, Player player, SlotAccess access) {
        if (action == ClickAction.SECONDARY && !other.isEmpty() && !LuckBonus.isTrinket(other)) return false;
        return super.overrideOtherStackedOnMe(pouch, other, slot, action, player, access);
    }
}
