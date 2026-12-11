package com.sinscold.newfishing.recipe;

import java.util.List;

import com.sinscold.newfishing.item.CapturedMobs;
import com.sinscold.newfishing.registry.ModItems;
import com.sinscold.newfishing.registry.ModRecipeSerializers;

import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CustomRecipe;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.level.Level;

/**
 * Убить пойманного моба: один пойманный в сетке крафта даёт дроп, как при убийстве моба (шансы те же, из таблицы моба).
 * Результат бросается при каждом пересчёте сетки; остальные стопки дропа выдаются вместе с результатом (возврат в слот сетки).
 */
public class KillCapturedRecipe extends CustomRecipe {
    /** Остаток дропа последнего пересчёта: отдаётся при взятии результата. */
    private static List<ItemStack> extras = List.of();

    public KillCapturedRecipe(CraftingBookCategory category) {
        super(category);
    }

    @Override
    public boolean matches(CraftingInput input, Level level) {
        int count = 0;
        for (int i = 0; i < input.size(); i++) {
            ItemStack stack = input.getItem(i);
            if (stack.isEmpty()) continue;
            if (!stack.is(ModItems.CAPTURED_MOB.get())) return false;
            count++;
        }
        return count == 1;
    }

    @Override
    public ItemStack assemble(CraftingInput input, HolderLookup.Provider registries) {
        for (int i = 0; i < input.size(); i++) {
            ItemStack stack = input.getItem(i);
            if (stack.is(ModItems.CAPTURED_MOB.get())) {
                List<ItemStack> drops = CapturedMobs.rollLoot(stack);
                if (drops.isEmpty()) {
                    extras = List.of();
                    return ItemStack.EMPTY;
                }
                extras = drops.subList(1, drops.size());
                return drops.get(0);
            }
        }
        return ItemStack.EMPTY;
    }

    @Override
    public NonNullList<ItemStack> getRemainingItems(CraftingInput input) {
        NonNullList<ItemStack> remaining = NonNullList.withSize(input.size(), ItemStack.EMPTY);
        for (int i = 0; i < input.size(); i++) {
            if (input.getItem(i).is(ModItems.CAPTURED_MOB.get())) {
                // остаток дропа возвращается в слот; если там остались ещё пойманные, предмет попадёт в инвентарь
                if (!extras.isEmpty()) remaining.set(i, extras.get(0).copy());
                extras = extras.size() > 1 ? extras.subList(1, extras.size()) : List.of();
                break;
            }
        }
        return remaining;
    }

    @Override
    public boolean canCraftInDimensions(int width, int height) {
        return true;
    }

    @Override
    public RecipeSerializer<?> getSerializer() {
        return ModRecipeSerializers.KILL_CAPTURED.get();
    }
}
