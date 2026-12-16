package com.example.superboost;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;

/** Quyết định có bỏ vẽ một entity xa hay không. */
public final class EntityCuller {
    private EntityCuller() {}

    public static boolean shouldCull(Entity entity, double camX, double camY, double camZ) {
        SuperBoostConfig cfg = SuperBoostConfig.get();
        if (!cfg.enabled || !cfg.entityCulling) return false;

        // Không bao giờ ẩn: người chơi, entity phát sáng, entity to (rồng, wither, ...), entity đang chở người
        if (entity instanceof Player) return false;
        if (entity.isCurrentlyGlowing()) return false;
        if (entity.getBbWidth() > 3.0F || entity.getBbHeight() > 4.0F) return false;
        if (entity.isVehicle()) return false;

        double limit = cfg.entityCullDistance;
        return entity.distanceToSqr(camX, camY, camZ) > limit * limit;
    }
}
