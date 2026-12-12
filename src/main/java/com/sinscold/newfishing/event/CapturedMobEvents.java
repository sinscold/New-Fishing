package com.sinscold.newfishing.event;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;

import com.sinscold.newfishing.NewFishing;
import com.sinscold.newfishing.item.CapturedMobs;
import com.sinscold.newfishing.registry.ModItems;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Container;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.PlayerEnderChestContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.player.PlayerContainerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/**
 * Пойманные мобы: выброшенный/выпавший предмет и открытый сундук выпускают мобов, рамка держит пойманного 10 секунд
 * (потом он вырывается, если не забальзамирован воском). Все проверки — по событиям; рамки с пойманным проверяются раз в 5 тиков,
 * и только пока такие рамки есть.
 */
@EventBusSubscriber(modid = NewFishing.MODID)
public final class CapturedMobEvents {
    /** Сколько тиков пойманный сидит в рамке (10 секунд). */
    public static final int FRAME_ESCAPE_TICKS = 200;
    private static final int FRAME_CHECK_INTERVAL = 5;

    /** Рамки с небальзамированным пойманным: UUID рамки → время (gameTime), когда он вырвется. */
    private static final Map<UUID, Long> FRAMES = new HashMap<>();

    /** Предмет пойманного моба, оказавшийся в мире (выброшен игроком, раздатчиком, выпал из сундука), выпускает мобов. */
    @SubscribeEvent
    static void onItemJoin(EntityJoinLevelEvent event) {
        if (event.getLevel().isClientSide) return;
        Entity entity = event.getEntity();
        if (entity instanceof ItemEntity itemEntity && itemEntity.getItem().is(ModItems.CAPTURED_MOB.get())
                && event.getLevel() instanceof ServerLevel level) {
            CapturedMobs.release(level, itemEntity.getItem(), itemEntity.getX(), itemEntity.getY(), itemEntity.getZ(), itemEntity.getDeltaMovement());
            event.setCanceled(true);
        } else if (entity instanceof ItemFrame frame && holdsLooseMob(frame)) {
            // рамка загрузилась вместе с чанком
            FRAMES.putIfAbsent(frame.getUUID(), event.getLevel().getGameTime() + FRAME_ESCAPE_TICKS);
        }
    }

    private static boolean holdsLooseMob(ItemFrame frame) {
        ItemStack stack = frame.getItem();
        return stack.is(ModItems.CAPTURED_MOB.get()) && !CapturedMobs.isEmbalmed(stack);
    }

    /** Открытый сундук (и бочка) выпускает всех пойманных мобов, что в нём лежат. Сундук Края не трогаем: это личный склад игрока. */
    @SubscribeEvent
    static void onContainerOpen(PlayerContainerEvent.Open event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || !(event.getContainer() instanceof ChestMenu menu)) return;
        Container container = menu.getContainer();
        if (container instanceof PlayerEnderChestContainer) return;
        Vec3 at = player.position().add(player.getLookAngle().x, 0.3, player.getLookAngle().z);
        HitResult hit = player.pick(6.0, 1.0F, false);
        if (hit instanceof BlockHitResult block && hit.getType() == HitResult.Type.BLOCK) {
            BlockPos above = block.getBlockPos().above();
            at = Vec3.atBottomCenterOf(above);
        }
        boolean changed = false;
        for (int i = 0; i < container.getContainerSize(); i++) {
            ItemStack stack = container.getItem(i);
            if (stack.is(ModItems.CAPTURED_MOB.get())) {
                CapturedMobs.release(player.serverLevel(), stack, at.x, at.y, at.z);
                container.setItem(i, ItemStack.EMPTY);
                changed = true;
            }
        }
        if (changed) {
            container.setChanged();
            menu.broadcastChanges();
        }
    }

    /** Удар сачком по маленькому существу ловит его (урона нет); остальных сачок бьёт как обычно. */
    @SubscribeEvent
    static void onAttack(net.neoforged.neoforge.event.entity.player.AttackEntityEvent event) {
        ItemStack held = event.getEntity().getMainHandItem();
        if (!held.is(ModItems.BUG_NET.get()) || !(event.getTarget() instanceof net.minecraft.world.entity.LivingEntity target)) return;
        if (com.sinscold.newfishing.item.BugNetItem.catchByHit(held, event.getEntity(), target, net.minecraft.world.InteractionHand.MAIN_HAND)) {
            event.setCanceled(true);
        }
    }

    /** Игрок вставил пойманного в рамку: через 10 секунд он вырвется (рамка и предмет трясутся, анимация на клиенте). */
    @SubscribeEvent
    static void onFrameInteract(PlayerInteractEvent.EntityInteract event) {
        if (event.getLevel().isClientSide || !(event.getTarget() instanceof ItemFrame frame)) return;
        ItemStack held = event.getItemStack();
        if (!frame.getItem().isEmpty() || !held.is(ModItems.CAPTURED_MOB.get()) || CapturedMobs.isEmbalmed(held)) return;
        // рамка берёт предмет сразу после события; сам он проверяется на ближайшей проверке
        FRAMES.put(frame.getUUID(), event.getLevel().getGameTime() + FRAME_ESCAPE_TICKS);
    }

    @SubscribeEvent
    static void onServerTick(ServerTickEvent.Post event) {
        MinecraftServer server = event.getServer();
        if (FRAMES.isEmpty() || server.getTickCount() % FRAME_CHECK_INTERVAL != 0) return;
        Iterator<Map.Entry<UUID, Long>> it = FRAMES.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<UUID, Long> entry = it.next();
            ItemFrame frame = findFrame(server, entry.getKey());
            if (frame == null) continue; // чанк не загружен: подождём, рамка вернётся в список при загрузке
            if (frame.isRemoved() || !holdsLooseMob(frame)) {
                it.remove(); // пойманного забрали, забальзамировали или рамка исчезла
                continue;
            }
            if (frame.level().getGameTime() >= entry.getValue() && frame.level() instanceof ServerLevel level) {
                escape(level, frame);
                it.remove();
            }
        }
    }

    private static ItemFrame findFrame(MinecraftServer server, UUID uuid) {
        for (ServerLevel level : server.getAllLevels()) {
            if (level.getEntity(uuid) instanceof ItemFrame frame) return frame;
        }
        return null;
    }

    /** Пойманный вырывается из рамки и выскакивает перед ней. */
    private static void escape(ServerLevel level, ItemFrame frame) {
        ItemStack stack = frame.getItem().copy();
        frame.setItem(ItemStack.EMPTY);
        Vec3 step = Vec3.atLowerCornerOf(frame.getDirection().getNormal());
        Vec3 at = frame.position().add(step.scale(0.6)).add(0.0, -0.3, 0.0);
        CapturedMobs.release(level, stack, at.x, at.y, at.z);
        level.sendParticles(ParticleTypes.CLOUD, at.x, at.y + 0.3, at.z, 8, 0.2, 0.2, 0.2, 0.05);
        level.playSound(null, frame.getX(), frame.getY(), frame.getZ(), SoundEvents.ITEM_FRAME_REMOVE_ITEM, SoundSource.NEUTRAL, 1.0F, 1.5F);
    }

    /** Варианты пойманных мобов лежат во вкладке «Яйца призыва». */
    @SubscribeEvent
    static void onBuildCreativeTab(BuildCreativeModeTabContentsEvent event) {
        if (event.getTabKey() != net.minecraft.world.item.CreativeModeTabs.SPAWN_EGGS) return;
        event.accept(ModItems.BUG_NET.get());
        for (net.minecraft.world.entity.EntityType<?> type : CapturedMobs.TYPES) {
            event.accept(CapturedMobs.plain(type, null));
        }
        event.accept(CapturedMobs.plain(com.sinscold.newfishing.registry.ModEntities.BEETLE.get(), null));
        event.accept(CapturedMobs.plain(com.sinscold.newfishing.registry.ModEntities.KILLER_BEETLE.get(), null));
        // детёныши и маленькие
        net.minecraft.nbt.CompoundTag baby = new net.minecraft.nbt.CompoundTag();
        baby.putInt("Age", -24000);
        for (net.minecraft.world.entity.EntityType<?> type : new net.minecraft.world.entity.EntityType<?>[] {
                net.minecraft.world.entity.EntityType.CAT, net.minecraft.world.entity.EntityType.OCELOT, net.minecraft.world.entity.EntityType.WOLF,
                net.minecraft.world.entity.EntityType.CHICKEN, net.minecraft.world.entity.EntityType.RABBIT, net.minecraft.world.entity.EntityType.FOX,
                net.minecraft.world.entity.EntityType.ARMADILLO, net.minecraft.world.entity.EntityType.PIG, net.minecraft.world.entity.EntityType.COW,
                net.minecraft.world.entity.EntityType.SHEEP}) {
            event.accept(CapturedMobs.plain(type, baby));
        }
        net.minecraft.nbt.CompoundTag babyZombie = new net.minecraft.nbt.CompoundTag();
        babyZombie.putBoolean("IsBaby", true);
        event.accept(CapturedMobs.plain(net.minecraft.world.entity.EntityType.ZOMBIE, babyZombie));
        net.minecraft.nbt.CompoundTag small = new net.minecraft.nbt.CompoundTag();
        small.putInt("Size", 0);
        event.accept(CapturedMobs.plain(net.minecraft.world.entity.EntityType.SLIME, small));
        event.accept(CapturedMobs.plain(net.minecraft.world.entity.EntityType.MAGMA_CUBE, small));
    }

    private CapturedMobEvents() {}
}
