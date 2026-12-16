package com.example.superboost;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.item.ItemEntity;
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

        // Item rơi và orb kinh nghiệm dùng khoảng cách ngắn hơn
        double limit = (entity instanceof ItemEntity || entity instanceof ExperienceOrb)
                ? cfg.itemCullDistance
                : cfg.entityCullDistance;
        if (cfg.maxFpsMode) limit = Math.min(limit, cfg.maxModeEntityCullDistance);

        // Khi FPS thấp thì thu hẹp thêm
        limit *= QualityController.cullScale;

        return entity.distanceToSqr(camX, camY, camZ) > limit * limit;
    }
}
