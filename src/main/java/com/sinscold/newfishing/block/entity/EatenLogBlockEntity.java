package com.sinscold.newfishing.block.entity;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import com.sinscold.newfishing.entity.Beetle;
import com.sinscold.newfishing.registry.ModBlockEntities;
import com.sinscold.newfishing.registry.ModEntities;
import com.sinscold.newfishing.registry.ModItems;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.LongTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/**
 * Жильё жуков в выеденном бревне: жуки, зашедшие внутрь (сохранены целиком, выходят через {@link #INSIDE_TICKS}), и личинки
 * (созревают {@link #LARVA_TICKS}, потом из них выходит жук, ищущий новое дерево). Времена хранятся метками игрового времени,
 * а срабатывает всё отложенным тиком блока (никаких проверок каждый тик).
 */
public class EatenLogBlockEntity extends BlockEntity {
    /** Сколько жук сидит в бревне. */
    public static final int INSIDE_TICKS = 200;
    /** Созревание личинки: 3 игровых дня. */
    public static final long LARVA_TICKS = 3 * 24000L;
    private static final int MAX_INSIDE = 2;
    private static final int MAX_LARVAE = 3;

    private final List<CompoundTag> inside = new ArrayList<>();
    private long releaseAt;
    private final List<Long> larvae = new ArrayList<>();

    public EatenLogBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.EATEN_LOG.get(), pos, state);
    }

    /** Жук заходит в бревно (и откладывает личинку, если lay). false — бревно занято. */
    public boolean enter(Beetle beetle, boolean lay) {
        if (!(level instanceof ServerLevel server) || inside.size() >= MAX_INSIDE) return false;
        CompoundTag tag = new CompoundTag();
        if (!beetle.save(tag)) return false;
        tag.remove("UUID");
        tag.remove("Pos");
        tag.remove("Motion");
        if (inside.isEmpty()) releaseAt = server.getGameTime() + INSIDE_TICKS;
        inside.add(tag);
        if (lay && larvae.size() < MAX_LARVAE) larvae.add(server.getGameTime() + LARVA_TICKS);
        setChanged();
        reschedule(server);
        return true;
    }

    /** Отложенный тик блока: выпускает вышедших жуков и вылупившихся личинок. */
    public void process(ServerLevel server) {
        long now = server.getGameTime();
        if (!inside.isEmpty() && now >= releaseAt) {
            for (CompoundTag tag : inside) spawn(server, tag);
            inside.clear();
        }
        for (int i = larvae.size() - 1; i >= 0; i--) {
            if (now >= larvae.get(i)) {
                larvae.remove(i);
                Beetle adult = ModEntities.BEETLE.get().create(server);
                if (adult != null) place(server, adult); // без дома: сам найдёт дерево
            }
        }
        setChanged();
        reschedule(server);
    }

    private void reschedule(ServerLevel server) {
        long next = Long.MAX_VALUE;
        if (!inside.isEmpty()) next = Math.min(next, releaseAt);
        for (long t : larvae) next = Math.min(next, t);
        if (next != Long.MAX_VALUE) server.scheduleTick(worldPosition, getBlockState().getBlock(), (int) Math.max(1, Math.min(next - server.getGameTime(), 1_000_000)));
    }

    private void spawn(ServerLevel server, CompoundTag tag) {
        Optional<Entity> created = EntityType.create(tag, server);
        if (created.isPresent() && created.get() instanceof Beetle beetle) place(server, beetle);
    }

    /** Ставит жука у свободной грани бревна. */
    private void place(ServerLevel server, Beetle beetle) {
        Vec3 at = Vec3.atCenterOf(worldPosition).add(0.0, 0.7, 0.0);
        for (Direction d : Direction.values()) {
            BlockPos next = worldPosition.relative(d);
            if (server.getBlockState(next).getCollisionShape(server, next).isEmpty()) {
                at = Vec3.atCenterOf(next);
                break;
            }
        }
        beetle.moveTo(at.x, at.y - 0.25, at.z, server.random.nextFloat() * 360.0F, 0.0F);
        server.addFreshEntity(beetle);
    }

    /** Бревно сломали: жуки выходят, личинки выпадают предметом «личинка» (вместе с обычным дропом бревна). */
    public void dropContents(ServerLevel server) {
        for (CompoundTag tag : inside) spawn(server, tag);
        inside.clear();
        for (int i = 0; i < larvae.size(); i++) {
            net.minecraft.world.level.block.Block.popResource(server, worldPosition, new ItemStack(ModItems.FAT_GRUB.get()));
        }
        larvae.clear();
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        ListTag list = new ListTag();
        list.addAll(inside);
        tag.put("Inside", list);
        tag.putLong("ReleaseAt", releaseAt);
        ListTag lv = new ListTag();
        for (long t : larvae) lv.add(LongTag.valueOf(t));
        tag.put("Larvae", lv);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        inside.clear();
        ListTag list = tag.getList("Inside", Tag.TAG_COMPOUND);
        for (int i = 0; i < list.size(); i++) inside.add(list.getCompound(i));
        releaseAt = tag.getLong("ReleaseAt");
        larvae.clear();
        ListTag lv = tag.getList("Larvae", Tag.TAG_LONG);
        for (int i = 0; i < lv.size(); i++) larvae.add(((LongTag) lv.get(i)).getAsLong());
    }
}
