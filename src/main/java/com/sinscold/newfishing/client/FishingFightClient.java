package com.sinscold.newfishing.client;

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
 * Пока рыба на крючке: камера следит за поплавком, ходить можно, мышь водит удочку по экрану (правая половина — удочка в правой руке,
 * левая — как во второй руке), ЛКМ мотает. Никаких прицелов, стрелок и подсказок: направление рывка видно по уходу поплавка,
 * по панорамированию мира и по тому, куда рыба тянет удочку; нужно вести удочку в обратную сторону. Натяжение лески слышно
 * (скрип) и видно на месте шкалы опыта.
 * Активность проверяется раз в тик по полю player.fishing (дёшево); ввод шлётся на сервер только при изменении.
 */
@EventBusSubscriber(modid = NewFishing.MODID, value = Dist.CLIENT)
public final class FishingFightClient {
    /** Чувствительность: сколько единиц экрана (−1…1) даёт один пиксель движения мыши. */
    private static final double MOUSE_SCALE = 0.0025;
    /** Тяжесть удочки у самого игрока (рыба рядом): доля от максимума, остальное добавляет расстояние до рыбы. */
    private static final float HEAVY_BASE = 0.12F;
    /** Насколько быстро камера доворачивает на поплавок за кадр (0…1): камера всегда следит за поплавком. */
    private static final float CAMERA_FOLLOW = 0.25F;
    private static final RandomSource RANDOM = RandomSource.create();
    /** Скорость случайных колебаний удочки (единиц экрана за тик). */
    private static float jitterX;
    private static float jitterY;

    private static boolean active;
    /** Положение удочки на экране: x −1 (слева) … 1 (справа), y −1 (низ) … 1 (верх). */
    private static float rodX = 0.8F;
    private static float rodY;
    /** Плавный наклон удочки от ввода (тянешь — удочка задирается). */
    private static float pullAnim;
    /** Время для покачивания удочки (тики, не идёт на паузе). */
    private static float bobTime;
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

    /**
     * Движение мыши во время боя двигает удочку вместо камеры (MouseHandlerMixin). Вести удочку против рывка рыбы тяжело:
     * чем дальше рыба и выше натяжение, тем сильнее ослабляется ход мыши в нужную сторону. Сторону рывка игрок определяет
     * сам (по тому, куда тянет удочку и куда уходит рыба), подсказок на экране нет.
     */
    public static void moveRod(double dx, double dy) {
        if (Minecraft.getInstance().screen != null) return;
        double sensitivity = Minecraft.getInstance().options.sensitivity().get() * 2.0 * Config.rodMouseScale();
        double mx = dx;
        double my = -dy; // мышь вверх — удочка вверх
        NetheriteFishingHook hook = fightingHook();
        if (hook != null && (hook.fightReqX() != 0.0F || hook.fightReqY() != 0.0F)) {
            float heavy = Math.max(HEAVY_BASE + (1.0F - HEAVY_BASE) * distanceFactor(hook),
                    Mth.clamp((hook.fightTension() - 0.25F) / 0.5F, 0.0F, 1.0F));
            double along = mx * hook.fightReqX() + my * hook.fightReqY(); // составляющая движения «против рывка»
            if (along > 0.0) {
                double k = Config.rodHeavyMax() * heavy;
                mx -= hook.fightReqX() * along * k;
                my -= hook.fightReqY() * along * k;
            }
        }
        // у края экрана удочка плавно замедляется (как натягиваемый лук): движение к краю гасится до 85%
        if (mx * rodX > 0.0) mx *= 1.0 - 0.85 * edge(rodX);
        if (my * rodY > 0.0) my *= 1.0 - 0.85 * edge(rodY);
        rodX = (float) Mth.clamp(rodX + mx * MOUSE_SCALE * sensitivity, -1.0, 1.0);
        rodY = (float) Mth.clamp(rodY + my * MOUSE_SCALE * sensitivity, -1.0, 1.0);
    }

    /** Близость к краю экрана: 0 до 0,5 от центра, плавно растёт до 1 у края. */
    private static float edge(float v) {
        float t = Mth.clamp((Math.abs(v) - 0.5F) / 0.5F, 0.0F, 1.0F);
        return t * t * (3.0F - 2.0F * t);
    }

    /** Расстояние от игрока до поплавка по горизонтали как доля настройки fullHeavyDistance (0…1). */
    private static float distanceFactor(NetheriteFishingHook hook) {
        LocalPlayer player = Minecraft.getInstance().player;
        if (player == null) return 0.0F;
        return Mth.clamp((float) (Math.hypot(hook.getX() - player.getX(), hook.getZ() - player.getZ()) / Config.rodFullHeavyDistance()), 0.0F, 1.0F);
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
        if (Minecraft.getInstance().isPaused()) return; // пауза в одиночной игре (в сетевой её нет)
        NetheriteFishingHook hook = fightingHook();
        if (hook != null) {
            playTensionSound(hook);
            // бегущая рыба тянет удочку на свою сторону (против нужного направления); у встающей рыбы тяга слабеет
            if (hook.fightReqX() != 0.0F || hook.fightReqY() != 0.0F) {
                float runs = Mth.clamp(1.0F - hook.fightTension() / FishFight.STALL_TENSION, 0.0F, 1.0F);
                float drift = (float) (Config.rodDriftNear() + (Config.rodDriftFar() - Config.rodDriftNear()) * distanceFactor(hook))
                        * runs * hook.fightDifficulty();
                rodX = Mth.clamp(rodX - hook.fightReqX() * drift, -1.0F, 1.0F);
                rodY = Mth.clamp(rodY - hook.fightReqY() * drift, -1.0F, 1.0F);
            }
            // случайные колебания удочки: чем сложнее рыба, тем сильнее
            float strength = (float) Config.rodJitter() * hook.fightDifficulty();
            jitterX = jitterX * 0.85F + (RANDOM.nextFloat() - 0.5F) * 2.0F * strength;
            jitterY = jitterY * 0.85F + (RANDOM.nextFloat() - 0.5F) * 2.0F * strength;
            rodX = Mth.clamp(rodX + jitterX, -1.0F, 1.0F);
            rodY = Mth.clamp(rodY + jitterY, -1.0F, 1.0F);
        }
        Minecraft mc = Minecraft.getInstance();
        boolean pull = mc.screen == null && mc.options.keyAttack.isDown();
        int action = pull ? FishFight.INPUT_PULL : FishFight.INPUT_NONE;
        playReelSound(pull);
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
        if (!active || Minecraft.getInstance().isPaused()) return;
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
        bobTime += delta.getRealtimeDeltaTicks();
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
        // у края экрана удочка покачивается вверх-вниз, как натянутый лук
        float strain = Math.max(edge(rodX), edge(rodY));
        float bob = Mth.sin(bobTime * 0.9F) * strain;
        pose.translate(rodX * 0.7F, -0.52F + rodY * 0.25F + bob * 0.035F, -0.72F);
        // поворот остаётся, но урезан (при переходе через центр удочка отзеркаливается, рывка нет)
        pose.mulPose(Axis.ZP.rotationDegrees(-rodX * 3.0F));
        pose.mulPose(Axis.XP.rotationDegrees(pullAnim * 12.0F + bob * 2.5F));
        mc.getEntityRenderDispatcher().getItemInHandRenderer().renderItem(player, stack,
                right ? ItemDisplayContext.FIRST_PERSON_RIGHT_HAND : ItemDisplayContext.FIRST_PERSON_LEFT_HAND,
                !right, pose, event.getMultiBufferSource(), event.getPackedLight());
        pose.popPose();
    }

    /** Сколько пикселей правого края спрайта босс-бара (скруглённый конец) дорисовывается в конце укороченной полоски. */
    private static final int BAR_END = 3;

    /**
     * Полоска вдвое короче босс-бара (91 из 182): левая часть спрайта, а последние {@link #BAR_END} пикселей берутся
     * с правого края спрайта, чтобы у полоски был такой же конец, как слева.
     */
    private static void blitHalfBar(GuiGraphics graphics, ResourceLocation sprite, int x, int y, int width) {
        int body = 91 - BAR_END;
        graphics.blitSprite(sprite, 182, 5, 0, 0, x, y, Math.min(width, body), 5);
        if (width > body) {
            graphics.blitSprite(sprite, 182, 5, 182 - BAR_END, 0, x + body, y, width - body, 5);
        }
    }

    private static final ResourceLocation BOSS_BACKGROUND = ResourceLocation.withDefaultNamespace("boss_bar/green_background");
    private static final ResourceLocation BOSS_PROGRESS = ResourceLocation.withDefaultNamespace("boss_bar/green_progress");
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
        if (!layer.equals(VanillaGuiLayers.EXPERIENCE_BAR)) return;
        event.setCanceled(true);
        NetheriteFishingHook hook = fightingHook();
        if (hook == null) return;
        GuiGraphics graphics = event.getGuiGraphics();
        // полоска «Сила рыбы»: босс-бар вполовину короче и зелёный (у мусора и сокровища рыбы нет, полоски тоже)
        if (hook.fightDifficulty() > 0.0F) {
            int barX = graphics.guiWidth() / 2 - 45;
            int barY = 12;
            int fill = (int) (hook.fightStamina() * 91.0F);
            blitHalfBar(graphics, BOSS_BACKGROUND, barX, barY, 91);
            if (fill > 0) blitHalfBar(graphics, BOSS_PROGRESS, barX, barY, fill);
            net.minecraft.network.chat.Component name = net.minecraft.network.chat.Component.translatable("gui.newfishing.fish_stamina");
            Minecraft mc = Minecraft.getInstance();
            graphics.drawString(mc.font, name, graphics.guiWidth() / 2 - mc.font.width(name) / 2, barY - 9, 0xFFFFFF);
        }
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

    private static int reelCooldown;

    /** Треск катушки, пока игрок мотает леску (ЛКМ): щелчок раз в 3 тика со случайной высотой. */
    private static void playReelSound(boolean pull) {
        if (!pull) {
            reelCooldown = 0;
            return;
        }
        if (--reelCooldown > 0) return;
        reelCooldown = 3;
        Minecraft.getInstance().getSoundManager().play(net.minecraft.client.resources.sounds.SimpleSoundInstance.forUI(
                ModSounds.REEL_CLICK.get(), 1.3F + RANDOM.nextFloat() * 0.4F, 0.35F));
    }

    private FishingFightClient() {}
}
