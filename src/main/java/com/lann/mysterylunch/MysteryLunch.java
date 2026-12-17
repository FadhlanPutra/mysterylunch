package com.lann.mysterylunch;

import com.mojang.serialization.Codec;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.commands.CommandPermissionLevels;
import net.minecraft.commands.Commands;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.util.Prediction;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class MysteryLunch implements ModInitializer {
    public static final String MOD_ID = "mysterylunch";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

    /** The last day the player received a lunch. Carried over after death. */
    static final AttachmentType<Long> LAST_DAY = AttachmentRegistry.create(
            id("last_day"), builder -> builder.persistent(Codec.LONG).copyOnDeath());

    /** Health cap for a player afflicted with deadly poison. Not a status effect, so milk does not help. */
    static final AttachmentType<Float> DEADLY = AttachmentRegistry.createPersistent(id("deadly_health"), Codec.FLOAT);

    private static final ResourceKey<DamageType> LUNCH_DAMAGE =
            ResourceKey.create(Registries.DAMAGE_TYPE, id("lunch"));

    private static LunchConfig config;
    private static Item lunch;

    static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath(MOD_ID, path);
    }

    static LunchConfig config() {
        return config;
    }

    @Override
    public void onInitialize() {
        ResourceKey<Item> key = ResourceKey.create(Registries.ITEM, id("lunch"));
        FoodProperties food = new FoodProperties.Builder()
                .nutrition(0).saturationModifier(0.0f).alwaysEdible().build();
        lunch = Registry.register(BuiltInRegistries.ITEM, key,
                new LunchItem(new Item.Properties().setId(key).food(food)));

        CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.FOOD_AND_DRINKS)
                .register(output -> output.accept(lunch));

        // /mysterylunch reload (requires gamemaster permission / cheats)
        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) ->
                dispatcher.register(Commands.literal(MOD_ID)
                        .requires(Commands.hasPermission(CommandPermissionLevels.LEVEL_GAMEMASTERS))
                        .then(Commands.literal("reload").executes(context -> {
                            config = LunchConfig.load();
                            context.getSource().sendSuccess(() -> Component.translatable(
                                    "commands.mysterylunch.reload"), true);
                            return 1;
                        }))));

        config = LunchConfig.load();
        // Reload every time a world/server starts, so no game restart is needed.
        ServerLifecycleEvents.SERVER_STARTING.register(server -> config = LunchConfig.load());
        ServerTickEvents.END_SERVER_TICK.register(MysteryLunch::tick);
    }

    private static void tick(MinecraftServer server) {
        long day = server.overworld().getOverworldClockTime() / 24000L;
        boolean checkDay = server.getTickCount() % 20 == 0;

        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            if (!player.isAlive()) continue;
            tickDeadly(player, checkDay);
            if (checkDay && !player.isSpectator()) giveDailyLunch(player, day);
        }
    }

    private static void giveDailyLunch(ServerPlayer player, long day) {
        Long last = player.getAttached(LAST_DAY);
        if (last != null && last == day) return;

        player.setAttached(LAST_DAY, day);
        ItemStack stack = new ItemStack(lunch);
        if (!player.getInventory().add(stack)) {
            player.drop(stack, false, Prediction.SERVER_ONLY); // inventory full
        }
    }

    /** Drops by 1 heart per second. Regeneration and golden apples can no longer raise health. */
    private static void tickDeadly(ServerPlayer player, boolean newSecond) {
        Float limit = player.getAttached(DEADLY);
        if (limit == null) return;

        if (player.isCreative() || player.isSpectator()) {
            player.removeAttached(DEADLY);
            return;
        }

        float health = Math.min(limit, player.getHealth());
        if (newSecond) health -= 2.0f;

        if (health <= 0) {
            // Removed first: if a totem saves the player, the poison is cured as well.
            player.removeAttached(DEADLY);
            // A newly joined player is briefly invulnerable: if it fails, retry on the next tick.
            if (!player.hurtServer(player.level(), lunchDamage(player), Float.MAX_VALUE)) {
                player.setAttached(DEADLY, limit);
            }
            return;
        }

        player.setHealth(health);
        if (newSecond) {
            // setHealth does not trigger damage effects, so send it manually (screen shake, red flash, sound).
            player.level().broadcastDamageEvent(player, lunchDamage(player));
        }
        player.setAttached(DEADLY, health);
    }

    private static DamageSource lunchDamage(ServerPlayer player) {
        return new DamageSource(player.level().registryAccess()
                .lookupOrThrow(Registries.DAMAGE_TYPE).getOrThrow(LUNCH_DAMAGE));
    }

    /** Announce to chat only for deadly poison and the jackpot. */
    static void announce(ServerPlayer player, Outcome outcome) {
        if (outcome != Outcome.DEADLY_POISON && outcome != Outcome.ALL_BUFFS) return;
        player.level().getServer().getPlayerList().broadcastSystemMessage(
                Component.translatable("broadcast.mysterylunch." + outcome.key(), player.getDisplayName()), false);
    }

    static void startDeadly(ServerPlayer player) {
        // Eating again does not change anything.
        if (player.getAttached(DEADLY) == null) {
            player.setAttached(DEADLY, player.getHealth());
        }
    }
}
