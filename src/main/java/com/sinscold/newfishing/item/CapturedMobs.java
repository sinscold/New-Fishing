package com.sinscold.newfishing.item;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import com.sinscold.newfishing.registry.ModDataComponents;
import com.sinscold.newfishing.registry.ModItems;

import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.animal.AbstractFish;
import net.minecraft.world.entity.monster.Slime;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;

/**
 * Пойманные сачком мобы: что можно поймать, как моб превращается в предмет и обратно.
 * В компоненте newfishing:captured_mob лежит CompoundTag с id существа. Если у моба нет особых данных (имя, хозяин, экипировка,
 * состояние пчелы), хранится только id и внешность (вариант, размер, детёныш), и такие предметы стакаются до 16.
 * Если данные есть, хранится всё сохранение существа (без позиции, UUID и движения), предмет не стакается.
 */
public final class CapturedMobs {
    /** Мобы с маленьким хитбоксом, которых можно поймать (остальные: все рыбы, детёныши, маленькие слизни и магма-кубы). */
    public static final Set<EntityType<?>> TYPES = new LinkedHashSet<>(List.of(
            EntityType.CAT, EntityType.OCELOT, EntityType.WOLF, EntityType.CHICKEN, EntityType.RABBIT, EntityType.PARROT,
            EntityType.BAT, EntityType.ARMADILLO, EntityType.FOX, EntityType.FROG, EntityType.ALLAY, EntityType.VEX,
            EntityType.SQUID, EntityType.GLOW_SQUID, EntityType.SILVERFISH, EntityType.ENDERMITE, EntityType.BEE, EntityType.CAVE_SPIDER));

    /** Ключи внешности: сохраняются и у мобов без данных. */
    private static final String[] APPEARANCE = {"Variant", "variant", "CatType", "Color", "Type", "Size", "IsBaby", "VillagerData", "BucketVariantTag", "RabbitType", "MainGene", "HiddenGene"};
    /** Ключи, которые не нужны при выпуске (положение, движение, таймеры). */
    private static final String[] VOLATILE = {"UUID", "Pos", "Motion", "Rotation", "Air", "FallDistance", "Fire", "OnGround", "PortalCooldown",
            "Passengers", "Leash", "leash", "HurtTime", "HurtByTimestamp", "DeathTime", "FallFlying", "TicksFrozen", "HasVisualFire", "Pose"};

    public static final int PLAIN_STACK = 16;

    /** Снимает поводок с существа (если он есть), прежде чем оно превратится в предмет. */
    public static void dropLeash(Entity entity) {
        if (entity instanceof net.minecraft.world.entity.Leashable leashable && leashable.isLeashed()) {
            leashable.dropLeash(true, true);
        }
    }

    /** Можно ли поймать это существо сачком. */
    public static boolean isCatchable(Entity entity) {
        if (!(entity instanceof LivingEntity living) || entity instanceof Player || !living.isAlive()) return false;
        if (entity.isPassenger() || entity.isVehicle()) return false;
        if (entity instanceof AbstractFish) return false; // рыбу (и головастиков) ловят ведром, не сачком
        if (entity instanceof net.minecraft.world.entity.npc.Villager) return false; // детёныша крестьянина не ловим
        if (TYPES.contains(entity.getType()) || entity instanceof com.sinscold.newfishing.entity.Beetle) return true;
        if (entity instanceof Slime slime) return slime.getSize() == 1; // маленькие слизни и магма-кубы
        return living.isBaby(); // маленькие зомби и любые детёныши
    }

    /** Ловить может этот игрок (или раздатчик, catcher = null): прирученного ловит только хозяин. */
    public static boolean isCatchable(Entity entity, Player catcher) {
        if (!isCatchable(entity)) return false;
        if (entity instanceof net.minecraft.world.entity.OwnableEntity ownable && ownable.getOwnerUUID() != null) {
            return catcher != null && ownable.getOwnerUUID().equals(catcher.getUUID());
        }
        return true;
    }

    /** Ключ с именем хозяина в данных пойманного (только для подсказки; при выпуске игра его игнорирует). */
    public static final String OWNER_NAME = "NewFishingOwnerName";

    /** Пойманный моб с данными существа или пустой стек, если сохранить не удалось. */
    public static ItemStack capture(LivingEntity entity) {
        CompoundTag tag = new CompoundTag();
        if (!entity.save(tag)) return ItemStack.EMPTY;
        if (entity instanceof net.minecraft.world.entity.OwnableEntity ownable && ownable.getOwnerUUID() != null) {
            String name = null;
            if (ownable.getOwner() instanceof Player owner) {
                name = owner.getGameProfile().getName();
            } else if (entity.getServer() != null && entity.getServer().getProfileCache() != null) {
                name = entity.getServer().getProfileCache().get(ownable.getOwnerUUID()).map(com.mojang.authlib.GameProfile::getName).orElse(null);
            }
            if (name != null) tag.putString(OWNER_NAME, name);
        }
        ItemStack stack = fromEntityTag(tag);
        // кличка видна как имя предмета (и в рамке); её же можно поменять на наковальне
        if (entity.hasCustomName() && entity.getCustomName() != null) {
            stack.set(net.minecraft.core.component.DataComponents.CUSTOM_NAME, entity.getCustomName().copy());
        }
        return stack;
    }

    /** Из сохранения существа: лишнее убирается, без особых данных остаются только id и внешность. */
    public static ItemStack fromEntityTag(CompoundTag saved) {
        CompoundTag tag = saved.copy();
        for (String key : VOLATILE) tag.remove(key);
        boolean data = hasData(tag);
        if (!data) {
            CompoundTag plain = new CompoundTag();
            plain.putString("id", tag.getString("id"));
            for (String key : APPEARANCE) {
                if (tag.contains(key)) plain.put(key, tag.get(key).copy());
            }
            if (tag.contains("Age") && tag.getInt("Age") < 0) plain.putInt("Age", -24000); // детёныши одного возраста стакаются
            tag = plain;
        }
        return stack(tag, data);
    }

    /** Предмет для творческой вкладки: моб без данных. */
    public static ItemStack plain(EntityType<?> type, CompoundTag extra) {
        CompoundTag tag = extra == null ? new CompoundTag() : extra.copy();
        tag.putString("id", net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(type).toString());
        return stack(tag, false);
    }

    private static ItemStack stack(CompoundTag tag, boolean data) {
        ItemStack stack = new ItemStack(ModItems.CAPTURED_MOB.get());
        stack.set(ModDataComponents.CAPTURED_MOB.get(), tag);
        if (data) stack.set(DataComponents.MAX_STACK_SIZE, 1);
        if (EntityType.by(tag).orElse(null) == EntityType.ENDERMITE) stack.set(DataComponents.RARITY, net.minecraft.world.item.Rarity.RARE);
        return stack;
    }

    /** Есть ли у моба данные, которые нельзя потерять: имя, хозяин, экипировка, состояние пчелы. */
    public static boolean hasData(CompoundTag tag) {
        if (tag.contains("CustomName") || tag.contains("Owner") || tag.contains("owner") || tag.contains("body_armor_item")) return true;
        if (tag.getBoolean("HasNectar") || tag.getBoolean("HasStung")) return true;
        if (tag.contains("Home") && "newfishing:beetle".equals(tag.getString("id"))) return true; // жук помнит своё выеденное бревно
        for (String key : new String[] {"ArmorItems", "HandItems"}) {
            ListTag list = tag.getList(key, Tag.TAG_COMPOUND);
            for (int i = 0; i < list.size(); i++) {
                if (!list.getCompound(i).isEmpty()) return true;
            }
        }
        return false;
    }

    public static CompoundTag data(ItemStack stack) {
        return stack.get(ModDataComponents.CAPTURED_MOB.get());
    }

    public static boolean isEmbalmed(ItemStack stack) {
        return stack.getOrDefault(ModDataComponents.EMBALMED.get(), false);
    }

    public static EntityType<?> type(ItemStack stack) {
        CompoundTag tag = data(stack);
        return tag == null ? null : EntityType.by(tag).orElse(null);
    }

    /** Создаёт существо из сохранённых данных (без добавления в мир). */
    public static Optional<Entity> create(CompoundTag tag, net.minecraft.world.level.Level level) {
        return EntityType.create(tag, level);
    }

    /** Выпускает мобов из стека (по одному на предмет) вокруг точки. Возвращает, сколько выпущено. */
    public static int release(ServerLevel level, ItemStack stack, double x, double y, double z) {
        return release(level, stack, x, y, z, net.minecraft.world.phys.Vec3.ZERO);
    }

    /** То же, но выпущенных мобов отталкивает по вектору push (выброшенный игроком предмет: в сторону взгляда). */
    public static int release(ServerLevel level, ItemStack stack, double x, double y, double z, net.minecraft.world.phys.Vec3 push) {
        return release(level, stack, x, y, z, push, null);
    }

    /** Если задан place, жуки встают на ту грань блока, на которую смотрел игрок. */
    public static int release(ServerLevel level, ItemStack stack, double x, double y, double z, net.minecraft.world.phys.Vec3 push,
            net.minecraft.world.phys.BlockHitResult place) {
        CompoundTag tag = data(stack);
        if (tag == null) return 0;
        int released = 0;
        for (int i = 0; i < stack.getCount(); i++) {
            Optional<Entity> created = create(tag, level);
            if (created.isEmpty()) break;
            Entity entity = created.get();
            entity.moveTo(x + (level.random.nextDouble() - 0.5) * 0.4, y, z + (level.random.nextDouble() - 0.5) * 0.4,
                    level.random.nextFloat() * 360.0F, 0.0F);
            entity.setDeltaMovement(push.x * 1.6, 0.1 + Math.max(0.0, push.y) * 0.5, push.z * 1.6);
            if (entity instanceof Mob mob) {
                mob.setPersistenceRequired(); // пойманный моб не должен тут же исчезнуть
            }
            // имя, данное предмету на наковальне, становится кличкой существа
            net.minecraft.network.chat.Component renamed = stack.get(net.minecraft.core.component.DataComponents.CUSTOM_NAME);
            if (renamed != null) entity.setCustomName(renamed.copy());
            if (place != null && entity instanceof com.sinscold.newfishing.entity.Beetle beetle) {
                beetle.placeOnFace(place.getBlockPos(), place.getDirection(), place.getLocation());
            }
            if (level.addFreshEntity(entity)) released++;
        }
        if (released > 0) {
            level.sendParticles(net.minecraft.core.particles.ParticleTypes.POOF, x, y + 0.2, z, 6, 0.2, 0.2, 0.2, 0.02);
            level.playSound(null, x, y, z, net.minecraft.sounds.SoundEvents.ITEM_PICKUP, net.minecraft.sounds.SoundSource.NEUTRAL, 0.6F, 0.6F);
        }
        return released;
    }

    /** Дроп с моба, как при убийстве (для крафта «убить»). Пустой список, если сервера нет или дропа нет. */
    public static List<ItemStack> rollLoot(ItemStack captured) {
        net.minecraft.server.MinecraftServer server = net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer();
        CompoundTag tag = data(captured);
        if (server == null || tag == null) return List.of();
        ServerLevel level = server.overworld();
        Optional<Entity> created = create(tag, level);
        if (created.isEmpty()) return List.of();
        Entity entity = created.get();
        LootParams params = new LootParams.Builder(level)
                .withParameter(LootContextParams.THIS_ENTITY, entity)
                .withParameter(LootContextParams.ORIGIN, entity.position())
                .withParameter(LootContextParams.DAMAGE_SOURCE, level.damageSources().generic())
                .create(LootContextParamSets.ENTITY);
        LootTable table = server.reloadableRegistries().getLootTable(entity.getType().getDefaultLootTable());
        List<ItemStack> drops = new ArrayList<>();
        for (ItemStack stack : table.getRandomItems(params)) {
            if (!stack.isEmpty()) drops.add(stack);
        }
        return drops;
    }

    private CapturedMobs() {}
}
