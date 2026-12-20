package com.sinscold.newfishing.mixin;

import java.util.Map;
import java.util.Set;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.gen.Accessor;

import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.item.Item;

/** Доступ к списку еды крестьян: приготовленная рыба добавляется к хлебу (VillagerFood). */
@Mixin(Villager.class)
public interface VillagerFoodAccessor {
    @Accessor("WANTED_ITEMS")
    static Set<Item> newfishing$getWantedItems() {
        throw new AssertionError();
    }

    @Mutable
    @Accessor("WANTED_ITEMS")
    static void newfishing$setWantedItems(Set<Item> items) {
        throw new AssertionError();
    }

    @Mutable
    @Accessor("FOOD_POINTS")
    static void newfishing$setFoodPoints(Map<Item, Integer> points) {
        throw new AssertionError();
    }
}
