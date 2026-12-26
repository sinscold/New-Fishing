package com.sinscold.newfishing.event;

import com.sinscold.newfishing.NewFishing;
import com.sinscold.newfishing.world.FishStock;
import com.sinscold.newfishing.world.FishWaters;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.BlockHitResult;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.item.ItemExpireEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.level.ChunkEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

/** Популяции рыбы: учёт воды при первой загрузке чанка, начало отсчёта для выкопанных водоёмов, круги на воде. */
@EventBusSubscriber(modid = NewFishing.MODID)
public final class FishStockEvents {
    private static final int SHOW_INTERVAL = 10;

    @SubscribeEvent
    static void onChunkLoad(ChunkEvent.Load event) {
        if (event.getLevel() instanceof ServerLevel level && event.getChunk() instanceof LevelChunk chunk && FishWaters.applies(level)) {
            FishWaters.measure(level, chunk);
        }
    }

    /** Игрок льёт воду: если чанк без своей воды, отсюда идут десять дней до появления рыбы. */
    @SubscribeEvent
    static void onBucket(PlayerInteractEvent.RightClickItem event) {
        if (!event.getItemStack().is(Items.WATER_BUCKET) || !(event.getLevel() instanceof ServerLevel level)) return;
        if (!(event.getEntity().pick(event.getEntity().blockInteractionRange(), 1.0F, false) instanceof BlockHitResult hit)) return;
        BlockPos water = level.getBlockState(hit.getBlockPos()).canBeReplaced() ? hit.getBlockPos() : hit.getBlockPos().relative(hit.getDirection());
        FishStock stock = FishWaters.stock(level, water);
        if (stock != null && !stock.hasWater()) FishWaters.change(level, water, s -> s.noticeWater(water));
    }

    @SubscribeEvent
    static void onPlayerTick(PlayerTickEvent.Post event) {
        if (event.getEntity() instanceof ServerPlayer player && player.tickCount % SHOW_INTERVAL == 0) FishWaters.showNear(player);
    }

    /** Предмет пролежал в воде до исчезновения (5 минут): он пополняет мусор на дне. */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    static void onItemExpire(ItemExpireEvent event) {
        ItemEntity item = event.getEntity();
        if (event.getExtraLife() > 0 || !item.isInWater() || !(item.level() instanceof ServerLevel level)) return;
        FishStock stock = FishWaters.stock(level, item.blockPosition());
        if (stock != null && stock.hasWater()) FishWaters.change(level, item.blockPosition(), s -> s.addLitter(item.getItem().getCount()));
    }

    private FishStockEvents() {}
}
