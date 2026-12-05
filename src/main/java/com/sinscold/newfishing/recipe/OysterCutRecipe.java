package com.sinscold.newfishing.recipe;

import com.sinscold.newfishing.registry.ModItems;
import com.sinscold.newfishing.registry.ModRecipeSerializers;

import net.minecraft.core.HolderLookup;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeSerializer;

/**
 * Устрица + нож = мясо мидии; с шансом 10% в слоте устрицы остаётся жемчуг (как на разделочной доске Farmer's Delight,
 * `recipe/compat/oyster_cutting_board.json`).
 */
public class OysterCutRecipe extends AbstractKnifeCutRecipe {
    public static final float PEARL_CHANCE = 0.1F;

    public OysterCutRecipe(CraftingBookCategory category) {
        super(category);
    }

    @Override
    protected boolean isFish(ItemStack stack) {
        return stack.is(ModItems.OYSTER.get());
    }

    @Override
    protected ItemStack leftover() {
        return java.util.concurrent.ThreadLocalRandom.current().nextFloat() < PEARL_CHANCE
                ? new ItemStack(ModItems.PEARL.get()) : ItemStack.EMPTY;
    }

    @Override
    public ItemStack assemble(CraftingInput input, HolderLookup.Provider registries) {
        return new ItemStack(ModItems.MUSSEL_MEAT.get());
    }

    /** Не «особый» рецепт: JEI и книга рецептов показывают его по ингредиентам и результату. */
    @Override
    public boolean isSpecial() {
        return false;
    }

    @Override
    public net.minecraft.core.NonNullList<net.minecraft.world.item.crafting.Ingredient> getIngredients() {
        return net.minecraft.core.NonNullList.of(net.minecraft.world.item.crafting.Ingredient.EMPTY, net.minecraft.world.item.crafting.Ingredient.of(ModItems.OYSTER.get()), net.minecraft.world.item.crafting.Ingredient.of(com.sinscold.newfishing.registry.ModTags.KNIVES));
    }

    @Override
    public ItemStack getResultItem(HolderLookup.Provider registries) {
        return new ItemStack(ModItems.MUSSEL_MEAT.get());
    }

    @Override
    public RecipeSerializer<?> getSerializer() {
        return ModRecipeSerializers.OYSTER_CUT.get();
    }
}
