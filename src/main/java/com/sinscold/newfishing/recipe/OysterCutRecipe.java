package com.sinscold.newfishing.recipe;

import com.sinscold.newfishing.registry.ModItems;
import com.sinscold.newfishing.registry.ModRecipeSerializers;

import net.minecraft.core.HolderLookup;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeSerializer;

/**
 * Устрица + нож = мясо мидии; в слоте устрицы может остаться жемчуг: розовый 1%, чёрный 5%, белый 10% (на верстаке
 * слот один, поэтому выпадает не больше одной жемчужины; на разделочной доске Farmer's Delight шансы независимые,
 * `recipe/compat/oyster_cutting_board.json`).
 */
public class OysterCutRecipe extends AbstractKnifeCutRecipe {
    public static final float PINK_PEARL_CHANCE = 0.01F;
    public static final float BLACK_PEARL_CHANCE = 0.05F;
    public static final float WHITE_PEARL_CHANCE = 0.10F;

    public OysterCutRecipe(CraftingBookCategory category) {
        super(category);
    }

    @Override
    protected boolean isFish(ItemStack stack) {
        return stack.is(ModItems.OYSTER.get());
    }

    @Override
    protected ItemStack leftover() {
        float roll = java.util.concurrent.ThreadLocalRandom.current().nextFloat();
        if (roll < PINK_PEARL_CHANCE) return new ItemStack(ModItems.PINK_PEARL.get());
        if (roll < PINK_PEARL_CHANCE + BLACK_PEARL_CHANCE) return new ItemStack(ModItems.BLACK_PEARL.get());
        if (roll < PINK_PEARL_CHANCE + BLACK_PEARL_CHANCE + WHITE_PEARL_CHANCE) return new ItemStack(ModItems.WHITE_PEARL.get());
        return ItemStack.EMPTY;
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
