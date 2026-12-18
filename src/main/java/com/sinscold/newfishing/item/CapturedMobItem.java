package com.sinscold.newfishing.item;

import java.util.List;

import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.phys.Vec3;

/**
 * Пойманный моб (один предмет на все виды). Выброшенный на землю, вылитый из раздатчика или выпавший из сломанного сундука,
 * он превращается обратно в моба с теми же данными (CapturedMobEvents). В руке: ПКМ по блоку выпускает одного.
 */
public class CapturedMobItem extends Item {
    public CapturedMobItem(Properties properties) {
        super(properties);
    }

    @Override
    public Component getName(ItemStack stack) {
        EntityType<?> type = CapturedMobs.type(stack);
        if (type == null) return super.getName(stack);
        CompoundTag tag = CapturedMobs.data(stack);
        if (tag != null && tag.contains("CustomName")) {
            try {
                Component custom = Component.Serializer.fromJson(tag.getString("CustomName"), net.minecraft.core.RegistryAccess.EMPTY);
                if (custom != null) return custom.copy();
            } catch (RuntimeException ignored) {
                // повреждённое имя: показываем вид существа
            }
        }
        String variant = tag == null ? null : variantKey(type, tag);
        if (variant != null) return Component.translatable("captured.newfishing." + variant);
        return type.getDescription().copy();
    }

    /**
     * Ключ перевода разновидности (кошки, волки, лягушки, кролики, попугаи, лисы; у детёнышей кошек, волков и кроликов —
     * свои названия «котёнок», «щенок», «крольчонок»; детёныш оцелота — «котёнок оцелота»). null — обычное имя вида.
     */
    private static String variantKey(EntityType<?> type, CompoundTag tag) {
        boolean baby = tag.getInt("Age") < 0 || tag.getBoolean("IsBaby");
        if (type == EntityType.CAT) return (baby ? "kitten." : "cat.") + path(tag.getString("variant"), "tabby");
        if (type == EntityType.WOLF) return (baby ? "puppy." : "wolf.") + path(tag.getString("variant"), "pale");
        if (type == EntityType.FROG) return "frog." + path(tag.getString("variant"), "temperate");
        if (type == EntityType.RABBIT) {
            String name = switch (tag.getInt("RabbitType")) {
                case 1 -> "white"; case 2 -> "black"; case 3 -> "white_splotched"; case 4 -> "gold"; case 5 -> "salt"; case 99 -> "evil";
                default -> "brown";
            };
            return (baby ? "bunny." : "rabbit.") + name;
        }
        if (type == EntityType.PARROT) return "parrot." + Math.floorMod(tag.getInt("Variant"), 5);
        if (type == EntityType.FOX) return (baby ? "fox_kit." : "fox.") + ("snow".equals(tag.getString("Type")) ? "snow" : "red");
        if (!baby) return null;
        if (type == EntityType.MOOSHROOM) return "baby.mooshroom." + ("brown".equals(tag.getString("Type")) ? "brown" : "red");
        if (type == EntityType.ZOMBIE_VILLAGER) return "baby.zombie"; // как у обычного зомби
        String id = net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(type).getPath();
        return BABIES.contains(id) ? "baby." + id : null;
    }

    /** Детёныши со своим названием (ключ captured.newfishing.baby.<id>). */
    private static final java.util.Set<String> BABIES = java.util.Set.of("ocelot", "chicken", "armadillo", "pig", "cow", "sheep", "goat",
            "horse", "donkey", "mule", "skeleton_horse", "zombie_horse", "llama", "trader_llama", "camel", "sniffer", "panda", "polar_bear",
            "turtle", "bee", "hoglin", "strider", "zoglin", "zombie", "husk", "drowned", "zombified_piglin");

    private static String path(String id, String fallback) {
        if (id == null || id.isEmpty()) return fallback;
        int colon = id.indexOf(':');
        return colon < 0 ? id : id.substring(colon + 1);
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        if (!(context.getLevel() instanceof ServerLevel level)) return InteractionResult.SUCCESS;
        ItemStack stack = context.getItemInHand();
        Vec3 at = Vec3.atCenterOf(context.getClickedPos().relative(context.getClickedFace())).add(0.0, -0.5, 0.0);
        ItemStack one = stack.copyWithCount(1);
        if (CapturedMobs.release(level, one, at.x, at.y, at.z, Vec3.ZERO, new net.minecraft.world.phys.BlockHitResult(context.getClickLocation(), context.getClickedFace(), context.getClickedPos(), context.isInside())) > 0 && (context.getPlayer() == null || !context.getPlayer().getAbilities().instabuild)) {
            stack.shrink(1);
        }
        return InteractionResult.CONSUME;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        CompoundTag tag = CapturedMobs.data(stack);
        if (tag == null) return;
        if (CapturedMobs.isEmbalmed(stack)) {
            tooltip.add(Component.translatable("tooltip.newfishing.captured.embalmed").withStyle(ChatFormatting.GOLD));
        }
        Component renamed = stack.get(net.minecraft.core.component.DataComponents.CUSTOM_NAME);
        if (renamed != null) {
            tooltip.add(Component.translatable("tooltip.newfishing.captured.name", renamed).withStyle(ChatFormatting.GRAY));
        } else if (tag.contains("CustomName")) {
            try {
                Component name = context.registries() == null ? null : Component.Serializer.fromJson(tag.getString("CustomName"), context.registries());
                if (name != null) tooltip.add(Component.translatable("tooltip.newfishing.captured.name", name).withStyle(ChatFormatting.GRAY));
            } catch (RuntimeException ignored) {
                // повреждённое имя просто не показываем
            }
        }
        if (tag.getBoolean("IsBaby") || tag.getInt("Age") < 0) {
            tooltip.add(Component.translatable("tooltip.newfishing.captured.baby").withStyle(ChatFormatting.GRAY));
        }
        if (tag.getBoolean("HasNectar")) {
            tooltip.add(Component.translatable("tooltip.newfishing.captured.nectar").withStyle(ChatFormatting.YELLOW));
        }
        if (tag.getBoolean("HasStung")) {
            tooltip.add(Component.translatable("tooltip.newfishing.captured.stung").withStyle(ChatFormatting.RED));
        }
        if (tag.contains("Owner") || tag.contains("owner")) {
            String owner = tag.getString(CapturedMobs.OWNER_NAME);
            tooltip.add(owner.isEmpty()
                    ? Component.translatable("tooltip.newfishing.captured.tamed").withStyle(ChatFormatting.GRAY)
                    : Component.translatable("tooltip.newfishing.captured.owner", owner).withStyle(ChatFormatting.GRAY));
        }
        if (tag.contains("Health") && CapturedMobs.hasData(tag)) {
            tooltip.add(Component.translatable("tooltip.newfishing.captured.health", String.format("%.1f", tag.getFloat("Health"))).withStyle(ChatFormatting.GRAY));
        }
        // экипировка: броня и предметы в руках, броня тела (волк, лошадь)
        if (context.registries() != null) {
            for (String key : new String[] {"HandItems", "ArmorItems"}) {
                ListTag list = tag.getList(key, Tag.TAG_COMPOUND);
                for (int i = 0; i < list.size(); i++) {
                    CompoundTag itemTag = list.getCompound(i);
                    if (itemTag.isEmpty()) continue;
                    ItemStack.parse(context.registries(), itemTag).ifPresent(item ->
                            tooltip.add(Component.translatable("tooltip.newfishing.captured.equipment", item.getHoverName()).withStyle(ChatFormatting.GRAY)));
                }
            }
            if (tag.contains("body_armor_item")) {
                ItemStack.parse(context.registries(), tag.getCompound("body_armor_item")).ifPresent(item ->
                        tooltip.add(Component.translatable("tooltip.newfishing.captured.equipment", item.getHoverName()).withStyle(ChatFormatting.GRAY)));
            }
        }
    }
}
