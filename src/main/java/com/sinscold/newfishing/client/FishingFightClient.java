package com.sinscold.newfishing.client;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.sinscold.newfishing.Config;
import com.sinscold.newfishing.NewFishing;
import com.sinscold.newfishing.entity.FishFight;
import com.sinscold.newfishing.entity.NetheriteFishingHook;
import com.sinscold.newfishing.network.FightInputPayload;
import com.sinscold.newfishing.registry.ModSounds;

import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.client.event.RenderGuiLayerEvent;
import net.neoforged.neoforge.client.event.RenderHandEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Клиентская часть мини-игры вытаскивания (сервер — FishFight в NetheriteFishingHook).
 * Пока рыба на крючке: камера следит за поплавком, ходить можно (отошёл от места поклёвки дальше 5 блоков — бой отменяется на сервере), мышь водит удочку по экрану (правая половина —
 * удочка в правой руке, левая — как во второй руке), ЛКМ тянет (леска разматывается сама). Натяжение лески слышно (скрип) и видно на месте шкалы опыта.
 * Активность проверяется раз в тик по полю player.fishing (дёшево); ввод шлётся на сервер только при изменении.
 */
@EventBusSubscriber(modid = NewFishing.MODID, value = Dist.CLIENT)
public final class FishingFightClient {
    /** Чувствительность: сколько единиц экрана (−1…1) даёт один пиксель движения мыши. */
    private static final double MOUSE_SCALE = 0.0025;
    /** Размах метки удочки и цели на экране (пикселей от центра при положении ±1). */
    private static final int ROD_RANGE_X = 70;
    private static final int ROD_RANGE_Y = 45;
    /** Насколько быстро камера доворачивает на поплавок за кадр (0…1): камера всегда следит за поплавком. */
    private static final float CAMERA_FOLLOW = 0.25F;
    /** Ванильный спрайт перекрестья (из атласа GUI: подхватывает текстурпаки, меняющие прицел). */
    private static final ResourceLocation CROSSHAIR_SPRITE = ResourceLocation.withDefaultNamespace("hud/crosshair");
    private static final RandomSource RANDOM = RandomSource.create();
    /** Скорость случайных колебаний прицела (единиц экрана за тик). */
    private static float jitterX;
    private static float jitterY;

    private static boolean active;
    /** Положение удочки на экране: x −1 (слева) … 1 (справа), y −1 (низ) … 1 (верх). */
    private static float rodX = 0.8F;
    private static float rodY;
    /** Плавный наклон удочки от ввода (тянешь — удочка задирается). */
    private static float pullAnim;
    private static int sentAction = -1;
    private static int soundCooldown;
    private static float sentRodX = Float.NaN;
    private static float sentRodY = Float.NaN;

    /** Идёт ли бой с рыбой у этого игрока (для миксина мыши, рендера лески и т.п.). */
    public static boolean isActive() {
        return active;
    }

    public static float rodX() {
        return rodX;
    }

    public static float rodY() {
        return rodY;
    }

    /** Движение мыши во время боя двигает удочку вместо камеры (MouseHandlerMixin). */
    public static void moveRod(double dx, double dy) {
        if (Minecraft.getInstance().screen != null) return;
        double sensitivity = Minecraft.getInstance().options.sensitivity().get() * 2.0 * Config.rodMouseScale();
        double mx = dx;
        double my = -dy; // мышь вверх — удочка вверх
        NetheriteFishingHook hook = fightingHook();
        if (hook != null && (hook.fightReqX() != 0.0F || hook.fightReqY() != 0.0F)) {
            // чем ближе прицел к красной цели, тем тяжелее вести его к ней (движение к цели замедляется)
            double tx = hook.fightReqX() - rodX;
            double ty = hook.fightReqY() - rodY;
            double dist = Math.hypot(tx, ty);
            double closeness = Mth.clamp(1.0 - dist / Config.rodHeavyRange(), 0.0, 1.0);
            if (dist > 1.0E-4 && closeness > 0.0) {
                double along = (mx * tx + my * ty) / dist; // составляющая движения в сторону цели
                if (along > 0.0) {
                    double k = Config.rodHeavyMax() * closeness;
                    mx -= tx / dist * along * k;
                    my -= ty / dist * along * k;
                }
            }
        }
        rodX = (float) Mth.clamp(rodX + mx * MOUSE_SCALE * sensitivity, -1.0, 1.0);
        rodY = (float) Mth.clamp(rodY + my * MOUSE_SCALE * sensitivity, -1.0, 1.0);
    }

    private static NetheriteFishingHook fightingHook() {
        LocalPlayer player = Minecraft.getInstance().player;
        return player != null && player.fishing instanceof NetheriteFishingHook hook && hook.isFighting() ? hook : null;
    }

    @SubscribeEvent
    static void onClientTick(ClientTickEvent.Post event) {
        boolean now = fightingHook() != null;
        if (now != active) {
            active = now;
            sentAction = -1;
            sentRodX = Float.NaN;
            sentRodY = Float.NaN;
            if (now) {
                rodX = 0.8F;
                rodY = 0.0F;
                jitterX = 0.0F;
                jitterY = 0.0F;
            }
        }
        if (!active) return;
        NetheriteFishingHook hook = fightingHook();
        if (hook != null) {
            playTensionSound(hook);
            // случайные колебания прицела: чем сложнее рыба, тем сильнее
            float strength = (float) Config.rodJitter() * hook.fightDifficulty();
            jitterX = jitterX * 0.85F + (RANDOM.nextFloat() - 0.5F) * 2.0F * strength;
            jitterY = jitterY * 0.85F + (RANDOM.nextFloat() - 0.5F) * 2.0F * strength;
            rodX = Mth.clamp(rodX + jitterX, -1.0F, 1.0F);
            rodY = Mth.clamp(rodY + jitterY, -1.0F, 1.0F);
        }
        Minecraft mc = Minecraft.getInstance();
        boolean pull = mc.screen == null && mc.options.keyAttack.isDown();
        int action = pull ? FishFight.INPUT_PULL : FishFight.INPUT_NONE;
        // положение удочки шлём грубо (шаг 0,1), чтобы не слать пакет на каждое движение мыши
        float roundedX = Math.round(rodX * 10.0F) / 10.0F;
        float roundedY = Math.round(rodY * 10.0F) / 10.0F;
        if (action != sentAction || roundedX != sentRodX || roundedY != sentRodY) {
            sentAction = action;
            sentRodX = roundedX;
            sentRodY = roundedY;
            PacketDistributor.sendToServer(new FightInputPayload((byte) action, roundedX, roundedY));
        }
    }

    /** ЛКМ и ПКМ во время боя не бьют и не используют предметы: это «тянуть» и «отпускать». */
    @SubscribeEvent
    static void onInteractionKey(InputEvent.InteractionKeyMappingTriggered event) {
        if (active) {
            event.setCanceled(true);
            event.setSwingHand(false);
        }
    }

    /** Камера (взгляд игрока) плавно доворачивает на поплавок каждый кадр. */
    @SubscribeEvent
    static void onRenderFrame(RenderFrameEvent.Pre event) {
        if (!active) return;
        NetheriteFishingHook hook = fightingHook();
        LocalPlayer player = Minecraft.getInstance().player;
        if (hook == null || player == null) return;
        DeltaTracker delta = event.getPartialTick();
        float partial = delta.getGameTimeDeltaPartialTick(false);
        Vec3 eye = player.getEyePosition(partial);
        Vec3 to = hook.getPosition(partial).subtract(eye);
        double horizontal = Math.sqrt(to.x * to.x + to.z * to.z);
        float targetYaw = (float) (Mth.atan2(to.z, to.x) * (180.0 / Math.PI)) - 90.0F;
        float targetPitch = (float) -(Mth.atan2(to.y, horizontal) * (180.0 / Math.PI));
        // камера всегда следит за поплавком (плавно доворачивает на него каждый кадр)
        float dYaw = Mth.wrapDegrees(targetYaw - player.getYRot()) * CAMERA_FOLLOW;
        float dPitch = (targetPitch - player.getXRot()) * CAMERA_FOLLOW;
        // как Entity.turn: двигаем и текущий, и прошлый угол, чтобы интерполяция не дёргалась
        player.setYRot(player.getYRot() + dYaw);
        player.yRotO += dYaw;
        player.setXRot(Mth.clamp(player.getXRot() + dPitch, -90.0F, 90.0F));
        player.xRotO = Mth.clamp(player.xRotO + dPitch, -90.0F, 90.0F);

        float target = Minecraft.getInstance().options.keyAttack.isDown() ? 1.0F : 0.0F;
        pullAnim += (target - pullAnim) * 0.2F;
    }

    /**
     * Удочка от первого лица рисуется там, куда её завела мышь: правая половина экрана — в правой руке (как обычно),
     * левая — в левой руке. Вторая рука в это время не рисуется.
     */
    @SubscribeEvent
    static void onRenderHand(RenderHandEvent event) {
        if (!active) return;
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (player == null) return;
        ItemStack stack = event.getItemStack();
        boolean rodHand = stack.is(Items.FISHING_ROD)
                && (event.getHand() == InteractionHand.MAIN_HAND || !player.getMainHandItem().is(Items.FISHING_ROD));
        event.setCanceled(true);
        if (!rodHand) return;

        boolean right = rodX >= 0.0F;
        PoseStack pose = event.getPoseStack();
        pose.pushPose();
        // ванильная рука стоит на (±0,56; −0,52; −0,72); удочка ездит по экрану вслед за мышью
        pose.translate(rodX * 0.7F, -0.52F + rodY * 0.25F, -0.72F);
        pose.mulPose(Axis.ZP.rotationDegrees(-rodX * 8.0F));
        pose.mulPose(Axis.XP.rotationDegrees(pullAnim * 12.0F));
        mc.getEntityRenderDispatcher().getItemInHandRenderer().renderItem(player, stack,
                right ? ItemDisplayContext.FIRST_PERSON_RIGHT_HAND : ItemDisplayContext.FIRST_PERSON_LEFT_HAND,
                !right, pose, event.getMultiBufferSource(), event.getPackedLight());
        pose.popPose();
    }

    private static final ResourceLocation XP_BAR_BACKGROUND = ResourceLocation.withDefaultNamespace("hud/experience_bar_background");
    private static final ResourceLocation XP_BAR_PROGRESS = ResourceLocation.withDefaultNamespace("hud/experience_bar_progress");

    /**
     * Натяжение лески показывается на месте шкалы опыта (как шкала прыжка лошади): пока идёт бой, ванильная шкала опыта
     * и число уровня не рисуются, вместо них та же полоска (ванильные спрайты шкалы опыта),
     * заполненная по натяжению и перекрашенная в красный.
     */
    @SubscribeEvent
    static void onRenderGuiLayer(RenderGuiLayerEvent.Pre event) {
        if (!active) return;
        ResourceLocation layer = event.getName();
        if (layer.equals(VanillaGuiLayers.EXPERIENCE_LEVEL)) {
            event.setCanceled(true);
            return;
        }
        if (layer.equals(VanillaGuiLayers.CROSSHAIR)) {
            // ванильное перекрестье убрано на время боя; вместо него наши (Post после отмены Pre не вызывается, рисуем здесь)
            NetheriteFishingHook crossHook = fightingHook();
            if (crossHook != null && !Minecraft.getInstance().options.hideGui) {
                drawFightCrosshairs(event.getGuiGraphics(), crossHook);
            }
            event.setCanceled(true);
            return;
        }
        if (!layer.equals(VanillaGuiLayers.EXPERIENCE_BAR)) return;
        event.setCanceled(true);
        NetheriteFishingHook hook = fightingHook();
        if (hook == null) return;
        GuiGraphics graphics = event.getGuiGraphics();
        int x = graphics.guiWidth() / 2 - 91;
        int y = graphics.guiHeight() - 32 + 3;
        graphics.blitSprite(XP_BAR_BACKGROUND, x, y, 182, 5);
        float tension = hook.fightTension();
        int width = (int) (tension * 183.0F);
        if (width <= 0) return;
        // ванильный спрайт заполнения шкалы опыта (зелёный), умноженный на красный; множитель >1 возвращает яркость
        RenderSystem.setShaderColor(1.9F, 0.05F, 0.05F, 1.0F);
        graphics.blitSprite(XP_BAR_PROGRESS, 182, 5, 0, 0, x, y, width, 5);
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
    }

    /** Подсказки рывка (Far Cry 5): стрелка и красное перекрестье цели, плюс белое перекрестье самой удочки. */
    private static void drawFightCrosshairs(GuiGraphics graphics, NetheriteFishingHook hook) {
        Minecraft mc = Minecraft.getInstance();
        int cx = graphics.guiWidth() / 2;
        int cy = graphics.guiHeight() / 2;
        float rx = hook.fightReqX();
        float ry = hook.fightReqY();
        if (hook.fightExhausted() && mc.level != null) {
            // рыба выдохлась: можно тянуть на берег (зелёная стрелка вниз, покачивается)
            int bob = Math.round(Mth.sin(mc.level.getGameTime() * 0.35F) * 3.0F);
            arrowDown(graphics, cx, cy + 22 + bob);
        }
        if (rx != 0.0F || ry != 0.0F) {
            crosshair(graphics, cx + Math.round(rx * ROD_RANGE_X), cy - Math.round(ry * ROD_RANGE_Y), true);
            String[] arrows = {"\u2192", "\u2197", "\u2191", "\u2196", "\u2190", "\u2199", "\u2193", "\u2198"};
            int index = Math.floorMod(Math.round((float) (Mth.atan2(ry, rx) / (Math.PI / 4.0))), 8);
            graphics.pose().pushPose();
            graphics.pose().translate(cx, cy + 30, 0.0F);
            graphics.pose().scale(3.0F, 3.0F, 1.0F);
            graphics.drawString(mc.font, arrows[index], -mc.font.width(arrows[index]) / 2, -4, 0xFFE03020, true);
            graphics.pose().popPose();
        }
        crosshair(graphics, cx + Math.round(rodX * ROD_RANGE_X), cy - Math.round(rodY * ROD_RANGE_Y), false);
    }

    /**
     * Перекрестье из ванильного спрайта {@code hud/crosshair} (15×15). Прицел удочки рисуется как ванильный (с инверсией цвета
     * фона); красная цель — тем же спрайтом, окрашенным в красный обычным смешиванием.
     */
    private static void crosshair(GuiGraphics g, int x, int y, boolean red) {
        RenderSystem.enableBlend();
        if (red) {
            RenderSystem.setShaderColor(1.0F, 0.15F, 0.1F, 1.0F);
        } else {
            RenderSystem.blendFuncSeparate(GlStateManager.SourceFactor.ONE_MINUS_DST_COLOR, GlStateManager.DestFactor.ONE_MINUS_SRC_COLOR,
                    GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ZERO);
        }
        g.blitSprite(CROSSHAIR_SPRITE, x - 7, y - 7, 15, 15);
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
        RenderSystem.defaultBlendFunc();
    }

    /** Зелёная стрелка вниз («тяни рыбу на берег»), рисуется пикселями, слегка покачивается; цвет с чёрной обводкой. */
    private static void arrowDown(GuiGraphics g, int cx, int top) {
        for (int pass = 0; pass < 2; pass++) {
            int e = pass == 0 ? 1 : 0;
            int c = pass == 0 ? 0xFF000000 : 0xFF55E055;
            g.fill(cx - 3 - e, top - e, cx + 3 + e, top + 10 + e, c);
            for (int i = 0; i < 9; i++) {
                int half = 8 - i;
                g.fill(cx - half - e, top + 10 + i - (pass == 0 ? 1 : 0), cx + half + 1 + e, top + 11 + i + (pass == 0 ? 0 : 0), c);
            }
        }
    }

    /**
     * Звук натяжения вместо шкал: от 0,15 натяжения леска скрипит, чем сильнее натяжение — тем чаще, громче и выше.
     * Звук {@code newfishing:line_tension} (пока ванильный скрип натяжения арбалета, Синс может заменить своим .ogg).
     */
    private static void playTensionSound(NetheriteFishingHook hook) {
        float tension = hook.fightTension();
        if (tension < 0.15F) {
            soundCooldown = 0;
            return;
        }
        if (--soundCooldown > 0) return;
        soundCooldown = Math.round(Mth.lerp(tension, 16.0F, 3.0F));
        float pitch = 0.7F + tension * 0.9F;
        float volume = 0.25F + tension * 0.5F;
        Minecraft.getInstance().getSoundManager().play(
                net.minecraft.client.resources.sounds.SimpleSoundInstance.forUI(ModSounds.LINE_TENSION.get(), pitch, volume));
    }

    private FishingFightClient() {}
}
