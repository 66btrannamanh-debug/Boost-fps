package com.example.superboost;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/** Cấu hình lưu tại config/superboost.json */
public class SuperBoostConfig {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Path PATH = FabricLoader.getInstance().getConfigDir().resolve("superboost.json");

    private static SuperBoostConfig instance = new SuperBoostConfig();

    // ---- Bật/tắt chung ----
    public boolean enabled = true;

    // ---- Tự chỉnh chất lượng theo FPS ----
    public int targetFps = 90;
    /** Giảm khi FPS < targetFps * lowThreshold */
    public double lowThreshold = 0.8;
    /** Tăng lại khi FPS > targetFps * highThreshold */
    public double highThreshold = 1.4;
    public int minRenderDistance = 6;
    /** 0 = lấy theo render distance gốc của người chơi lúc vào thế giới */
    public int maxRenderDistance = 0;
    /** Số tick giữa 2 lần kiểm tra (20 tick = 1 giây) */
    public int checkIntervalTicks = 100;
    /** Cho phép giảm thêm entity distance / simulation distance / biome blend khi đã xuống render distance tối thiểu */
    public boolean adjustExtraOptions = true;

    // ---- Culling entity ----
    public boolean entityCulling = true;
    /** Không vẽ entity xa hơn số block này (trừ người chơi, entity to, entity phát sáng) */
    public int entityCullDistance = 64;

    // ---- Giới hạn particle ----
    public boolean particleLimiter = true;
    /** Tỉ lệ bỏ particle mới khi FPS < target * lowThreshold (0.0 - 1.0) */
    public double particleDropWhenLow = 0.3;
    /** Tỉ lệ bỏ particle mới khi FPS < target * 0.6 */
    public double particleDropWhenVeryLow = 0.6;

    // ---- Áp lực bộ nhớ ----
    public boolean memoryGuard = true;
    /** % heap đang dùng được coi là "căng", sẽ giảm chất lượng */
    public int memoryPressurePercent = 90;

    public static SuperBoostConfig get() {
        return instance;
    }

    public static void load() {
        if (Files.exists(PATH)) {
            try (Reader r = Files.newBufferedReader(PATH, StandardCharsets.UTF_8)) {
                SuperBoostConfig loaded = GSON.fromJson(r, SuperBoostConfig.class);
                if (loaded != null) instance = loaded;
            } catch (Exception e) {
                SuperBoostClient.LOGGER.warn("Không đọc được config, dùng mặc định", e);
            }
        }
        instance.sanitize();
        save();
    }

    public static void save() {
        try {
            Files.createDirectories(PATH.getParent());
            try (Writer w = Files.newBufferedWriter(PATH, StandardCharsets.UTF_8)) {
                GSON.toJson(instance, w);
            }
        } catch (IOException e) {
            SuperBoostClient.LOGGER.warn("Không ghi được config", e);
        }
    }

    private void sanitize() {
        targetFps = Math.max(20, targetFps);
        minRenderDistance = Math.max(2, minRenderDistance);
        checkIntervalTicks = Math.max(20, checkIntervalTicks);
        entityCullDistance = Math.max(16, entityCullDistance);
        lowThreshold = Math.min(Math.max(lowThreshold, 0.1), 1.0);
        highThreshold = Math.max(highThreshold, 1.05);
        particleDropWhenLow = Math.min(Math.max(particleDropWhenLow, 0.0), 1.0);
        particleDropWhenVeryLow = Math.min(Math.max(particleDropWhenVeryLow, 0.0), 1.0);
        memoryPressurePercent = Math.min(Math.max(memoryPressurePercent, 50), 99);
    }
}
