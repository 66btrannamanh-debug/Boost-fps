package com.example.superboost;

import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;

/**
 * Bộ điều khiển chất lượng thích ứng.
 *
 * Khi FPS thấp: giảm render distance trước. Nếu đã chạm mức tối thiểu mà vẫn thấp,
 * giảm tiếp các tuỳ chọn phụ theo 3 bậc (entity distance, simulation distance, biome blend).
 * Khi FPS dư: khôi phục ngược lại theo thứ tự.
 * Thoát thế giới thì trả lại đúng các giá trị gốc của người chơi.
 */
public final class QualityController {
    private QualityController() {}

    // Trạng thái hiện tại (đọc bởi mixin, nên để volatile)
    public static volatile int lastFps = 0;
    public static volatile double particleDropChance = 0.0;

    private static int tickCounter = 0;
    private static boolean memoryWarned = false;

    // Giá trị gốc của người chơi
    private static boolean captured = false;
    private static int origRenderDistance;
    private static double origEntityScale;
    private static int origSimDistance;
    private static int origBlend;
    private static int extraLevel = 0; // 0..3

    public static void onJoin(Minecraft mc) {
        capture(mc.options);
        tickCounter = 0;
        extraLevel = 0;
        memoryWarned = false;
    }

    public static void onDisconnect(Minecraft mc) {
        restoreAll(mc.options);
        captured = false;
        lastFps = 0;
        particleDropChance = 0.0;
    }

    public static void onTick(Minecraft mc) {
        SuperBoostConfig cfg = SuperBoostConfig.get();
        if (!cfg.enabled || mc.level == null || mc.player == null) {
            particleDropChance = 0.0;
            return;
        }
        if (!captured) capture(mc.options);
        if (++tickCounter < cfg.checkIntervalTicks) return;
        tickCounter = 0;

        int fps = mc.getFps();
        lastFps = fps;

        boolean low = fps < cfg.targetFps * cfg.lowThreshold;
        boolean veryLow = fps < cfg.targetFps * 0.6;
        boolean high = fps > cfg.targetFps * cfg.highThreshold;

        // Áp lực bộ nhớ: coi như FPS thấp để giảm tải
        if (cfg.memoryGuard && memoryPercent() >= cfg.memoryPressurePercent) {
            low = true;
            high = false;
            if (!memoryWarned) {
                memoryWarned = true;
                SuperBoostClient.LOGGER.warn(
                        "Heap đang dùng >= {}%. Cân nhắc tăng -Xmx hoặc dùng JVM flags trong README.",
                        cfg.memoryPressurePercent);
            }
        } else if (memoryPercent() < cfg.memoryPressurePercent - 10) {
            memoryWarned = false;
        }

        // Tỉ lệ bỏ particle cho các lần spawn tiếp theo
        if (!cfg.particleLimiter) {
            particleDropChance = 0.0;
        } else if (veryLow) {
            particleDropChance = cfg.particleDropWhenVeryLow;
        } else if (low) {
            particleDropChance = cfg.particleDropWhenLow;
        } else {
            particleDropChance = 0.0;
        }

        Options o = mc.options;
        int minRd = cfg.minRenderDistance;
        int maxRd = cfg.maxRenderDistance > 0 ? cfg.maxRenderDistance : origRenderDistance;
        maxRd = Math.max(maxRd, minRd);
        int rd = o.renderDistance().get();

        if (low) {
            if (rd > minRd) {
                setRenderDistance(o, rd - 1, fps);
            } else if (cfg.adjustExtraOptions && extraLevel < 3) {
                extraLevel++;
                applyExtras(o);
                SuperBoostClient.LOGGER.info("FPS={} -> bậc phụ {}", fps, extraLevel);
            }
        } else if (high) {
            if (extraLevel > 0) {
                extraLevel--;
                applyExtras(o);
                SuperBoostClient.LOGGER.info("FPS={} -> bậc phụ {}", fps, extraLevel);
            } else if (rd < maxRd) {
                setRenderDistance(o, rd + 1, fps);
            }
        }
    }

    private static void setRenderDistance(Options o, int value, int fps) {
        int cur = o.renderDistance().get();
        o.renderDistance().set(value);
        SuperBoostClient.LOGGER.info("FPS={} -> render distance {} -> {}", fps, cur, value);
    }

    private static void capture(Options o) {
        origRenderDistance = o.renderDistance().get();
        origEntityScale = o.entityDistanceScaling().get();
        origSimDistance = o.simulationDistance().get();
        origBlend = o.biomeBlendRadius().get();
        captured = true;
    }

    private static void applyExtras(Options o) {
        // bậc 1: entity distance <= 0.5
        o.entityDistanceScaling().set(extraLevel >= 1 ? Math.min(origEntityScale, 0.5) : origEntityScale);
        // bậc 2: simulation distance <= 6
        o.simulationDistance().set(extraLevel >= 2 ? Math.min(origSimDistance, 6) : origSimDistance);
        // bậc 3: tắt biome blend
        o.biomeBlendRadius().set(extraLevel >= 3 ? 0 : origBlend);
    }

    private static void restoreAll(Options o) {
        if (!captured) return;
        extraLevel = 0;
        applyExtras(o);
        o.renderDistance().set(origRenderDistance);
    }

    private static int memoryPercent() {
        Runtime rt = Runtime.getRuntime();
        long used = rt.totalMemory() - rt.freeMemory();
        return (int) (used * 100L / rt.maxMemory());
    }

    // ---- Dùng cho lệnh /superboost status ----
    public static String status(Minecraft mc) {
        Options o = mc.options;
        return String.format("FPS=%d | render=%d | entityScale=%.2f | sim=%d | blend=%d | bậc phụ=%d | bỏ particle=%.0f%% | heap=%d%%",
                mc.getFps(), o.renderDistance().get(), o.entityDistanceScaling().get(),
                o.simulationDistance().get(), o.biomeBlendRadius().get(), extraLevel,
                particleDropChance * 100.0, memoryPercent());
    }
}
