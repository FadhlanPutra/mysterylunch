package com.lann.mysterylunch;

import com.mojang.authlib.GameProfile;
import io.netty.channel.embedded.EmbeddedChannel;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.Connection;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.game.ServerboundPlayerLoadedPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;

public class MysteryLunchTest {

    // ---------- config ----------

    @GameTest
    public void configNegativeBecomesZero(GameTestHelper helper) {
        LunchConfig config = LunchConfig.load(configFile(
                "{\"weights\":{\"poison\":-5,\"normal\":10}}"));
        check(helper, config.weight(Outcome.POISON) == 0, "negative weight must be 0");
        check(helper, config.weight(Outcome.NORMAL) == 10, "normal weight must be 10");
        check(helper, config.weight(Outcome.FULL) == Outcome.FULL.defaultWeight, "missing weight must use default");
        helper.succeed();
    }

    @GameTest
    public void configBrokenKeepsFile(GameTestHelper helper) {
        Path path = configFile("{ broken");
        LunchConfig config = LunchConfig.load(path);
        check(helper, config.weight(Outcome.POISON) == 70, "must use defaults");
        try {
            check(helper, Files.readString(path).equals("{ broken"), "file must not be overwritten");
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        helper.succeed();
    }

    @GameTest
    public void rollUsesWeights(GameTestHelper helper) {
        LunchConfig config = LunchConfig.load(configFile("{\"weights\":{\"deadly_poison\":0,\"poison\":0,"
                + "\"no_hunger\":0,\"rotten\":0,\"normal\":30,\"full\":90,\"all_buffs\":0}}"));
        check(helper, config.roll(0.0) == Outcome.NORMAL, "start of range must be normal");
        check(helper, config.roll(0.24) == Outcome.NORMAL, "24% must still be normal");
        check(helper, config.roll(0.26) == Outcome.FULL, "26% must be full");
        check(helper, config.roll(0.999) == Outcome.FULL, "end of range must be full");
        helper.succeed();
    }

    // ---------- effects ----------

    @GameTest
    public void hungerPerOutcome(GameTestHelper helper) {
        ServerPlayer player = join(helper);
        expectFood(helper, player, Outcome.NO_HUNGER, 10);
        expectFood(helper, player, Outcome.POISON, 15);
        check(helper, player.hasEffect(MobEffects.POISON), "must be poisoned");
        expectFood(helper, player, Outcome.ROTTEN, 14);
        check(helper, player.hasEffect(MobEffects.HUNGER), "must become hungry quickly");
        expectFood(helper, player, Outcome.NORMAL, 15);
        expectFood(helper, player, Outcome.FULL, 20);
        LunchItem.apply(player, Outcome.ALL_BUFFS);
        check(helper, player.hasEffect(MobEffects.REGENERATION), "must receive buffs");
        finish(helper, player);
    }

    @GameTest(maxTicks = 400)
    public void deadlyPoisonKillsDespiteMilkAndRegen(GameTestHelper helper) {
        ServerPlayer player = join(helper);
        LunchItem.apply(player, Outcome.DEADLY_POISON);
        player.removeAllEffects(); // same as drinking milk
        player.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 400, 3));
        helper.succeedWhen(() -> {
            check(helper, !player.isAlive(), "player must die");
            leave(player);
        });
    }

    @GameTest(maxTicks = 400)
    public void totemSavesAndCures(GameTestHelper helper) {
        ServerPlayer player = join(helper);
        player.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.TOTEM_OF_UNDYING));
        player.setHealth(4.0f);
        MysteryLunch.startDeadly(player);
        helper.runAfterDelay(100, () -> {
            check(helper, player.isAlive(), "totem must save the player");
            check(helper, player.getOffhandItem().isEmpty(), "totem must be consumed");
            check(helper, player.getAttached(MysteryLunch.DEADLY) == null, "poison must be gone");
            finish(helper, player);
        });
    }

    // ---------- daily lunch ----------

    @GameTest(maxTicks = 200)
    public void oneLunchPerDay(GameTestHelper helper) {
        ServerPlayer player = join(helper);
        helper.runAfterDelay(50, () -> {
            check(helper, countLunch(player) == 1, "first day must give exactly 1 lunch");
            player.setAttached(MysteryLunch.LAST_DAY, -1L); // pretend the day has changed
        });
        helper.runAfterDelay(100, () -> {
            check(helper, countLunch(player) == 2, "new day must give 1 more");
            finish(helper, player);
        });
    }

    // ---------- helpers ----------

    /** A real survival player with a fake connection. */
    private static ServerPlayer join(GameTestHelper helper) {
        MinecraftServer server = helper.getLevel().getServer();
        String name = "t" + UUID.randomUUID().toString().substring(0, 8);
        CommonListenerCookie cookie = CommonListenerCookie.createInitial(
                new GameProfile(UUID.randomUUID(), name), false);
        ServerPlayer player = new ServerPlayer(server, helper.getLevel(),
                cookie.gameProfile(), cookie.clientInformation());
        Connection connection = new Connection(PacketFlow.SERVERBOUND);
        new EmbeddedChannel(connection);
        server.getPlayerList().placeNewPlayer(connection, player, cookie);
        player.setGameMode(GameType.SURVIVAL);
        // Without this, a newly joined player is still invulnerable to damage.
        player.connection.handleAcceptPlayerLoad(new ServerboundPlayerLoadedPacket());
        return player;
    }

    private static void leave(ServerPlayer player) {
        player.level().getServer().getPlayerList().remove(player);
    }

    private static void finish(GameTestHelper helper, ServerPlayer player) {
        leave(player);
        helper.succeed();
    }

    private static void expectFood(GameTestHelper helper, ServerPlayer player, Outcome outcome, int expected) {
        player.getFoodData().setFoodLevel(10);
        LunchItem.apply(player, outcome);
        int actual = player.getFoodData().getFoodLevel();
        check(helper, actual == expected, outcome + ": hunger " + actual + ", expected " + expected);
    }

    private static int countLunch(ServerPlayer player) {
        int count = 0;
        for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
            ItemStack stack = player.getInventory().getItem(i);
            if (stack.getItem() instanceof LunchItem) count += stack.getCount();
        }
        return count;
    }

    private static Path configFile(String json) {
        try {
            Path path = Files.createTempFile("mysterylunch", ".json");
            Files.writeString(path, json);
            return path;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static void check(GameTestHelper helper, boolean condition, String message) {
        helper.assertTrue(condition, Component.literal(message));
    }
}
