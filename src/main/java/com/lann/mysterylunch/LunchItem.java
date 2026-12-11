package com.lann.mysterylunch;

import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

public class LunchItem extends Item {
    private static final int HOUR = 20 * 60 * 60;
    private static final int BUFF_TICKS = 20 * 60 * 5;

    public LunchItem(Properties properties) {
        super(properties);
    }

    @Override
    public ItemStack finishUsingItem(ItemStack stack, Level level, LivingEntity entity) {
        ItemStack result = super.finishUsingItem(stack, level, entity);
        if (entity instanceof ServerPlayer player) {
            apply(player, MysteryLunch.config().roll(player.getRandom().nextDouble()));
        }
        return result;
    }

    static void apply(ServerPlayer player, Outcome outcome) {
        switch (outcome) {
            case DEADLY_POISON -> {
                MysteryLunch.startDeadly(player);
                effect(player, MobEffects.NAUSEA, 20 * 15, 0);
            }
            case POISON -> {
                player.getFoodData().eat(5, 0.6f);
                effect(player, MobEffects.POISON, HOUR, 0);
            }
            case NO_HUNGER -> { }
            case ROTTEN -> {
                player.getFoodData().eat(4, 0.1f);
                effect(player, MobEffects.HUNGER, 20 * 30, 0);
            }
            case NORMAL -> player.getFoodData().eat(5, 0.6f);
            case FULL -> player.getFoodData().eat(20, 1.0f);
            case ALL_BUFFS -> {
                player.removeEffect(MobEffects.POISON);
                player.removeEffect(MobEffects.HUNGER);
                player.removeEffect(MobEffects.NAUSEA);
                player.removeAttached(MysteryLunch.DEADLY);
                allBuffs(player);
            }
        }
        player.sendOverlayMessage(Component.translatable("message.mysterylunch." + outcome.key()));
    }

    private static void allBuffs(ServerPlayer player) {
        buff(player, MobEffects.REGENERATION, 2);
        buff(player, MobEffects.RESISTANCE, 2);
        buff(player, MobEffects.ABSORPTION, 4);
        buff(player, MobEffects.HEALTH_BOOST, 4);
        buff(player, MobEffects.STRENGTH, 2);
        buff(player, MobEffects.SPEED, 2);
        buff(player, MobEffects.HASTE, 2);
        buff(player, MobEffects.JUMP_BOOST, 2);
        buff(player, MobEffects.FIRE_RESISTANCE, 1);
        buff(player, MobEffects.WATER_BREATHING, 1);
        buff(player, MobEffects.INVISIBILITY, 1);
        buff(player, MobEffects.NIGHT_VISION, 1);
        buff(player, MobEffects.SATURATION, 1);
        buff(player, MobEffects.LUCK, 1);
        buff(player, MobEffects.SLOW_FALLING, 1);
        buff(player, MobEffects.CONDUIT_POWER, 1);
        buff(player, MobEffects.DOLPHINS_GRACE, 1);
        buff(player, MobEffects.HERO_OF_THE_VILLAGE, 1);
        
        player.setHealth(player.getMaxHealth());
    }

    /** level 1 = I, 2 = II, etc. */
    private static void buff(ServerPlayer player, Holder<MobEffect> type, int level) {
        effect(player, type, BUFF_TICKS, level - 1);
    }

    private static void effect(ServerPlayer player, Holder<MobEffect> type, int ticks, int amplifier) {
        player.addEffect(new MobEffectInstance(type, ticks, amplifier));
    }
}
