package com.sinscold.newfishing.entity;

import java.util.HashSet;
import java.util.Set;

import javax.annotation.Nullable;

import com.sinscold.newfishing.registry.ModAttachments;

import net.minecraft.world.entity.LivingEntity;

/**
 * Связь существа с гарпунами (не сохраняется): какой снаряд оно выпустило и какие снаряды сидят в нём самом.
 * У клиента и сервера свои экземпляры, каждая сторона заполняет их из {@link HarpoonProjectile#tick()}.
 */
public final class HarpoonLink {
    @Nullable
    private HarpoonProjectile fired;
    private final Set<HarpoonProjectile> stuck = new HashSet<>();
    /** Игрок-цель жмёт движение прочь от стрелка (сообщает клиент, см. HarpoonStrugglePayload). */
    public boolean fleeing;

    public static HarpoonLink of(LivingEntity entity) {
        return entity.getData(ModAttachments.HARPOON.get());
    }

    /** Выпущенный и ещё не вернувшийся снаряд этого существа. */
    @Nullable
    public static HarpoonProjectile firedBy(LivingEntity entity) {
        if (!entity.hasData(ModAttachments.HARPOON.get())) return null;
        HarpoonLink link = of(entity);
        if (link.fired != null && link.fired.isRemoved()) link.fired = null;
        return link.fired;
    }

    /** Снаряды, которые сейчас сидят в этом существе. */
    public static Set<HarpoonProjectile> stuckIn(LivingEntity entity) {
        if (!entity.hasData(ModAttachments.HARPOON.get())) return Set.of();
        HarpoonLink link = of(entity);
        link.stuck.removeIf(harpoon -> harpoon.isRemoved() || harpoon.getHooked() != entity);
        return link.stuck;
    }

    void setFired(HarpoonProjectile harpoon) {
        this.fired = harpoon;
    }

    void addStuck(HarpoonProjectile harpoon) {
        this.stuck.add(harpoon);
    }
}
