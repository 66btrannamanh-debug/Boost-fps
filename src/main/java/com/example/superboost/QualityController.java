package com.example.superboost;

import net.minecraft.client.CloudStatus;
import net.minecraft.client.GraphicsStatus;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import net.minecraft.server.level.ParticleStatus;

/**
 * Bộ điều khiển chất lượng.
 *
 * 1) Boost cứng: tắt mây/bóng, particle tối thiểu, mở khoá FPS, tắt VSync.
 * 2) MAX FPS: ép sẵn render/simulation/entity distance và biome blend xuống thấp.
 * 3) Thích ứng: FPS thấp thì giảm tiếp (render distance, rồi 3 bậc phụ), FPS dư thì khôi phục dần.
 * Thoát thế giới thì trả lại đúng các giá trị gốc của người chơi.
 */
public final class QualityController {
    private QualityController() {}

    // Trạng thái hiện tại (đọc bởi mixin, nên để volatile)
    public static volatile int lastFps = 0;
    public static volatile double particleDropChance = 0.0;
    /** Hệ số thu nhỏ khoảng cách culling: 1.0 bình thường, nhỏ hơn khi FPS thấp */
    public static volatile double cullScale = 1.0;

    private static int tickCounter = 0;
    private static boolean memoryWarned = false;

    // Giá trị gốc của người chơi
    private static boolean captured = false;
    private static int origRenderDistance;
    private static double origEntityScale;
    private static int origSimDistance;
    private static int origBlend;
    private static int extraLevel = 0; // 0..3

    // Giá trị nền (sau khi áp MAX FPS nếu bật)
    private static double baseEntityScale;
    private static int baseSimDistance;
    private static int baseBlend;

    // Giá trị gốc cho Boost cứng
    private static CloudStatus origClouds;
    private static boolean origShadows;
    private static ParticleStatus origParticles;
    private static int origFpsLimit;
    private static boolean origVsync;
    private static GraphicsStatus origGraphics;
    private static boolean origAo;
    private static boolean hardApplied = false;
    private static boolean baseApplied = false;

    public static void onJoin(Minecraft mc) {
        capture(mc.options);
        tickCounter = 0;
        extraLevel = 0;
        memoryWarned = false;
        applyHard(mc.options);
    }

    public static void onDisconnect(Minecraft mc) {
        restoreHard(mc.options);
        restoreAll(mc.options);
        captured = false;
        baseApplied = false;
        lastFps = 0;
        particleDropChance = 0.0;
        cullScale = 1.0;
    }

    public static void onTick(Minecraft mc) {
        SuperBoostConfig cfg = SuperBoostConfig.get();
        if (!cfg.enabled || mc.level == null || mc.player == null) {
            particleDropChance = 0.0;
            cullScale = 1.0;
            return;
        }
        if (!captured) capture(mc.options);
        applyHard(mc.options);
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

        // Thu hẹp khoảng cách culling khi FPS thấp
        cullScale = veryLow ? 0.5 : (low ? 0.75 : 1.0);

        Options o = mc.options;
        int minRd = cfg.minRenderDistance;
        int maxRd = cfg.maxRenderDistance > 0 ? cfg.maxRenderDistance : origRenderDistance;
        if (cfg.maxFpsMode) maxRd = Math.min(maxRd, cfg.maxModeRenderDistance);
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

    /** Boost cứng + MAX FPS: áp một lần khi vào thế giới. */
    private static void applyHard(Options o) {
        SuperBoostConfig cfg = SuperBoostConfig.get();
        if (!cfg.enabled) return;

        if (cfg.hardBoost && !hardApplied) {
            origClouds = o.cloudStatus().get();
            origShadows = o.entityShadows().get();
            origParticles = o.particles().get();
            origFpsLimit = o.framerateLimit().get();
            origVsync = o.enableVsync().get();
            origGraphics = o.graphicsMode().get();
            origAo = o.ambientOcclusion().get();
            hardApplied = true;

            if (cfg.fastGraphics) {
                o.graphicsMode().set(GraphicsStatus.FAST);
                o.ambientOcclusion().set(false);
            }
            o.cloudStatus().set(CloudStatus.OFF);
            o.entityShadows().set(false);
            o.particles().set(ParticleStatus.MINIMAL);
            o.framerateLimit().set(260); // 260 = không giới hạn
            o.enableVsync().set(false);
            SuperBoostClient.LOGGER.info("Boost cứng: tắt mây/bóng, particle tối thiểu, mở khoá FPS, tắt VSync");
        }

        if (cfg.maxFpsMode && !baseApplied) {
            baseApplied = true;
            int cap = Math.min(origRenderDistance, cfg.maxModeRenderDistance);
            if (o.renderDistance().get() > cap) o.renderDistance().set(cap);
            applyExtras(o);
            SuperBoostClient.LOGGER.info("MAX FPS: render={} sim={} entityScale={} blend={}",
                    o.renderDistance().get(), baseSimDistance, baseEntityScale, baseBlend);
        }
    }

    private static void restoreHard(Options o) {
        if (!hardApplied) return;
        o.cloudStatus().set(origClouds);
        o.entityShadows().set(origShadows);
        o.particles().set(origParticles);
        o.framerateLimit().set(origFpsLimit);
        o.enableVsync().set(origVsync);
        o.graphicsMode().set(origGraphics);
        o.ambientOcclusion().set(origAo);
        hardApplied = false;
    }

    private static void setRenderDistance(Options o, int value, int fps) {
        int cur = o.renderDistance().get();
        o.renderDistance().set(value);
        SuperBoostClient.LOGGER.info("FPS={} -> render distance {} -> {}", fps, cur, value);
    }

    private static void capture(Options o) {
        SuperBoostConfig cfg = SuperBoostConfig.get();
        origRenderDistance = o.renderDistance().get();
        origEntityScale = o.entityDistanceScaling().get();
        origSimDistance = o.simulationDistance().get();
        origBlend = o.biomeBlendRadius().get();

        boolean mx = cfg.maxFpsMode;
        baseEntityScale = mx ? Math.min(origEntityScale, 0.5) : origEntityScale;
        baseSimDistance = mx ? Math.min(origSimDistance, cfg.maxModeSimulationDistance) : origSimDistance;
        baseBlend = mx ? 0 : origBlend;
        captured = true;
    }

    /** Áp giá trị nền (MAX FPS) cộng thêm các bậc phụ theo extraLevel. */
    private static void applyExtras(Options o) {
        o.entityDistanceScaling().set(extraLevel >= 1 ? Math.min(baseEntityScale, 0.5) : baseEntityScale);
        o.simulationDistance().set(extraLevel >= 2 ? Math.min(baseSimDistance, 5) : baseSimDistance);
        o.biomeBlendRadius().set(extraLevel >= 3 ? 0 : baseBlend);
    }

    private static void restoreAll(Options o) {
        if (!captured) return;
        extraLevel = 0;
        o.entityDistanceScaling().set(origEntityScale);
        o.simulationDistance().set(origSimDistance);
        o.biomeBlendRadius().set(origBlend);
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
        return String.format("FPS=%d | render=%d | entityScale=%.2f | sim=%d | blend=%d | bậc phụ=%d | cull=%.0f%% | bỏ particle=%.0f%% | heap=%d%%",
                mc.getFps(), o.renderDistance().get(), o.entityDistanceScaling().get(),
                o.simulationDistance().get(), o.biomeBlendRadius().get(), extraLevel,
                cullScale * 100.0, particleDropChance * 100.0, memoryPercent());
    }
}
