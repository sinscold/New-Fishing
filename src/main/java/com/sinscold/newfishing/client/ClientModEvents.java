package com.sinscold.newfishing.client;

import com.sinscold.newfishing.NewFishing;
import com.sinscold.newfishing.item.RodMods;

import net.minecraft.client.renderer.item.ItemProperties;
import com.sinscold.newfishing.registry.ModBlockEntities;
import com.sinscold.newfishing.registry.ModEntities;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Items;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.extensions.common.IClientItemExtensions;
import net.neoforged.neoforge.client.extensions.common.RegisterClientExtensionsEvent;
import com.sinscold.newfishing.registry.ModItems;
import net.neoforged.neoforge.client.event.RegisterClientTooltipComponentFactoriesEvent;

/** Клиентские события мод-шины. */
@EventBusSubscriber(modid = NewFishing.MODID, value = Dist.CLIENT)
public final class ClientModEvents {
    @SubscribeEvent
    static void onRegisterTooltips(RegisterClientTooltipComponentFactoriesEvent event) {
        event.register(RodMods.class, ClientRodModsTooltip::new);
        event.register(com.sinscold.newfishing.item.BaitBag.Contents.class, ClientRodModsTooltip::forBag);
    }

    /** Ящики в инвентаре и в руке рисуются моделью, а не спрайтом. */
    @SubscribeEvent
    static void onRegisterClientExtensions(RegisterClientExtensionsEvent event) {
        event.registerItem(new IClientItemExtensions() {
            private CrateItemRenderer renderer;

            @Override
            public BlockEntityWithoutLevelRenderer getCustomRenderer() {
                if (renderer == null) {
                    renderer = new CrateItemRenderer(Minecraft.getInstance().getBlockEntityRenderDispatcher(), new net.minecraft.client.model.geom.EntityModelSet());
                }
                return renderer;
            }
        }, ModItems.WATER_CRATE.get(), ModItems.LAVA_CRATE.get(), ModItems.GIFT_CRATE.get(), ModItems.LOCKED_WATER_CRATE.get(), ModItems.LOCKED_LAVA_CRATE.get());
    }

    /** Колпак питомцам: слой модели и добавление слоя в рендереры кошки, собаки и лошади. */
    @SubscribeEvent
    static void onRegisterHatLayer(net.neoforged.neoforge.client.event.EntityRenderersEvent.RegisterLayerDefinitions event) {
        event.registerLayerDefinition(SantaHatLayer.LAYER, SantaHatLayer::createLayer);
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    @SubscribeEvent
    static void onAddHatLayers(net.neoforged.neoforge.client.event.EntityRenderersEvent.AddLayers event) {
        for (net.minecraft.world.entity.EntityType<?> type : java.util.List.of(net.minecraft.world.entity.EntityType.CAT,
                net.minecraft.world.entity.EntityType.WOLF, net.minecraft.world.entity.EntityType.HORSE)) {
            if (event.getRenderer(type) instanceof net.minecraft.client.renderer.entity.LivingEntityRenderer renderer) {
                renderer.addLayer(new SantaHatLayer(renderer, event.getEntityModels().bakeLayer(SantaHatLayer.LAYER)));
            }
        }
    }

    /** При выходе из мира забываем, у кого был колпак. */
    @SubscribeEvent
    static void onLoggingOut(net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent.LoggingOut event) {
        com.sinscold.newfishing.event.SantaHats.clearClient();
    }

    /** Пойманный моб рисуется значком из головы моба. */
    @SubscribeEvent
    static void onRegisterCapturedMob(RegisterClientExtensionsEvent event) {
        event.registerItem(new IClientItemExtensions() {
            private CapturedMobItemRenderer renderer;

            @Override
            public BlockEntityWithoutLevelRenderer getCustomRenderer() {
                if (renderer == null) {
                    renderer = new CapturedMobItemRenderer(Minecraft.getInstance().getBlockEntityRenderDispatcher(), new net.minecraft.client.model.geom.EntityModelSet());
                }
                return renderer;
            }
        }, ModItems.CAPTURED_MOB.get());
    }

    /** Лавовый поплавок рисуется ванильным рендерером (своя 3D-модель — позже). */
    @SubscribeEvent
    static void onRegisterRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(ModEntities.NETHERITE_FISHING_HOOK.get(), BobberRenderer::new);
        // ванильный поплавок тоже рисуется нашей 3D-моделью
        event.registerEntityRenderer(net.minecraft.world.entity.EntityType.FISHING_BOBBER, BobberRenderer::new);
        event.registerEntityRenderer(ModEntities.BLIND_EYE.get(), net.minecraft.client.renderer.entity.ThrownItemRenderer::new);
        event.registerEntityRenderer(ModEntities.RETURN_PORTAL.get(), ReturnPortalRenderer::new);
        event.registerEntityRenderer(ModEntities.AUTO_FISHING_HOOK.get(), AutoHookRenderer::new);
        event.registerEntityRenderer(ModEntities.HARPOON.get(), HarpoonRenderer::new);
        event.registerEntityRenderer(ModEntities.BEETLE.get(), BeetleRenderer::new);
        event.registerEntityRenderer(ModEntities.KILLER_BEETLE.get(), BeetleRenderer::new);
        event.registerBlockEntityRenderer(ModBlockEntities.CRATE.get(), CrateRenderer::new);
    }

    /** Частицы, лежащие на воде: круги и прикормка. */
    @SubscribeEvent
    static void onRegisterParticles(net.neoforged.neoforge.client.event.RegisterParticleProvidersEvent event) {
        event.registerSpriteSet(com.sinscold.newfishing.registry.ModParticles.WATER_RING.get(),
                sprites -> (type, level, x, y, z, dx, dy, dz) -> FloatingParticle.ring(level, x, y, z, sprites));
        event.registerSpriteSet(com.sinscold.newfishing.registry.ModParticles.FISH_FEED.get(),
                sprites -> (type, level, x, y, z, dx, dy, dz) -> FloatingParticle.feed(level, x, y, z, sprites));
    }

    /** Свойство модели удочки: какой спрайт показывать (см. RodMods.visualState). */
    @SubscribeEvent
    static void onClientSetup(FMLClientSetupEvent event) {
        event.enqueueWork(() -> ItemProperties.register(Items.FISHING_ROD,
                ResourceLocation.fromNamespaceAndPath(NewFishing.MODID, "rod_state"),
                (stack, level, entity, seed) -> RodMods.get(stack).visualState()));
        // железная удочка: тот же конструктор, свои виды
        event.enqueueWork(() -> ItemProperties.register(ModItems.IRON_FISHING_ROD.get(),
                ResourceLocation.fromNamespaceAndPath(NewFishing.MODID, "rod_state"),
                (stack, level, entity, seed) -> RodMods.get(stack).ironVisualState()));
        // сумка для наживки на поясе (только если Curios установлен)
        if (com.sinscold.newfishing.compat.CuriosCompat.isLoaded()) {
            event.enqueueWork(BaitBagRenderer::register);
            event.enqueueWork(TrinketPouchRenderer::register);
        }
        // состояние пачки сигарет: 0 полная, 1 неполная, 2 пустая (предикаты в модели срабатывают при значении «не меньше»)
        event.enqueueWork(() -> ItemProperties.register(ModItems.CIGARETTE_PACK.get(),
                ResourceLocation.fromNamespaceAndPath(NewFishing.MODID, "pack_state"),
                (stack, level, entity, seed) -> {
                    int count = com.sinscold.newfishing.item.CigarettePackItem.count(stack);
                    return count <= 0 ? 2.0F : count >= com.sinscold.newfishing.item.CigarettePackItem.MAX ? 0.0F : 1.0F;
                }));
        // сачок во время взмаха рисуется спрайтом bug_net-rotated
        event.enqueueWork(() -> ItemProperties.register(ModItems.BUG_NET.get(),
                ResourceLocation.fromNamespaceAndPath(NewFishing.MODID, "swinging"),
                (stack, level, entity, seed) -> entity != null && entity.swinging && entity.getItemInHand(entity.swingingArm) == stack ? 1.0F : 0.0F));
        // гарпун без снаряда, пока тот летит или сидит в цели
        event.enqueueWork(() -> ItemProperties.register(ModItems.HARPOON.get(),
                ResourceLocation.fromNamespaceAndPath(NewFishing.MODID, "fired"),
                (stack, level, entity, seed) -> entity != null && (entity.getMainHandItem() == stack || entity.getOffhandItem() == stack)
                        && com.sinscold.newfishing.entity.HarpoonLink.firedBy(entity) != null ? 1.0F : 0.0F));
        // вид лески для модели закинутой удочки
        event.enqueueWork(() -> ItemProperties.register(Items.FISHING_ROD,
                ResourceLocation.fromNamespaceAndPath(NewFishing.MODID, "rod_line"),
                (stack, level, entity, seed) -> RodMods.get(stack).lineKind()));
    }

    private ClientModEvents() {}
}
