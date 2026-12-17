package com.sinscold.newfishing.item;

import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/**
 * Сачок: удар (ЛКМ) по маленькому существу (см. CapturedMobs.isCatchable) ловит его в предмет «пойманный моб» вместо урона
 * (CapturedMobEvents.onAttack); остальных существ сачок бьёт как обычно. Ловит и раздатчик.
 */
public class BugNetItem extends Item {
    public BugNetItem(Properties properties) {
        super(properties);
    }

    /** Последняя попытка сломать блок сачком: позиция и время мира (отдельно для клиента и сервера, ключ — объект игрока). */
    private static final java.util.Map<Player, long[]> LAST_TRY = new java.util.WeakHashMap<>();

    /**
     * Блок сачком ломается не от щелчка, а только если держать кнопку: первая попытка по блоку отменяется, следующая по тому же блоку в
     * пределах полсекунды (зажатая кнопка повторяет попытку каждые 5 тиков в творческом и каждый тик у мгновенных блоков) проходит.
     * В выживании так только у мгновенно ломающихся блоков (трава, цветы); обычные и так ломаются только зажатием.
     */
    @Override
    public boolean canAttackBlock(net.minecraft.world.level.block.state.BlockState state, net.minecraft.world.level.Level level,
            net.minecraft.core.BlockPos pos, Player player) {
        if (!player.isCreative() && state.getDestroySpeed(level, pos) != 0.0F) return true;
        long now = level.getGameTime();
        long[] last = LAST_TRY.get(player);
        boolean held = last != null && last[0] == pos.asLong() && now - last[1] <= 10;
        LAST_TRY.put(player, new long[] {pos.asLong(), now});
        return held;
    }

    /** Ловит существо ударом игрока. Возвращает true, если удар надо отменить (пойман или нет места); false — бить как обычно. */
    public static boolean catchByHit(ItemStack stack, Player player, LivingEntity target, InteractionHand hand) {
        if (!CapturedMobs.isCatchable(target)) return false;
        if (player.level().isClientSide) return true;
        ItemStack captured = CapturedMobs.capture(target);
        if (captured.isEmpty()) return false;
        // сначала в инвентарь: выброшенный предмет тут же выпустил бы моба обратно
        if (!player.getInventory().add(captured)) {
            player.displayClientMessage(Component.translatable("message.newfishing.net_inventory_full"), true);
            return true;
        }
        CapturedMobs.dropLeash(target);
        target.discard();
        player.level().playSound(null, target.getX(), target.getY(), target.getZ(), SoundEvents.ITEM_PICKUP, SoundSource.PLAYERS, 0.8F, 1.2F);
        stack.hurtAndBreak(1, player, net.minecraft.world.entity.LivingEntity.getSlotForHand(hand));
        return true;
    }
}
