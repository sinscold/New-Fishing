package com.sinscold.newfishing.recipe;

import com.mojang.serialization.MapCodec;
import com.sinscold.newfishing.registry.ModRecipeSerializers;

import net.minecraft.core.NonNullList;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.ShapedRecipe;

/** Обычный рецепт по форме (JSON как у minecraft:crafting_shaped), но топор в сетке не тратится, а теряет 1 прочность. */
public class AxeShapedRecipe extends ShapedRecipe {
    public AxeShapedRecipe(ShapedRecipe shaped) {
        super(shaped.getGroup(), shaped.category(), shaped.pattern, shaped.getResultItem(null), shaped.showNotification());
    }

    @Override
    public NonNullList<ItemStack> getRemainingItems(CraftingInput input) {
        NonNullList<ItemStack> remaining = super.getRemainingItems(input);
        for (int i = 0; i < input.size(); i++) {
            ItemStack stack = input.getItem(i);
            if (!stack.is(ItemTags.AXES)) continue;
            ItemStack axe = stack.copyWithCount(1);
            if (axe.isDamageableItem()) {
                int damage = axe.getDamageValue() + 1;
                if (damage >= axe.getMaxDamage()) axe = ItemStack.EMPTY; // сломался
                else axe.setDamageValue(damage);
            }
            remaining.set(i, axe);
        }
        return remaining;
    }

    @Override
    public RecipeSerializer<?> getSerializer() {
        return ModRecipeSerializers.AXE_SHAPED.get();
    }

    public static class Serializer implements RecipeSerializer<AxeShapedRecipe> {
        private static final MapCodec<AxeShapedRecipe> CODEC = RecipeSerializer.SHAPED_RECIPE.codec().xmap(AxeShapedRecipe::new, r -> r);
        private static final StreamCodec<RegistryFriendlyByteBuf, AxeShapedRecipe> STREAM_CODEC =
                RecipeSerializer.SHAPED_RECIPE.streamCodec().map(AxeShapedRecipe::new, r -> r);

        @Override
        public MapCodec<AxeShapedRecipe> codec() {
            return CODEC;
        }

        @Override
        public StreamCodec<RegistryFriendlyByteBuf, AxeShapedRecipe> streamCodec() {
            return STREAM_CODEC;
        }
    }
}
