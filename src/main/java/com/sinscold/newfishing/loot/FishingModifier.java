package com.sinscold.newfishing.loot;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.sinscold.newfishing.Config;
import com.sinscold.newfishing.registry.ModItems;

import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;
import net.neoforged.neoforge.common.loot.IGlobalLootModifier;
import net.neoforged.neoforge.common.loot.LootModifier;

/**
 * Глобальный модификатор ванильной рыбалки: ванильного «сокровища» (лук, зачарованная книга, зачарованная удочка, бирка,
 * раковина наутилуса, седло) больше нет, вместо него с шансом {@link Config#waterCrateChance()} выпадает водяной ящик
 * (иначе предмет просто пропадает). Содержимое ящика: loot_table/chests/water_crate.json.
 * Под эффектом «Удача» ещё +2,5% за уровень, что весь улов заменит водяной ящик (LuckBonus).
 * Лут по биомам временно убран (был в коммите «Торговля рыбаков, пиксельная леска, рыбалка по биомам», файл loot/FishingBiomes.java).
 */
public class FishingModifier extends LootModifier {
    public static final MapCodec<FishingModifier> CODEC =
            RecordCodecBuilder.mapCodec(inst -> codecStart(inst).apply(inst, FishingModifier::new));

    public FishingModifier(LootItemCondition[] conditions) {
        super(conditions);
    }

    private static boolean isTreasure(ItemStack stack) {
        return stack.is(Items.BOW) || stack.is(Items.ENCHANTED_BOOK) || stack.is(Items.NAME_TAG)
                || stack.is(Items.NAUTILUS_SHELL) || stack.is(Items.SADDLE)
                // удочка в мусоре не зачарована, а в сокровище зачарована
                || (stack.is(Items.FISHING_ROD) && stack.isEnchanted());
    }

    /** Водяной ящик, а в новогодний период с шансом {@link Config#giftChance()} подарок. */
    private static ItemStack crateOrGift(LootContext context) {
        if (com.sinscold.newfishing.event.NewYear.isActive() && context.getRandom().nextDouble() < Config.giftChance()) {
            return new ItemStack(ModItems.GIFT_CRATE.get());
        }
        return new ItemStack(ModItems.LOCKED_WATER_CRATE.get());
    }

    private static boolean isFish(ItemStack stack) {
        return stack.is(Items.COD) || stack.is(Items.SALMON) || stack.is(Items.PUFFERFISH) || stack.is(Items.TROPICAL_FISH);
    }

    /** В тёплом океане (биом точки поплавка) первая выловленная рыба с шансом {@link Config#seaUrchinChance()} оказывается морским ежом. */
    private void addSeaUrchin(ObjectArrayList<ItemStack> result, LootContext context) {
        net.minecraft.world.phys.Vec3 origin = context.getParamOrNull(net.minecraft.world.level.storage.loot.parameters.LootContextParams.ORIGIN);
        if (origin == null) return;
        if (!context.getLevel().getBiome(net.minecraft.core.BlockPos.containing(origin)).is(net.minecraft.world.level.biome.Biomes.WARM_OCEAN)) return;
        for (int i = 0; i < result.size(); i++) {
            if (isFish(result.get(i))) {
                if (context.getRandom().nextDouble() < Config.seaUrchinChance()) {
                    result.set(i, new ItemStack(ModItems.SEA_URCHIN.get()));
                }
                return;
            }
        }
    }

    /**
     * Если на крючке наживка из тега newfishing:baits/old_fish (хлеб) или ловят под землёй (шахта, пещера, подземелье), любая рыба улова (тег minecraft:fishes)
     * оказывается старой сырой рыбой. Действует и для удочки в руках, и для раздатчика.
     */
    private static void replaceWithOldFish(ObjectArrayList<ItemStack> result, LootContext context) {
        ItemStack rod = context.getParamOrNull(net.minecraft.world.level.storage.loot.parameters.LootContextParams.TOOL);
        boolean bait = rod != null && com.sinscold.newfishing.item.RodMods.get(rod).bait().is(com.sinscold.newfishing.registry.ModTags.OLD_FISH_BAITS);
        net.minecraft.world.phys.Vec3 origin = context.getParamOrNull(net.minecraft.world.level.storage.loot.parameters.LootContextParams.ORIGIN);
        if (!bait && (origin == null || !com.sinscold.newfishing.world.FishWaters.isUnderground(context.getLevel(), net.minecraft.core.BlockPos.containing(origin)))) return;
        result.replaceAll(stack -> stack.is(net.minecraft.tags.ItemTags.FISHES)
                ? new ItemStack(ModItems.OLD_FISH.get(), stack.getCount()) : stack);
    }

    @Override
    protected ObjectArrayList<ItemStack> doApply(ObjectArrayList<ItemStack> generatedLoot, LootContext context) {
        ObjectArrayList<ItemStack> result = new ObjectArrayList<>();
        // эффект «Удача»: +2,5% за уровень, что вместо обычного улова попадётся водяной ящик
        net.minecraft.world.entity.Entity entity = context.getParamOrNull(net.minecraft.world.level.storage.loot.parameters.LootContextParams.THIS_ENTITY);
        net.minecraft.world.entity.player.Player owner = entity instanceof net.minecraft.world.entity.projectile.FishingHook hook ? hook.getPlayerOwner() : null;
        int luck = LuckBonus.level(owner);
        if (luck > 0 && generatedLoot.stream().noneMatch(FishingModifier::isTreasure)
                && context.getRandom().nextDouble() < LuckBonus.crateBonus(luck) * LuckBonus.fishingMultiplier(owner)) {
            result.add(crateOrGift(context));
            return result;
        }
        for (ItemStack stack : generatedLoot) {
            if (!isTreasure(stack)) {
                result.add(stack);
            } else if (context.getRandom().nextDouble() < Config.waterCrateChance()) {
                result.add(crateOrGift(context));
            }
        }
        replaceWithOldFish(result, context); // до морского ежа: на хлеб ловится только старая рыба
        this.addSeaUrchin(result, context);
        if (context.getRandom().nextDouble() < Config.beerCrateChance()) {
            result.add(new ItemStack(ModItems.BEER_CRATE.get()));
        }
        return result;
    }

    @Override
    public MapCodec<? extends IGlobalLootModifier> codec() {
        return CODEC;
    }
}
