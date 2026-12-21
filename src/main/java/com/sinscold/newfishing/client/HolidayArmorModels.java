package com.sinscold.newfishing.client;

import com.sinscold.newfishing.NewFishing;
import com.sinscold.newfishing.registry.ModItems;

import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.extensions.common.IClientItemExtensions;
import net.neoforged.neoforge.client.extensions.common.RegisterClientExtensionsEvent;

/**
 * Модели Синса для новогодней одежды на игроке (и на других человекоподобных: стойка, зомби):
 * уродливый свитер (models-src/ugly_sweater.bbmodel: тело и руки, у рук два варианта — широкие и тонкие, по модели скина игрока)
 * и колпак (models-src/santa_hat.bbmodel: полоса вокруг головы, поля, конус, свисающий конец и помпон).
 * Текстуры 64×64 вынуты из моделей в textures/models/armor/ugly_sweater_layer_1.png и santa_hat_layer_1.png (их берёт ванильный слой брони).
 * Раскладка развёртки (box UV) та же, что в Blockbench, поэтому кубы задаются ванильными addBox с texOffs из модели.
 */
@EventBusSubscriber(modid = NewFishing.MODID, value = Dist.CLIENT, bus = EventBusSubscriber.Bus.MOD)
public final class HolidayArmorModels {
    static final ModelLayerLocation SWEATER_WIDE = layer("ugly_sweater_wide");
    static final ModelLayerLocation SWEATER_SLIM = layer("ugly_sweater_slim");
    static final ModelLayerLocation HAT = layer("santa_hat_player");

    /** Раздутие нижнего слоя свитера (в модели 0): чтобы свитер лежал поверх кожи и куртки скина (0,25), а не мерцал с ними. */
    private static final float BASE = 0.3F;
    /** Раздутие верхнего слоя свитера (в модели 0,25, сверху добавлено то же BASE). */
    private static final float OUTER = 0.25F + BASE;
    /** Полоса колпака вокруг головы (в модели 0,5, чуть больше, чтобы не мерцать со слоем шляпы скина). */
    private static final float HAT_BAND = 0.6F;

    private static HumanoidModel<LivingEntity> sweaterWide;
    private static HumanoidModel<LivingEntity> sweaterSlim;
    private static HumanoidModel<LivingEntity> hat;

    private static ModelLayerLocation layer(String name) {
        return new ModelLayerLocation(ResourceLocation.fromNamespaceAndPath(NewFishing.MODID, name), "main");
    }

    @SubscribeEvent
    static void onRegisterLayers(EntityRenderersEvent.RegisterLayerDefinitions event) {
        event.registerLayerDefinition(SWEATER_WIDE, () -> sweater(false));
        event.registerLayerDefinition(SWEATER_SLIM, () -> sweater(true));
        event.registerLayerDefinition(HAT, HolidayArmorModels::playerHat);
    }

    /** Модели пересобираются при перезагрузке ресурсов. */
    @SubscribeEvent
    static void onAddLayers(EntityRenderersEvent.AddLayers event) {
        sweaterWide = new HumanoidModel<>(event.getEntityModels().bakeLayer(SWEATER_WIDE));
        sweaterSlim = new HumanoidModel<>(event.getEntityModels().bakeLayer(SWEATER_SLIM));
        hat = new HumanoidModel<>(event.getEntityModels().bakeLayer(HAT));
    }

    @SubscribeEvent
    static void onRegisterExtensions(RegisterClientExtensionsEvent event) {
        event.registerItem(new IClientItemExtensions() {
            @Override
            public HumanoidModel<?> getHumanoidArmorModel(LivingEntity entity, ItemStack stack, EquipmentSlot slot, HumanoidModel<?> original) {
                boolean slim = entity instanceof AbstractClientPlayer player && player.getSkin().model() == PlayerSkin.Model.SLIM;
                HumanoidModel<LivingEntity> model = slim ? sweaterSlim : sweaterWide;
                return model != null ? model : original;
            }
        }, ModItems.UGLY_SWEATER.get());
        event.registerItem(new IClientItemExtensions() {
            @Override
            public HumanoidModel<?> getHumanoidArmorModel(LivingEntity entity, ItemStack stack, EquipmentSlot slot, HumanoidModel<?> original) {
                return hat != null ? hat : original;
            }
        }, ModItems.SANTA_HAT.get());
    }

    /** Пустые части человекоподобной модели (HumanoidModel требует все семь). */
    private static PartDefinition humanoidRoot(MeshDefinition mesh, boolean head, boolean body, boolean arms) {
        PartDefinition root = mesh.getRoot();
        if (!head) root.addOrReplaceChild("head", CubeListBuilder.create(), PartPose.ZERO);
        root.addOrReplaceChild("hat", CubeListBuilder.create(), PartPose.ZERO);
        if (!body) root.addOrReplaceChild("body", CubeListBuilder.create(), PartPose.ZERO);
        if (!arms) {
            root.addOrReplaceChild("right_arm", CubeListBuilder.create(), PartPose.offset(-5.0F, 2.0F, 0.0F));
            root.addOrReplaceChild("left_arm", CubeListBuilder.create(), PartPose.offset(5.0F, 2.0F, 0.0F));
        }
        root.addOrReplaceChild("right_leg", CubeListBuilder.create(), PartPose.offset(-1.9F, 12.0F, 0.0F));
        root.addOrReplaceChild("left_leg", CubeListBuilder.create(), PartPose.offset(1.9F, 12.0F, 0.0F));
        return root;
    }

    /** Свитер: тело (развёртка 0,0 и слой 0,16), руки широкие (24,0 / 24,16 и 0,32 / 16,32) или тонкие (40,16 / 46,32 и 32,32 / 40,0). */
    static LayerDefinition sweater(boolean slim) {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = humanoidRoot(mesh, false, true, true);
        CubeDeformation base = new CubeDeformation(BASE);
        CubeDeformation outer = new CubeDeformation(OUTER);
        root.addOrReplaceChild("body", CubeListBuilder.create()
                .texOffs(0, 0).addBox(-4.0F, 0.0F, -2.0F, 8.0F, 12.0F, 4.0F, base)
                .texOffs(0, 16).addBox(-4.0F, 0.0F, -2.0F, 8.0F, 12.0F, 4.0F, outer), PartPose.ZERO);
        if (slim) {
            root.addOrReplaceChild("right_arm", CubeListBuilder.create()
                    .texOffs(40, 16).addBox(-2.0F, -2.0F, -2.0F, 3.0F, 12.0F, 4.0F, base)
                    .texOffs(46, 32).addBox(-2.0F, -2.0F, -2.0F, 3.0F, 12.0F, 4.0F, outer), PartPose.offset(-5.0F, 2.5F, 0.0F));
            root.addOrReplaceChild("left_arm", CubeListBuilder.create()
                    .texOffs(32, 32).addBox(-1.0F, -2.0F, -2.0F, 3.0F, 12.0F, 4.0F, base)
                    .texOffs(40, 0).addBox(-1.0F, -2.0F, -2.0F, 3.0F, 12.0F, 4.0F, outer), PartPose.offset(5.0F, 2.5F, 0.0F));
        } else {
            root.addOrReplaceChild("right_arm", CubeListBuilder.create()
                    .texOffs(24, 0).addBox(-3.0F, -2.0F, -2.0F, 4.0F, 12.0F, 4.0F, base)
                    .texOffs(24, 16).addBox(-3.0F, -2.0F, -2.0F, 4.0F, 12.0F, 4.0F, outer), PartPose.offset(-5.0F, 2.0F, 0.0F));
            root.addOrReplaceChild("left_arm", CubeListBuilder.create()
                    .texOffs(0, 32).addBox(-1.0F, -2.0F, -2.0F, 4.0F, 12.0F, 4.0F, base)
                    .texOffs(16, 32).addBox(-1.0F, -2.0F, -2.0F, 4.0F, 12.0F, 4.0F, outer), PartPose.offset(5.0F, 2.0F, 0.0F));
        }
        return LayerDefinition.create(mesh, 64, 64);
    }

    /** Колпак на голове игрока: координаты головы (шарнир на шее, макушка на y −8). Куб «голова» модели пустой и не рисуется. */
    static LayerDefinition playerHat() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = humanoidRoot(mesh, true, false, false);
        PartDefinition head = root.addOrReplaceChild("head", CubeListBuilder.create()
                .texOffs(0, 16).addBox(-4.0F, -8.0F, -4.0F, 8.0F, 8.0F, 8.0F, new CubeDeformation(HAT_BAND)), PartPose.ZERO);
        addHatTop(head, 0.0F);
        return LayerDefinition.create(mesh, 64, 64);
    }

    /**
     * Верх колпака из модели Синса (кость bone): поля, конус, свисающий конец и помпон. {@code dy} — сдвиг по Y:
     * 0 для головы игрока (макушка на y −8), 8 — макушка в точке 0 (для питомцев).
     * Перевод из Blockbench: y = 24 − y_bb (голова игрока стоит на 24 пикселях), x и z как есть (кубы симметричны по X).
     */
    static void addHatTop(PartDefinition parent, float dy) {
        // поля: (−4; 31,25; −4)…(4; 33,25; 4), наклон 5° вокруг X через (0; 31,25; 0)
        parent.addOrReplaceChild("hat_brim", CubeListBuilder.create().texOffs(32, 0).addBox(-4.0F, -2.0F, -4.0F, 8.0F, 2.0F, 8.0F),
                PartPose.offsetAndRotation(0.0F, -7.25F + dy, 0.0F, (float) Math.toRadians(-5.0), 0.0F, 0.0F));
        // конус: (−3,5; 28; −3)…(3,5; 35; 6)
        parent.addOrReplaceChild("hat_cone", CubeListBuilder.create().texOffs(0, 32).addBox(-3.5F, -11.0F + dy, -3.0F, 7.0F, 7.0F, 9.0F), PartPose.ZERO);
        // свисающий конец: (−3; 26; 4)…(3; 34; 8)
        parent.addOrReplaceChild("hat_tail", CubeListBuilder.create().texOffs(32, 10).addBox(-3.0F, -10.0F + dy, 4.0F, 6.0F, 8.0F, 4.0F), PartPose.ZERO);
        // помпон: (−2; 24; 6)…(2; 28; 10)
        parent.addOrReplaceChild("hat_pom", CubeListBuilder.create().texOffs(32, 22).addBox(-2.0F, -4.0F + dy, 6.0F, 4.0F, 4.0F, 4.0F), PartPose.ZERO);
    }

    private HolidayArmorModels() {}
}
