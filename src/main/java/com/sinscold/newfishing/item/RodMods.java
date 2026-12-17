package com.sinscold.newfishing.item;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.sinscold.newfishing.registry.ModDataComponents;
import com.sinscold.newfishing.registry.ModItems;
import com.sinscold.newfishing.registry.ModTags;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.inventory.tooltip.TooltipComponent;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * Модификации внутри удочки: по одному предмету в слотах «леска» и «крючок» и стопка наживки в слоте «наживка»
 * (пустой стек = слот пуст).
 */
public record RodMods(ItemStack line, ItemStack hook, ItemStack bait) implements TooltipComponent {
    public static final RodMods EMPTY = new RodMods(ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY);

    /** Для старых вызовов без наживки. */
    public RodMods(ItemStack line, ItemStack hook) {
        this(line, hook, ItemStack.EMPTY);
    }

    public static final Codec<RodMods> CODEC = RecordCodecBuilder.create(i -> i.group(
            ItemStack.OPTIONAL_CODEC.optionalFieldOf("line", ItemStack.EMPTY).forGetter(RodMods::line),
            ItemStack.OPTIONAL_CODEC.optionalFieldOf("hook", ItemStack.EMPTY).forGetter(RodMods::hook),
            ItemStack.OPTIONAL_CODEC.optionalFieldOf("bait", ItemStack.EMPTY).forGetter(RodMods::bait)
    ).apply(i, RodMods::new));

    public static final StreamCodec<RegistryFriendlyByteBuf, RodMods> STREAM_CODEC = StreamCodec.composite(
            ItemStack.OPTIONAL_STREAM_CODEC, RodMods::line,
            ItemStack.OPTIONAL_STREAM_CODEC, RodMods::hook,
            ItemStack.OPTIONAL_STREAM_CODEC, RodMods::bait,
            RodMods::new);

    /** Записывает детали в удочку и сразу пересчитывает их силу рыбалки (единственное место пересчёта). */
    public static void set(ItemStack rod, RodMods mods) {
        rod.set(ModDataComponents.ROD_MODS.get(), mods);
        rod.set(ModDataComponents.FISHING_POWER.get(), (float) FishingScore.partsPower(mods));
    }

    public static RodMods get(ItemStack rod) {
        return rod.getOrDefault(ModDataComponents.ROD_MODS.get(), EMPTY);
    }

    /** Держит ли игрок удочку, с которой ещё можно рыбачить (есть леска и рыболовный крючок). */
    public static boolean holdsFishableRod(net.minecraft.world.entity.player.Player player) {
        ItemStack rod = player.getMainHandItem().is(Items.FISHING_ROD) ? player.getMainHandItem()
                : player.getOffhandItem().is(Items.FISHING_ROD) ? player.getOffhandItem() : ItemStack.EMPTY;
        return !rod.isEmpty() && get(rod).canFish();
    }

    public static boolean isLine(ItemStack stack) {
        return stack.is(ModTags.ROD_LINES);
    }

    /** Подходит ли предмет для слота крючка обычной удочки: крючок (кроме механического) или морковка/гриб на палке. */
    public static boolean isHookSlotItem(ItemStack stack) {
        return (stack.is(ModTags.ROD_HOOKS) && !stack.is(ModItems.MECHANICAL_HOOK.get())) || stack.is(ModTags.ROD_RIDING_STICKS);
    }

    /** Слот крючка железной удочки с приводом: только сигнальный поплавок (id mechanical_hook). */
    public static boolean isIronRodHookItem(ItemStack stack) {
        return stack.is(ModItems.MECHANICAL_HOOK.get());
    }

    /** Удочка со слотами деталей: обычная или железная с приводом. */
    public static boolean isRod(ItemStack stack) {
        return stack.is(Items.FISHING_ROD) || stack.is(ModItems.IRON_FISHING_ROD.get());
    }

    /** Может ли железная удочка рыбачить в раздатчике: есть леска и механический поплавок. */
    public boolean canAutoFish() {
        return hasLine() && hook.is(ModItems.MECHANICAL_HOOK.get());
    }

    /** Подходит ли предмет для слота наживки (тег `newfishing:rod_baits`). */
    public static boolean isBait(ItemStack stack) {
        return stack.is(ModTags.ROD_BAITS) || FishingScore.isCapturedEndermite(stack) || FishingScore.isCapturedBeetle(stack);
    }

    /** Удочка в руке игрока (основная рука в приоритете) или пустой стек. */
    public static ItemStack heldRod(net.minecraft.world.entity.player.Player player) {
        return player.getMainHandItem().is(Items.FISHING_ROD) ? player.getMainHandItem()
                : player.getOffhandItem().is(Items.FISHING_ROD) ? player.getOffhandItem() : ItemStack.EMPTY;
    }

    public boolean hasBait() {
        return !bait.isEmpty();
    }

    public boolean hasLine() {
        return !line.isEmpty();
    }

    public boolean hasHook() {
        return !hook.isEmpty();
    }

    /** В слоте именно рыболовный крючок (а не морковка/гриб на палке). */
    public boolean hasFishingHook() {
        return hook.is(ModTags.ROD_HOOKS);
    }

    /** Эндер-поплавок: единственный, что зависает в пустоте Края. */
    public boolean hasEnderHook() {
        return hook.is(ModItems.ENDER_HOOK.get());
    }

    public boolean hasPhantomLine() {
        return line.is(ModItems.PHANTOM_LINE.get());
    }

    public boolean hasNetheriteLine() {
        return line.is(ModItems.NETHERITE_LINE.get());
    }

    /** Незеритовый крючок: поплавок для любых жидкостей, цепляет существ. */
    public boolean hasNetheriteHook() {
        return hook.is(ModItems.NETHERITE_HOOK.get());
    }

    /** Можно ли закидывать: есть леска и настоящий крючок. */
    public boolean canFish() {
        return hasLine() && hasFishingHook();
    }

    /**
     * Номер вида удочки для модели (предикат `newfishing:rod_state`):
     * 16 обычная леска + эндер-поплавок, 17 незеритовая + эндер, 18 фантомная + эндер.
     * 11 фантомная леска, 12 +крючок, 13 +незеритовый крючок, 14 +морковка, 15 +искажённый гриб.
     * 0 пустая, 1 леска, 2 леска+крючок, 3 леска+незеритовый крючок,
     * 4 незеритовая леска, 5 незеритовая леска+крючок, 6 незеритовая леска+незеритовый крючок.
     * С морковкой на палке: 7 (обычная леска), 9 (незеритовая); с грибом на палке: 8 и 10.
     */
    public int visualState() {
        if (!hasLine()) return 0;
        boolean garland = line.is(ModItems.GARLAND_LINE.get());
        if (hook.is(ModItems.ORNAMENT_HOOK.get())) {
            // ёлочная игрушка: 37 обычная леска, 38 незеритовая, 39 фантомная, 40 гирляндовая
            if (garland) return 40;
            return 37 + (line.is(ModItems.PHANTOM_LINE.get()) ? 2 : line.is(ModItems.NETHERITE_LINE.get()) ? 1 : 0);
        }
        if (garland) {
            // гирляндовая леска: 28 без крючка, 29 крючок, 30 незеритовый, 31 эндер, 32 морковка, 33 гриб, 34–36 перламутровые
            if (hook.is(ModItems.ENDER_HOOK.get())) return 31;
            int gp = pearlIndex(hook);
            if (gp >= 0) return 34 + gp;
            if (hook.is(Items.CARROT)) return 32;
            if (hook.is(Items.WARPED_FUNGUS)) return 33;
            if (hook.is(ModItems.NETHERITE_HOOK.get())) return 30;
            if (hook.is(ModTags.ROD_HOOKS)) return 29;
            return 28;
        }
        if (hook.is(ModItems.ENDER_HOOK.get())) {
            if (line.is(ModItems.PHANTOM_LINE.get())) return 18;
            if (line.is(ModItems.NETHERITE_LINE.get())) return 17;
            return 16;
        }
        int pearl = pearlIndex(hook);
        if (pearl >= 0) {
            // перламутровые крючки: 19…27 = 19 + 3 × леска (0 обычная, 1 незеритовая, 2 фантомная) + цвет (0 белый, 1 чёрный, 2 розовый)
            int lineIndex = line.is(ModItems.PHANTOM_LINE.get()) ? 2 : line.is(ModItems.NETHERITE_LINE.get()) ? 1 : 0;
            return 19 + 3 * lineIndex + pearl;
        }
        if (line.is(ModItems.PHANTOM_LINE.get())) {
            if (hook.is(Items.CARROT)) return 14;
            if (hook.is(Items.WARPED_FUNGUS)) return 15;
            if (hook.is(ModItems.NETHERITE_HOOK.get())) return 13;
            if (hook.is(ModTags.ROD_HOOKS)) return 12;
            return 11;
        }
        boolean netherLine = line.is(ModItems.NETHERITE_LINE.get());
        int base = netherLine ? 4 : 1;
        if (hook.is(Items.CARROT)) return netherLine ? 9 : 7;
        if (hook.is(Items.WARPED_FUNGUS)) return netherLine ? 10 : 8;
        if (hook.is(ModItems.NETHERITE_HOOK.get())) return base + 2;
        if (hook.is(ModTags.ROD_HOOKS)) return base + 1;
        return base;
    }

    /** Цвет перламутрового крючка: 0 белый, 1 чёрный, 2 розовый, −1 не перламутровый. */
    public static int pearlIndex(ItemStack hook) {
        if (hook.is(ModItems.WHITE_PEARL_HOOK.get())) return 0;
        if (hook.is(ModItems.BLACK_PEARL_HOOK.get())) return 1;
        if (hook.is(ModItems.PINK_PEARL_HOOK.get())) return 2;
        return -1;
    }

    /**
     * Вид железной удочки (предикат `newfishing:rod_state` в модели железной удочки): 0 без лески; для лески
     * (1 обычная, 2 незеритовая, 3 фантомная) без поплавка 1, 3, 5 (индекс леска·2 − 1) и с сигнальным поплавком на 1 больше: 2, 4, 6.
     */
    public int ironVisualState() {
        if (!hasLine()) return 0;
        int lineIndex = line.is(ModItems.PHANTOM_LINE.get()) ? 2 : line.is(ModItems.NETHERITE_LINE.get()) ? 1 : 0;
        return 1 + 2 * lineIndex + (hook.is(ModItems.MECHANICAL_HOOK.get()) ? 1 : 0);
    }

    /** Вид лески для модели закинутой удочки (предикат `newfishing:rod_line`): 0 нет, 1 обычная, 2 незеритовая, 3 фантомная, 4 гирляндовая. */
    public int lineKind() {
        if (!hasLine()) return 0;
        if (line.is(ModItems.GARLAND_LINE.get())) return 4;
        if (line.is(ModItems.PHANTOM_LINE.get())) return 3;
        if (line.is(ModItems.NETHERITE_LINE.get())) return 2;
        return 1;
    }

    public RodMods withLine(ItemStack newLine) {
        return new RodMods(newLine, hook, bait);
    }

    public RodMods withHook(ItemStack newHook) {
        return new RodMods(line, newHook, bait);
    }

    public RodMods withBait(ItemStack newBait) {
        return new RodMods(line, hook, newBait);
    }

    @Override
    public boolean equals(Object o) {
        return o instanceof RodMods other
                && ItemStack.matches(line, other.line)
                && ItemStack.matches(hook, other.hook)
                && ItemStack.matches(bait, other.bait);
    }

    @Override
    public int hashCode() {
        return 31 * (31 * ItemStack.hashItemAndComponents(line) + ItemStack.hashItemAndComponents(hook))
                + ItemStack.hashItemAndComponents(bait) + bait.getCount();
    }
}
