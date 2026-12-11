package com.sinscold.newfishing.compat;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.neoforged.fml.ModList;

/**
 * Совместимость с Create без зависимости при компиляции: предмет находится в реестре по имени.
 * Опыт автоматической рыбалки копится в кусочках опыта Create (create:experience_nugget, 3 очка опыта каждый) внутри раздатчика.
 */
public final class CreateCompat {
    private static final ResourceLocation NUGGET = ResourceLocation.fromNamespaceAndPath("create", "experience_nugget");
    private static final int NUGGET_XP = 3;

    public static boolean isLoaded() {
        return ModList.get() != null && ModList.get().isLoaded("create");
    }

    /** Кусочки опыта на столько очков опыта (остаток меньше 3 округляется случайно); пустой стек, если Create нет. */
    public static ItemStack experienceNuggets(int xp, RandomSource random) {
        if (!isLoaded()) return ItemStack.EMPTY;
        Item nugget = BuiltInRegistries.ITEM.getOptional(NUGGET).orElse(null);
        if (nugget == null) return ItemStack.EMPTY;
        int count = xp / NUGGET_XP + (random.nextInt(NUGGET_XP) < xp % NUGGET_XP ? 1 : 0);
        return count <= 0 ? ItemStack.EMPTY : new ItemStack(nugget, count);
    }

    private CreateCompat() {}
}
