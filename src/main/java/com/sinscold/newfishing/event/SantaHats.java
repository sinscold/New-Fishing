package com.sinscold.newfishing.event;

import java.util.HashSet;
import java.util.Set;

import com.sinscold.newfishing.NewFishing;
import com.sinscold.newfishing.network.SantaHatPayload;
import com.sinscold.newfishing.registry.ModAttachments;
import com.sinscold.newfishing.registry.ModItems;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.animal.Cat;
import net.minecraft.world.entity.animal.Wolf;
import net.minecraft.world.entity.animal.horse.Horse;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDropsEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Новогодний колпак для приручённых кошек, собак и лошадей: ПКМ колпаком по питомцу надевает, ПКМ пустой рукой
 * на крадущемся игроке снимает. Состояние хранится в данных существа ({@link ModAttachments#SANTA_HAT}), клиенту
 * сообщается пакетом при изменении и когда игрок начинает видеть существо. Рисует слой {@code client/SantaHatLayer}.
 */
@EventBusSubscriber(modid = NewFishing.MODID)
public final class SantaHats {
    /** Номера существ с колпаком на клиенте (заполняется пакетом, очищается при выходе из мира). */
    private static final Set<Integer> CLIENT = new HashSet<>();

    private SantaHats() {}

    public static boolean canWear(Entity entity) {
        if (entity instanceof Cat || entity instanceof Wolf) return ((TamableAnimal) entity).isTame();
        return entity instanceof Horse horse && horse.isTamed();
    }

    public static boolean has(Entity entity) {
        return entity.level().isClientSide ? CLIENT.contains(entity.getId()) : entity.getData(ModAttachments.SANTA_HAT.get());
    }

    public static void setClient(int entityId, boolean worn) {
        if (worn) CLIENT.add(entityId);
        else CLIENT.remove(entityId);
    }

    public static void clearClient() {
        CLIENT.clear();
    }

    private static void set(Entity entity, boolean worn) {
        entity.setData(ModAttachments.SANTA_HAT.get(), worn);
        PacketDistributor.sendToPlayersTrackingEntity(entity, new SantaHatPayload(entity.getId(), worn));
    }

    @SubscribeEvent
    static void onInteract(PlayerInteractEvent.EntityInteract event) {
        if (event.getHand() != InteractionHand.MAIN_HAND || !canWear(event.getTarget())) return;
        ItemStack held = event.getEntity().getItemInHand(event.getHand());
        if (held.is(ModItems.SANTA_HAT.get()) && !has(event.getTarget())) {
            if (!event.getLevel().isClientSide) {
                set(event.getTarget(), true);
                if (!event.getEntity().getAbilities().instabuild) held.shrink(1);
            }
            event.setCanceled(true);
            event.setCancellationResult(InteractionResult.sidedSuccess(event.getLevel().isClientSide));
        } else if (held.isEmpty() && event.getEntity().isShiftKeyDown() && has(event.getTarget())) {
            if (!event.getLevel().isClientSide) {
                set(event.getTarget(), false);
                event.getEntity().getInventory().placeItemBackInInventory(new ItemStack(ModItems.SANTA_HAT.get()));
            }
            event.setCanceled(true);
            event.setCancellationResult(InteractionResult.sidedSuccess(event.getLevel().isClientSide));
        }
    }

    /** Игрок начал видеть существо: сообщаем, есть ли на нём колпак. */
    @SubscribeEvent
    static void onStartTracking(PlayerEvent.StartTracking event) {
        if (event.getEntity() instanceof ServerPlayer player && canWear(event.getTarget()) && event.getTarget().getData(ModAttachments.SANTA_HAT.get())) {
            PacketDistributor.sendToPlayer(player, new SantaHatPayload(event.getTarget().getId(), true));
        }
    }

    /** Колпак не пропадает вместе с питомцем. */
    @SubscribeEvent
    static void onDrops(LivingDropsEvent event) {
        Entity entity = event.getEntity();
        if (!entity.level().isClientSide && canWear(entity) && entity.getData(ModAttachments.SANTA_HAT.get())) {
            event.getDrops().add(new ItemEntity(entity.level(), entity.getX(), entity.getY(), entity.getZ(), new ItemStack(ModItems.SANTA_HAT.get())));
        }
    }
}
