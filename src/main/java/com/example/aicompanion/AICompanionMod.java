package com.example.aicompanion;

import com.example.aicompanion.ai.CompanionConfig;
import com.example.aicompanion.ai.GeminiClient;
import com.example.aicompanion.entity.CompanionEntity;
import com.mojang.brigadier.arguments.StringArgumentType;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.message.v1.ServerMessageEvents;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricEntityTypeBuilder;
import net.minecraft.entity.EntityDimensions;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.SpawnGroup;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.server.command.CommandManager;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;

import java.util.List;

public class AICompanionMod implements ModInitializer {
    public static final String ID = "aicompanion";

    public static final EntityType<CompanionEntity> COMPANION = Registry.register(
            Registries.ENTITY_TYPE, Identifier.of(ID, "companion"),
            FabricEntityTypeBuilder.create(SpawnGroup.MISC, CompanionEntity::new)
                    .dimensions(EntityDimensions.fixed(0.6f, 1.8f)).trackRangeBlocks(64).build());

    @Override
    public void onInitialize() {
        CompanionConfig.load();
        FabricDefaultAttributeRegistry.register(COMPANION, CompanionEntity.createAttributes());

        // /companion spawn | dismiss | key <ключ> | model <имя> | name <имя>
        CommandRegistrationCallback.EVENT.register((d, reg, env) -> d.register(
            CommandManager.literal("companion")
                .then(CommandManager.literal("spawn").executes(ctx -> {
                    ServerPlayerEntity p = ctx.getSource().getPlayerOrThrow();
                    ServerWorld w = p.getServerWorld();
                    CompanionEntity c = COMPANION.create(w);
                    c.refreshPositionAndAngles(p.getX(), p.getY(), p.getZ(), p.getYaw(), 0);
                    c.setOwner(p);
                    c.equipStack(net.minecraft.entity.EquipmentSlot.MAINHAND, new net.minecraft.item.ItemStack(net.minecraft.item.Items.IRON_SWORD));
                    w.spawnEntity(c);
                    ctx.getSource().sendFeedback(() -> Text.literal("Компаньон появился. Напиши в чат его имя + сообщение."), false);
                    return 1;
                }))
                .then(CommandManager.literal("dismiss").executes(ctx -> {
                    ServerPlayerEntity p = ctx.getSource().getPlayerOrThrow();
                    p.getServerWorld().getEntitiesByType(COMPANION, c -> p.getUuid().equals(c.getOwnerId())).forEach(CompanionEntity::discard);
                    return 1;
                }))
                .then(CommandManager.literal("key").requires(s -> s.hasPermissionLevel(2))
                    .then(CommandManager.argument("key", StringArgumentType.greedyString()).executes(ctx -> {
                        CompanionConfig.get().apiKey = StringArgumentType.getString(ctx, "key").trim();
                        CompanionConfig.save();
                        ctx.getSource().sendFeedback(() -> Text.literal("API-ключ сохранён."), false);
                        return 1;
                    })))
                .then(CommandManager.literal("model").requires(s -> s.hasPermissionLevel(2))
                    .then(CommandManager.argument("model", StringArgumentType.word()).executes(ctx -> {
                        CompanionConfig.get().model = StringArgumentType.getString(ctx, "model");
                        CompanionConfig.save();
                        return 1;
                    })))
                .then(CommandManager.literal("name").requires(s -> s.hasPermissionLevel(2))
                    .then(CommandManager.argument("name", StringArgumentType.word()).executes(ctx -> {
                        CompanionConfig.get().companionName = StringArgumentType.getString(ctx, "name");
                        CompanionConfig.save();
                        return 1;
                    })))
        ));

        // Игрок пишет в чат: "Крис, привет" -> отвечает Gemini
        ServerMessageEvents.CHAT_MESSAGE.register((msg, sender, params) -> {
            String text = msg.getSignedContent();
            String name = CompanionConfig.get().companionName;
            if (!text.toLowerCase().startsWith(name.toLowerCase())) return;
            ServerWorld w = sender.getServerWorld();
            List<? extends CompanionEntity> mine = w.getEntitiesByType(COMPANION, c -> sender.getUuid().equals(c.getOwnerId()));
            if (mine.isEmpty()) return;
            CompanionEntity c = mine.get(0);

            String question = text.substring(name.length()).replaceFirst("^[,:\\s]+", "");
            synchronized (c.history) {
                c.history.add(new String[]{"user", sender.getName().getString() + ": " + question});
                while (c.history.size() > CompanionConfig.get().maxHistory) c.history.remove(0);
            }
            String sys = CompanionConfig.get().systemPrompt
                    .replace("%name%", name).replace("%owner%", sender.getName().getString())
                    + " Здоровье: " + (int) c.getHealth() + "/20.";
            List<String[]> snapshot;
            synchronized (c.history) { snapshot = List.copyOf(c.history); }

            GeminiClient.ask(sys, snapshot).thenAccept(answer ->
                sender.server.execute(() -> {
                    synchronized (c.history) { c.history.add(new String[]{"model", answer}); }
                    sender.server.getPlayerManager().broadcast(Text.literal("<" + name + "> " + answer), false);
                }));
        });
    }
}
