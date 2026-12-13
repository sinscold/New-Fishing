package com.sinscold.newfishing.item;

import java.util.Optional;

import com.sinscold.newfishing.compat.CuriosCompat;

import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.tooltip.TooltipComponent;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/**
 * Сумка для наживки: ПКМ в руке надевает её на пояс (Curios), содержимое в подсказке через {@link #getTooltipImage}
 * (так подсказка видна и в меню Curios, где событие сбора компонентов получает пустой предмет).
 */
public class BaitBagItem extends Item {
    public BaitBagItem(Properties properties) {
        super(properties);
    }

    @Override
    public Optional<TooltipComponent> getTooltipImage(ItemStack stack) {
        return Optional.of(new BaitBag.Contents(BaitBag.contents(stack)));
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        if (!level.isClientSide && CuriosCompat.equipToBelt(player, hand)) {
            return InteractionResultHolder.success(player.getItemInHand(hand));
        }
        return InteractionResultHolder.pass(player.getItemInHand(hand));
    }
}
