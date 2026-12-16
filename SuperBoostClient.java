package com.example.superboost;

import com.mojang.brigadier.CommandDispatcher;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandManager;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class SuperBoostClient implements ClientModInitializer {
    public static final String MOD_ID = "superboost";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

    @Override
    public void onInitializeClient() {
        SuperBoostConfig.load();

        ClientPlayConnectionEvents.JOIN.register((handler, sender, client) -> QualityController.onJoin(client));
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> QualityController.onDisconnect(client));
        ClientTickEvents.END_CLIENT_TICK.register(QualityController::onTick);

        ClientCommandRegistrationCallback.EVENT.register((dispatcher, registryAccess) -> registerCommands(dispatcher));

        LOGGER.info("SuperBoost đã được tải");
    }

    private static void registerCommands(CommandDispatcher<FabricClientCommandSource> dispatcher) {
        dispatcher.register(ClientCommandManager.literal("superboost")
                .executes(ctx -> status(ctx.getSource()))
                .then(ClientCommandManager.literal("status")
                        .executes(ctx -> status(ctx.getSource())))
                .then(ClientCommandManager.literal("toggle")
                        .executes(ctx -> {
                            SuperBoostConfig cfg = SuperBoostConfig.get();
                            cfg.enabled = !cfg.enabled;
                            SuperBoostConfig.save();
                            ctx.getSource().sendFeedback(Component.literal(
                                    "SuperBoost: " + (cfg.enabled ? "BẬT" : "TẮT")));
                            return 1;
                        }))
                .then(ClientCommandManager.literal("reload")
                        .executes(ctx -> {
                            SuperBoostConfig.load();
                            ctx.getSource().sendFeedback(Component.literal("SuperBoost: đã nạp lại config"));
                            return 1;
                        })));
    }

    private static int status(FabricClientCommandSource source) {
        source.sendFeedback(Component.literal("SuperBoost: " + QualityController.status(Minecraft.getInstance())));
        return 1;
    }
}
