package com.sinscold.newfishing.event;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

import com.sinscold.newfishing.NewFishing;
import com.sinscold.newfishing.mixin.VillagerFoodAccessor;
import com.sinscold.newfishing.registry.ModItems;

import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;

/**
 * Крестьяне едят приготовленную рыбу наравне с хлебом (4 очка еды): подбирают брошенную, едят, делятся ею
 * и размножаются от неё. Список дописывается один раз при запуске.
 */
@EventBusSubscriber(modid = NewFishing.MODID, bus = EventBusSubscriber.Bus.MOD)
public final class VillagerFood {
    @SubscribeEvent
    static void onCommonSetup(FMLCommonSetupEvent event) {
        event.enqueueWork(() -> {
            Item[] fish = {Items.COOKED_COD, Items.COOKED_SALMON, ModItems.COOKED_OBSIDIAN_CATFISH_FILLET.get(), ModItems.COOKED_OLD_FISH.get(),
                    ModItems.COOKED_SQUID_MEAT.get()};
            int bread = Villager.FOOD_POINTS.getOrDefault(Items.BREAD, 4);
            Map<Item, Integer> points = new HashMap<>(Villager.FOOD_POINTS);
            try {
                Set<Item> wanted = new HashSet<>(VillagerFoodAccessor.newfishing$getWantedItems());
                for (Item item : fish) {
                    points.put(item, bread);
                    wanted.add(item);
                }
                VillagerFoodAccessor.newfishing$setFoodPoints(Map.copyOf(points));
                VillagerFoodAccessor.newfishing$setWantedItems(Set.copyOf(wanted));
            } catch (Throwable t) {
                NewFishing.LOGGER.error("Не удалось добавить рыбу в еду крестьян", t);
            }
        });
    }

    private VillagerFood() {}
}
