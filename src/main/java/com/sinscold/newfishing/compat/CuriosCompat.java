package com.sinscold.newfishing.compat;

import com.sinscold.newfishing.registry.ModItems;

import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantments;
import net.neoforged.fml.ModList;

/** Необязательная совместимость с Curios: «Сумка для наживки» в поясном слоте. Без Curios всё возвращает false. */
public final class CuriosCompat {
    private static final boolean LOADED = ModList.get() != null && ModList.get().isLoaded("curios");

    public static boolean isLoaded() {
        return LOADED;
    }

    /** Надета ли сумка для наживки (проверка при забросе, не каждый тик). */
    public static boolean hasBaitBag(Player player) {
        return LOADED && ModItems.BAIT_BAG != null && Impl.hasBag(player);
    }

    /** Надетая сумка для наживки (сам стек из слота Curios, изменения в нём сохраняются) или пустой стек. */
    public static ItemStack findBaitBag(Player player) {
        return LOADED && ModItems.BAIT_BAG != null ? Impl.findBag(player) : ItemStack.EMPTY;
    }

    /** Надетый мешочек безделушек или пустой стек (смотрится только при выпадении лута, не каждый тик). */
    public static ItemStack findTrinketPouch(Player player) {
        return LOADED && ModItems.TRINKET_POUCH != null && player != null ? Impl.findPouch(player) : ItemStack.EMPTY;
    }

    /** Сумка для наживки, надетая на пояс, даёт +1 слот пояса (для мешочка безделушек). Вызывается в FMLCommonSetupEvent. */
    public static void registerBaitBagSlot() {
        if (LOADED && ModItems.BAIT_BAG != null) Impl.registerBaitBagSlot();
    }

    /**
     * Надевает предмет из руки на пояс (Curios): в свободный слот пояса, а если свободных нет, вместо предмета в первом слоте,
     * а снятый предмет оказывается в той же руке. Возвращает true, если что-то поменялось.
     */
    public static boolean equipToBelt(Player player, net.minecraft.world.InteractionHand hand) {
        return LOADED && Impl.equip(player, hand);
    }

    /** Уровень «Везучего рыбака» на удочке: ванильный бонус удачи равен уровню. */
    public static int vanillaLuck(ServerLevel level, ItemStack rod) {
        var enchantments = level.registryAccess().lookupOrThrow(Registries.ENCHANTMENT);
        return rod.getEnchantmentLevel(enchantments.getOrThrow(Enchantments.LUCK_OF_THE_SEA));
    }

    /** Отдельный класс: API Curios подгружается, только если мод стоит. */
    private static final class Impl {
        static boolean hasBag(Player player) {
            return top.theillusivec4.curios.api.CuriosApi.getCuriosInventory(player)
                    .map(inv -> inv.isEquipped(ModItems.BAIT_BAG.get()))
                    .orElse(false);
        }

        static ItemStack findPouch(Player player) {
            return top.theillusivec4.curios.api.CuriosApi.getCuriosInventory(player)
                    .flatMap(inv -> inv.findFirstCurio(ModItems.TRINKET_POUCH.get()))
                    .map(top.theillusivec4.curios.api.SlotResult::stack)
                    .orElse(ItemStack.EMPTY);
        }

        static void registerBaitBagSlot() {
            top.theillusivec4.curios.api.CuriosApi.registerCurio(ModItems.BAIT_BAG.get(), new top.theillusivec4.curios.api.type.capability.ICurioItem() {
                @Override
                public com.google.common.collect.Multimap<net.minecraft.core.Holder<net.minecraft.world.entity.ai.attributes.Attribute>, net.minecraft.world.entity.ai.attributes.AttributeModifier> getAttributeModifiers(
                        top.theillusivec4.curios.api.SlotContext slotContext, net.minecraft.resources.ResourceLocation id, ItemStack stack) {
                    com.google.common.collect.Multimap<net.minecraft.core.Holder<net.minecraft.world.entity.ai.attributes.Attribute>, net.minecraft.world.entity.ai.attributes.AttributeModifier> map =
                            com.google.common.collect.LinkedHashMultimap.create();
                    top.theillusivec4.curios.api.CuriosApi.addSlotModifier(map, "belt", id, 1.0,
                            net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.ADD_VALUE);
                    return map;
                }
            });
        }

        static boolean equip(Player player, net.minecraft.world.InteractionHand hand) {
            ItemStack held = player.getItemInHand(hand);
            var handler = top.theillusivec4.curios.api.CuriosApi.getCuriosInventory(player)
                    .flatMap(inv -> inv.getStacksHandler("belt")).orElse(null);
            if (handler == null || held.isEmpty()) return false;
            var stacks = handler.getStacks();
            for (int i = 0; i < stacks.getSlots(); i++) {
                if (stacks.getStackInSlot(i).isEmpty()) {
                    stacks.setStackInSlot(i, held.copyWithCount(1));
                    held.shrink(1);
                    player.level().playSound(null, player.blockPosition(), net.minecraft.sounds.SoundEvents.ARMOR_EQUIP_LEATHER.value(), net.minecraft.sounds.SoundSource.PLAYERS, 1.0F, 1.0F);
                    return true;
                }
            }
            if (stacks.getSlots() == 0 || held.getCount() != 1) return false;
            ItemStack old = stacks.getStackInSlot(0);
            stacks.setStackInSlot(0, held.copy());
            player.setItemInHand(hand, old);
            player.level().playSound(null, player.blockPosition(), net.minecraft.sounds.SoundEvents.ARMOR_EQUIP_LEATHER.value(), net.minecraft.sounds.SoundSource.PLAYERS, 1.0F, 1.0F);
            return true;
        }

        static ItemStack findBag(Player player) {
            return top.theillusivec4.curios.api.CuriosApi.getCuriosInventory(player)
                    .flatMap(inv -> inv.findFirstCurio(ModItems.BAIT_BAG.get()))
                    .map(top.theillusivec4.curios.api.SlotResult::stack)
                    .orElse(ItemStack.EMPTY);
        }
    }

    private CuriosCompat() {}
}
