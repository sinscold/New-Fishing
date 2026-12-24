package com.sinscold.newfishing.registry;

import com.sinscold.newfishing.NewFishing;

import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionContents;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

@net.neoforged.fml.common.EventBusSubscriber(modid = NewFishing.MODID)
public final class ModCreativeTabs {
    public static final DeferredRegister<CreativeModeTab> TABS =
            DeferredRegister.create(Registries.CREATIVE_MODE_TAB, NewFishing.MODID);

    public static final DeferredHolder<CreativeModeTab, CreativeModeTab> MAIN = TABS.register("main",
            () -> CreativeModeTab.builder()
                    .title(Component.translatable("itemGroup.newfishing"))
                    .withTabsBefore(CreativeModeTabs.SPAWN_EGGS)
                    .icon(() -> ModItems.FISHING_HOOK.get().getDefaultInstance())
                    .displayItems((parameters, output) -> {
                        // порядок по скриншоту Синса (9 в ряд)
                        output.accept(Items.FISHING_ROD);
                        output.accept(ModItems.IRON_FISHING_ROD.get());
                        output.accept(ModItems.candyRod());
                        output.accept(ModItems.BUG_NET.get());
                        output.accept(ModItems.HARPOON.get());
                        output.accept(ModItems.FISHING_LINE.get());
                        output.accept(ModItems.GARLAND_LINE.get());
                        output.accept(ModItems.NETHERITE_LINE.get());
                        output.accept(ModItems.PHANTOM_LINE.get());
                        output.accept(ModItems.FISHING_HOOK.get());
                        // крючки и безделушки
                        output.accept(ModItems.ORNAMENT_HOOK.get());
                        output.accept(ModItems.NETHERITE_HOOK.get());
                        output.accept(ModItems.WHITE_PEARL_HOOK.get());
                        output.accept(ModItems.BLACK_PEARL_HOOK.get());
                        output.accept(ModItems.PINK_PEARL_HOOK.get());
                        output.accept(ModItems.ENDER_HOOK.get());
                        output.accept(ModItems.MECHANICAL_HOOK.get());
                        if (ModItems.TRINKET_POUCH != null) {
                            output.accept(ModItems.TRINKET_POUCH.get());
                        }
                        output.accept(Items.AMETHYST_SHARD);
                        output.accept(ModItems.WHITE_PEARL.get());
                        output.accept(Items.ENDER_EYE);
                        output.accept(ModItems.HORSESHOE.get());
                        output.accept(ModItems.BLACK_PEARL.get());
                        output.accept(Items.ENDER_PEARL);
                        output.accept(ModItems.PINK_PEARL.get());
                        output.accept(ModItems.FOUR_LEAF_CLOVER.get());
                        // наживка
                        if (ModItems.BAIT_BAG != null) {
                            output.accept(ModItems.BAIT_BAG.get());
                        }
                        output.accept(ModItems.FISH_FEED_BUCKET.get());
                        output.accept(Items.CARROT);
                        output.accept(ModItems.BEGINNER_BAIT.get());
                        output.accept(ModItems.AMATEUR_BAIT.get());
                        output.accept(ModItems.URCHIN_PULP.get());
                        output.accept(Items.WARPED_FUNGUS);
                        output.accept(ModItems.WORM.get());
                        output.accept(ModItems.FAT_GRUB.get());
                        output.accept(com.sinscold.newfishing.item.CapturedMobs.plain(ModEntities.BEETLE.get(), null));
                        output.accept(com.sinscold.newfishing.item.CapturedMobs.plain(net.minecraft.world.entity.EntityType.ENDERMITE, null));
                        output.accept(ModItems.PRO_BAIT.get());
                        // улов и материалы
                        output.accept(ModItems.LAVACARP.get());
                        output.accept(ModItems.OBSIDIAN_CATFISH.get());
                        output.accept(ModItems.VOID_PIKE.get());
                        output.accept(ModItems.PHANTOM_RAY.get());
                        output.accept(ModItems.OYSTER.get());
                        output.accept(ModItems.SEA_URCHIN.get());
                        output.accept(ModItems.GOLD_STRING.get());
                        output.accept(ModItems.NETHERITE_DUST.get());
                        output.accept(ModItems.BLIND_EYE.get());
                        output.accept(ModItems.VOID_PIKE_GUTS.get());
                        // блоки
                        output.accept(ModItems.CLOVER.get());
                        output.accept(ModItems.EATEN_OAK_LOG.get());
                        output.accept(ModItems.EATEN_ACACIA_LOG.get());
                        output.accept(ModItems.EATEN_JUNGLE_LOG.get());
                        output.accept(ModItems.BURIED_BEETLE_SAND.get());
                        output.accept(ModItems.BURIED_BEETLE_RED_SAND.get());
                        output.accept(ModItems.WREATH.get());
                        output.accept(ModItems.GIFT_CRATE.get());
                        output.accept(ModItems.LOCKED_WATER_CRATE.get());
                        output.accept(ModItems.LOCKED_LAVA_CRATE.get());
                        output.accept(ModItems.WATER_CRATE.get());
                        output.accept(ModItems.LAVA_CRATE.get());
                        output.accept(ModItems.OVERSEER.get());
                        // еда
                        output.accept(ModItems.VOID_PIKE_FILLET.get());
                        output.accept(ModItems.OBSIDIAN_CATFISH_FILLET.get());
                        output.accept(ModItems.COOKED_OBSIDIAN_CATFISH_FILLET.get());
                        output.accept(ModItems.MUSSEL_MEAT.get());
                        output.accept(ModItems.GINGERBREAD_MAN.get());
                        output.accept(ModItems.CANDY_CANE.get());
                        output.accept(ModItems.HOT_MILK.get());
                        // зелья (временно здесь, в общей вкладке мода): только обычная бутылка, без взрывного и туманного
                        output.accept(PotionContents.createItemStack(Items.POTION, ModPotions.RETURN));
                        output.accept(PotionContents.createItemStack(Items.POTION, ModPotions.INFERNO));
                        output.accept(PotionContents.createItemStack(Items.POTION, ModPotions.LONG_INFERNO));
                        output.accept(PotionContents.createItemStack(Items.POTION, ModPotions.STRONG_INFERNO));
                        output.accept(PotionContents.createItemStack(Items.POTION, ModPotions.SONAR));
                        output.accept(PotionContents.createItemStack(Items.POTION, net.minecraft.world.item.alchemy.Potions.LUCK));
                        output.accept(PotionContents.createItemStack(Items.POTION, ModPotions.STRONG_LUCK));
                        // снаряжение и яйца призыва
                        output.accept(ModItems.HORSESHOE_ARMOR.get());
                        output.accept(ModItems.SANTA_HAT.get());
                        output.accept(ModItems.UGLY_SWEATER.get());
                        output.accept(ModItems.BEETLE_SPAWN_EGG.get());
                        output.accept(ModItems.KILLER_BEETLE_SPAWN_EGG.get());
                    }).build());

    /** Ящик пива лежит ещё и в ванильной вкладке «Еда и напитки». */
    @net.neoforged.bus.api.SubscribeEvent
    static void onBuildContents(net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent event) {
        if (event.getTabKey() == CreativeModeTabs.TOOLS_AND_UTILITIES) {
            // после удочки: железная удочка, сачок, леска, сигнальный поплавок, крючок (вставляем с конца, каждый сразу после удочки)
            net.minecraft.world.item.ItemStack rod = new net.minecraft.world.item.ItemStack(Items.FISHING_ROD);
            for (net.minecraft.world.item.Item item : new net.minecraft.world.item.Item[] {ModItems.FISHING_HOOK.get(), ModItems.MECHANICAL_HOOK.get(),
                    ModItems.FISHING_LINE.get(), ModItems.BUG_NET.get(), ModItems.IRON_FISHING_ROD.get()}) {
                event.insertAfter(rod, new net.minecraft.world.item.ItemStack(item), CreativeModeTab.TabVisibility.PARENT_AND_SEARCH_TABS);
            }
        }
        if (event.getTabKey() == CreativeModeTabs.REDSTONE_BLOCKS) {
            event.insertAfter(new net.minecraft.world.item.ItemStack(Items.OBSERVER), new net.minecraft.world.item.ItemStack(ModItems.OVERSEER.get()),
                    CreativeModeTab.TabVisibility.PARENT_AND_SEARCH_TABS);
        }
        if (event.getTabKey() == CreativeModeTabs.COMBAT) {
            event.insertAfter(new net.minecraft.world.item.ItemStack(Items.TRIDENT), new net.minecraft.world.item.ItemStack(ModItems.HARPOON.get()),
                    CreativeModeTab.TabVisibility.PARENT_AND_SEARCH_TABS);
        }
        if (event.getTabKey() == CreativeModeTabs.SPAWN_EGGS) {
            // яйца жуков сразу после последнего ванильного яйца
            net.minecraft.world.item.ItemStack last = new net.minecraft.world.item.ItemStack(Items.ZOMBIFIED_PIGLIN_SPAWN_EGG);
            event.insertAfter(last, new net.minecraft.world.item.ItemStack(ModItems.KILLER_BEETLE_SPAWN_EGG.get()), CreativeModeTab.TabVisibility.PARENT_AND_SEARCH_TABS);
            event.insertAfter(last, new net.minecraft.world.item.ItemStack(ModItems.BEETLE_SPAWN_EGG.get()), CreativeModeTab.TabVisibility.PARENT_AND_SEARCH_TABS);
        }
        if (event.getTabKey() == CreativeModeTabs.FOOD_AND_DRINKS) {
            event.accept(ModItems.BEER_CRATE.get());
            event.accept(ModItems.CIGARETTE_PACK.get());
            event.accept(ModItems.OLD_FISH.get());
            event.accept(ModItems.COOKED_OLD_FISH.get());
        }
        // морковка и гриб на палке достаются только командой /give (в удочку они вкладываются как приманка)
        for (net.minecraft.world.item.Item item : new net.minecraft.world.item.Item[] {Items.CARROT_ON_A_STICK, Items.WARPED_FUNGUS_ON_A_STICK}) {
            event.remove(new net.minecraft.world.item.ItemStack(item), CreativeModeTab.TabVisibility.PARENT_AND_SEARCH_TABS);
        }
        // зелье сонара бывает только обычным: ванильные вкладки сами добавляют взрывное, туманное и стрелу, убираем их
        for (net.minecraft.world.item.Item item : new net.minecraft.world.item.Item[] {Items.SPLASH_POTION, Items.LINGERING_POTION, Items.TIPPED_ARROW}) {
            event.remove(PotionContents.createItemStack(item, ModPotions.SONAR), CreativeModeTab.TabVisibility.PARENT_AND_SEARCH_TABS);
        }
    }

    private ModCreativeTabs() {}
}
