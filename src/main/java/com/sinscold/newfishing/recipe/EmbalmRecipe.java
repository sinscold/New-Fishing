package com.sinscold.newfishing.recipe;

import com.sinscold.newfishing.item.CapturedMobs;
import com.sinscold.newfishing.registry.ModDataComponents;
import com.sinscold.newfishing.registry.ModItems;
import com.sinscold.newfishing.registry.ModRecipeSerializers;

import net.minecraft.core.HolderLookup;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CustomRecipe;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.level.Level;

/** Бальзамирование: пойманный моб + соты (воск) в сетке крафта = забальзамированный, который не вырывается из рамки. */
public class EmbalmRecipe extends CustomRecipe {
    public EmbalmRecipe(CraftingBookCategory category) {
        super(category);
    }

    @Override
    public boolean matches(CraftingInput input, Level level) {
        int mobs = 0;
        int wax = 0;
        for (int i = 0; i < input.size(); i++) {
            ItemStack stack = input.getItem(i);
            if (stack.isEmpty()) continue;
            if (stack.is(ModItems.CAPTURED_MOB.get()) && !CapturedMobs.isEmbalmed(stack)) mobs++;
            else if (stack.is(Items.HONEYCOMB)) wax++;
            else return false;
        }
        return mobs == 1 && wax == 1;
    }

    @Override
    public ItemStack assemble(CraftingInput input, HolderLookup.Provider registries) {
        for (int i = 0; i < input.size(); i++) {
            ItemStack stack = input.getItem(i);
            if (stack.is(ModItems.CAPTURED_MOB.get())) {
                ItemStack result = stack.copyWithCount(1);
                result.set(ModDataComponents.EMBALMED.get(), true);
                return result;
            }
        }
        return ItemStack.EMPTY;
    }

    @Override
    public boolean canCraftInDimensions(int width, int height) {
        return width * height >= 2;
    }

    @Override
    public RecipeSerializer<?> getSerializer() {
        return ModRecipeSerializers.EMBALM.get();
    }
}
