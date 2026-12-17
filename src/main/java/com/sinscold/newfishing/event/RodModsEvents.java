package com.sinscold.newfishing.event;

import com.sinscold.newfishing.NewFishing;
import com.sinscold.newfishing.item.RodMods;
import com.sinscold.newfishing.registry.ModDataComponents;

import com.sinscold.newfishing.entity.NetheriteFishingHook;

import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.stats.Stats;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.ItemSteerable;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.Pig;
import net.minecraft.world.entity.monster.Strider;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ClickAction;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.ItemStackedOnOtherEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

/**
 * Слоты модификаций удочки (механика как у мешка) и запрет заброса без лески и крючка.
 * В инвентаре: ПКМ предметом на курсоре по удочке — вставить; ПКМ пустым курсором по удочке — достать (сначала крючок).
 */
@EventBusSubscriber(modid = NewFishing.MODID)
public final class RodModsEvents {

    @SubscribeEvent
    static void onStackedOnRod(ItemStackedOnOtherEvent event) {
        ItemStack rod = event.getStackedOnItem();
        if (!RodMods.isRod(rod)) return;
        boolean iron = rod.is(com.sinscold.newfishing.registry.ModItems.IRON_FISHING_ROD.get());
        if (event.getClickAction() != ClickAction.SECONDARY) return;
        Player player = event.getPlayer();
        if (!event.getSlot().allowModification(player)) return;

        ItemStack carried = event.getCarriedItem();
        RodMods mods = RodMods.get(rod);
        NewFishing.LOGGER.debug("Удочка: курсор={}, леска={}, крючок={}, слот-крючка={}", carried, mods.line(), mods.hook(), RodMods.isHookSlotItem(carried));

        if (carried.isEmpty()) {
            // достать: сначала наживку, потом крючок, потом леску
            ItemStack removed;
            if (mods.hasBait()) {
                removed = mods.bait();
                RodMods.set(rod, mods.withBait(ItemStack.EMPTY));
            } else if (mods.hasHook()) {
                removed = mods.hook();
                RodMods.set(rod, mods.withHook(ItemStack.EMPTY));
            } else if (mods.hasLine()) {
                removed = mods.line();
                RodMods.set(rod, mods.withLine(ItemStack.EMPTY));
            } else {
                return;
            }
            event.getCarriedSlotAccess().set(removed);
            // достали деталь из удочки во время рыбалки: рыбалка отменяется
            if (!iron && !player.level().isClientSide && player.fishing != null) {
                player.fishing.discard();
            }
            player.playSound(SoundEvents.BUNDLE_REMOVE_ONE, 0.8F, 0.8F + player.level().getRandom().nextFloat() * 0.4F);
        } else if (iron && RodMods.isBait(carried) && mods.hasFishingHook()
                && (!mods.hasBait() || ItemStack.isSameItemSameComponents(mods.bait(), carried))
                && mods.bait().getCount() < carried.getMaxStackSize()) {
            // в железную удочку наживка кладётся целой стопкой (до полной)
            int room = carried.getMaxStackSize() - mods.bait().getCount();
            ItemStack added = carried.split(room);
            ItemStack bait = mods.hasBait() ? mods.bait().copyWithCount(mods.bait().getCount() + added.getCount()) : added;
            RodMods.set(rod, mods.withBait(bait));
            player.playSound(SoundEvents.BUNDLE_INSERT, 0.8F, 0.8F + player.level().getRandom().nextFloat() * 0.4F);
        } else if (!iron && RodMods.isBait(carried) && mods.hasFishingHook() && !mods.hasBait()) {
            // наживка насаживается на крючок: в слоте только одна штука
            RodMods.set(rod, mods.withBait(carried.split(1)));
            player.playSound(SoundEvents.BUNDLE_INSERT, 0.8F, 0.8F + player.level().getRandom().nextFloat() * 0.4F);
        } else if (RodMods.isLine(carried) && !mods.hasLine()) {
            RodMods.set(rod, mods.withLine(carried.split(1)));
            player.playSound(SoundEvents.BUNDLE_INSERT, 0.8F, 0.8F + player.level().getRandom().nextFloat() * 0.4F);
        } else if ((iron ? RodMods.isIronRodHookItem(carried) : RodMods.isHookSlotItem(carried)) && mods.hasLine() && !mods.hasHook()) {
            RodMods.set(rod, mods.withHook(carried.split(1)));
            player.playSound(SoundEvents.BUNDLE_INSERT, 0.8F, 0.8F + player.level().getRandom().nextFloat() * 0.4F);
        } else {
            return;
        }
        event.setCanceled(true);
    }

    /** Без лески и/или крючка удочку закинуть нельзя (смотать уже закинутую можно). */
    @SubscribeEvent
    static void onUseRod(PlayerInteractEvent.RightClickItem event) {
        ItemStack stack = event.getItemStack();
        if (!stack.is(Items.FISHING_ROD)) return;
        Player player = event.getEntity();
        if (player.fishing instanceof NetheriteFishingHook hook) {
            if (hook.isFighting()) {
                // во время вытаскивания леска разматывается сама, ПКМ ничего не делает (смотать удочку нельзя)
                event.setCanceled(true);
                event.setCancellationResult(InteractionResult.FAIL);
                return;
            }
            if (hook.canSetHook()) {
                // поклёвка: ПКМ — подсечка, начинается мини-игра вытаскивания
                if (!event.getLevel().isClientSide) hook.hookFish();
                event.setCanceled(true);
                event.setCancellationResult(InteractionResult.SUCCESS);
                return;
            }
        }
        if (player.fishing != null) return;

        // морковка/искажённый гриб (приманка) в слоте крючка: ускорение свиньи/лавохода вместо заброса
        if (player.getVehicle() instanceof ItemSteerable steerable) {
            ItemStack stick = RodMods.get(stack).hook();
            int damage = player.getVehicle() instanceof Pig && stick.is(Items.CARROT) ? 7
                    : player.getVehicle() instanceof Strider && stick.is(Items.WARPED_FUNGUS) ? 1 : 0;
            if (damage > 0) {
                if (!event.getLevel().isClientSide && steerable.boost()) {
                    stack.hurtAndBreak(damage, player, LivingEntity.getSlotForHand(event.getHand()));
                }
                event.setCanceled(true);
                event.setCancellationResult(InteractionResult.SUCCESS);
                return;
            }
        }

        if (!event.getLevel().isClientSide) {
            com.sinscold.newfishing.item.BaitBag.refillRod(player, stack); // пустой слот наживки пополняется из надетой сумки
        }
        RodMods mods = RodMods.get(stack);
        if (mods.canFish()) {
            // любой заброс идёт через наш поплавок: в нём наживка и очки рыбалки (см. FishingScore)
            event.setCanceled(true);
            event.setCancellationResult(InteractionResult.SUCCESS);
            if (player.level() instanceof ServerLevel serverLevel) {
                boolean baitBag = com.sinscold.newfishing.compat.CuriosCompat.hasBaitBag(player);
                double score = com.sinscold.newfishing.item.FishingScore.score(player, stack, baitBag);
                NetheriteFishingHook bobber = NetheriteFishingHook.cast(player, serverLevel, score, mods.hasNetheriteLine(), mods.hasPhantomLine(), mods.hasNetheriteHook(), mods.hasEnderHook());
                bobber.setPearl(com.sinscold.newfishing.item.RodMods.pearlIndex(mods.hook()));
                bobber.setOrnament(mods.hook().is(com.sinscold.newfishing.registry.ModItems.ORNAMENT_HOOK.get()));
                bobber.setGarland(mods.line().is(com.sinscold.newfishing.registry.ModItems.GARLAND_LINE.get()));
                serverLevel.addFreshEntity(bobber);
                serverLevel.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.FISHING_BOBBER_THROW,
                        SoundSource.NEUTRAL, 0.5F, 0.4F / (serverLevel.getRandom().nextFloat() * 0.4F + 0.8F));
                player.awardStat(Stats.ITEM_USED.get(Items.FISHING_ROD));
                player.gameEvent(GameEvent.ITEM_INTERACT_START);
            }
            return;
        }

        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.FAIL);
        if (!event.getLevel().isClientSide) {
            String key = !mods.hasLine() && !mods.hasFishingHook() ? "both" : !mods.hasLine() ? "line" : "hook";
            player.displayClientMessage(Component.translatable("message.newfishing.rod_missing_" + key), true);
        }
    }

    private RodModsEvents() {}
}
