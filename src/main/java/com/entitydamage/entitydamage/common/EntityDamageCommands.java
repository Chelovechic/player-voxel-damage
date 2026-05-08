package com.entitydamage.entitydamage.common;

import com.entitydamage.entitydamage.EntityDamageMod;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = EntityDamageMod.MODID)
public final class EntityDamageCommands {
    private EntityDamageCommands() {
    }

    @SubscribeEvent
    public static void onRegisterCommands(RegisterCommandsEvent event) {
        register(event.getDispatcher());
    }

    private static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(createRoot("entity_damage"));
    }

    private static com.mojang.brigadier.builder.LiteralArgumentBuilder<CommandSourceStack> createRoot(String literal) {
        return Commands.literal(literal)
                .requires(source -> source.hasPermission(2))
                .then(Commands.literal("models_clean")
                        .executes(context -> cleanModels(context.getSource())))
                .then(Commands.argument("player", EntityArgument.player())
                        .then(Commands.literal("reset")
                                .executes(context -> resetDamage(
                                        context.getSource(),
                                        EntityArgument.getPlayer(context, "player")))))
                .then(Commands.argument("player_name", StringArgumentType.string())
                        .then(Commands.literal("reset")
                                .executes(context -> resetDamage(
                                        context.getSource(),
                                        findPlayerByName(context.getSource(), StringArgumentType.getString(context, "player_name"))))));
    }

    private static int resetDamage(CommandSourceStack source, ServerPlayer target) {
        VoxelDamageManager.resetServerState(target.getUUID());
        VoxelDamageManager.sync(target);
        source.sendSuccess(() -> Component.literal("Reset entity damage for " + target.getGameProfile().getName() + "."), true);
        return 1;
    }

    private static int cleanModels(CommandSourceStack source) {
        int removed = 0;
        for (var level : source.getServer().getAllLevels()) {
            for (Entity entity : level.getAllEntities()) {
                if (entity instanceof com.entitydamage.entitydamage.common.entity.PlayerRagdollEntity
                        || entity instanceof com.entitydamage.entitydamage.common.entity.DetachedBodyPartEntity
                        || entity instanceof com.entitydamage.entitydamage.common.entity.BloodDecalEntity) {
                    entity.discard();
                    removed++;
                }
            }
        }
        final int removedCount = removed;
        source.sendSuccess(() -> Component.literal("Removed " + removedCount + " entity damage models."), true);
        return removed;
    }

    private static ServerPlayer findPlayerByName(CommandSourceStack source, String name) throws CommandSyntaxException {
        ServerPlayer target = source.getServer().getPlayerList().getPlayerByName(name);
        if (target == null) {
            throw EntityArgument.NO_PLAYERS_FOUND.create();
        }
        return target;
    }
}
