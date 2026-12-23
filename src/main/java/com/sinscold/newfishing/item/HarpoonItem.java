package com.sinscold.newfishing.item;

import java.util.List;

import com.sinscold.newfishing.entity.HarpoonLink;
import com.sinscold.newfishing.entity.HarpoonProjectile;

import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.stats.Stats;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Drowned;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.Level;

/**
 * Гарпун: ПКМ стреляет снарядом на цепи ({@link HarpoonProjectile}), удержание ПКМ подтягивает зацепленную цель,
 * ПКМ крадучись отпускает её. Пока снаряд не вернулся, новый выстрел невозможен. Выстрел тратит 1 прочность.
 */
public class HarpoonItem extends Item {
    /** Всё, что можно наложить на гарпун. */
    public static final List<ResourceKey<Enchantment>> ENCHANTMENTS =
            List.of(Enchantments.UNBREAKING, Enchantments.MENDING, Enchantments.VANISHING_CURSE, Enchantments.POWER);

    public HarpoonItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        HarpoonProjectile fired = HarpoonLink.firedBy(player);
        if (fired != null) {
            if (fired.isReturning()) return InteractionResultHolder.fail(stack);
            if (player.isSecondaryUseActive() && fired.isHooked()) {
                fired.release();
                return InteractionResultHolder.consume(stack);
            }
        } else if (!level.isClientSide) {
            HarpoonProjectile harpoon = new HarpoonProjectile(player, stack);
            harpoon.shootFromRotation(player, player.getXRot(), player.getYRot(), 0.0F, HarpoonProjectile.SPEED, 0.5F);
            level.addFreshEntity(harpoon);
            playShootSound(player);
            player.awardStat(Stats.ITEM_USED.get(this));
            stack.hurtAndBreak(1, player, LivingEntity.getSlotForHand(hand));
        }
        player.startUsingItem(hand); // удержание ПКМ = тянуть
        return InteractionResultHolder.consume(stack);
    }

    /** Выстрел моба: с поправкой на падение снаряда, меткость зависит от сложности, как у трезубца. */
    public static void shootAt(LivingEntity shooter, LivingEntity target) {
        HarpoonProjectile harpoon = new HarpoonProjectile(shooter, shooter.getMainHandItem());
        double x = target.getX() - shooter.getX();
        double y = target.getY(0.5) - harpoon.getY();
        double z = target.getZ() - shooter.getZ();
        double ticks = Math.sqrt(x * x + y * y + z * z) / HarpoonProjectile.SPEED;
        harpoon.shoot(x, y + 0.5 * HarpoonProjectile.GRAVITY * ticks * ticks, z, HarpoonProjectile.SPEED,
                14 - shooter.level().getDifficulty().getId() * 4);
        shooter.level().addFreshEntity(harpoon);
        playShootSound(shooter);
    }

    private static void playShootSound(LivingEntity shooter) {
        shooter.level().playSound(null, shooter.getX(), shooter.getY(), shooter.getZ(), SoundEvents.CROSSBOW_SHOOT, shooter.getSoundSource(), 1.0F, 0.8F);
    }

    @Override
    public int getUseDuration(ItemStack stack, LivingEntity entity) {
        return 72000;
    }

    @Override
    public int getEnchantmentValue() {
        return 1; // как у трезубца и лука
    }

    @Override
    public boolean supportsEnchantment(ItemStack stack, Holder<Enchantment> enchantment) {
        return ENCHANTMENTS.stream().anyMatch(enchantment::is);
    }

    @Override
    public boolean isPrimaryItemFor(ItemStack stack, Holder<Enchantment> enchantment) {
        return this.supportsEnchantment(stack, enchantment);
    }

    @Override
    public boolean shouldCauseReequipAnimation(ItemStack oldStack, ItemStack newStack, boolean slotChanged) {
        return slotChanged || !newStack.is(oldStack.getItem()); // трата прочности не дёргает руку
    }

    /** Гарпун для появившегося утопленника: с шансом enchantChance на нём одно случайное зачарование, иногда ещё одно. */
    public static ItemStack forDrowned(Drowned drowned, RandomSource random, float enchantChance) {
        ItemStack stack = new ItemStack(com.sinscold.newfishing.registry.ModItems.HARPOON.get());
        if (random.nextFloat() < enchantChance) {
            var registry = drowned.registryAccess().lookupOrThrow(Registries.ENCHANTMENT);
            int count = random.nextInt(4) == 0 ? 2 : 1;
            for (int i = 0; i < count; i++) {
                Holder<Enchantment> enchantment = registry.getOrThrow(ENCHANTMENTS.get(random.nextInt(ENCHANTMENTS.size())));
                stack.enchant(enchantment, 1 + random.nextInt(enchantment.value().getMaxLevel()));
            }
        }
        return stack;
    }
}
