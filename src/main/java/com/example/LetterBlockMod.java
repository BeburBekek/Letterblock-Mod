package com.example;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.level.block.Block;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Locale;
import java.util.Random;

public class LetterBlockMod implements ModInitializer {
    public static final String MOD_ID = "letterblock";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

    private static final String LETTERS = "ABCDEFGHIJKLMNOPQRSTUVWXYZ";
    private static final int CYCLE_TICKS = 60 * 20; // har 60 soniyada yangi harf
    private static final int GRACE_TICKS = 5 * 20;  // 5 soniya muhlat
    private static final Random RANDOM = new Random();

    private int tickCounter = 0;
    private char currentLetter = 0;
    private int graceRemaining = 0;
    private boolean challengeActive = false;

    @Override
    public void onInitialize() {
        LOGGER.info("LetterBlock Challenge initialized!");

        ServerTickEvents.END_SERVER_TICK.register(server -> {
            tickCounter++;

            if (tickCounter % CYCLE_TICKS == 0) {
                currentLetter = LETTERS.charAt(RANDOM.nextInt(LETTERS.length()));
                graceRemaining = GRACE_TICKS;
                challengeActive = true;

                Component msg = Component.literal("§e[LetterBlock] §fHarf: §a§l" + currentLetter + " §7(5s vaqt!)");
                for (ServerPlayer player : server.getPlayerList().getPlayers()) {
                    player.sendSystemMessage(msg);
                }
            }

            if (challengeActive && graceRemaining > 0) {
                graceRemaining--;
                if (graceRemaining == 0) {
                    challengeActive = false;
                    for (ServerPlayer player : server.getPlayerList().getPlayers()) {
                        BlockPos belowPos = player.blockPosition().below();
                        Block belowBlock = player.level().getBlockState(belowPos).getBlock();
                        String blockName = belowBlock.getName().getString().trim().toUpperCase(Locale.ROOT);

                        boolean matches = !blockName.isEmpty() && blockName.charAt(0) == currentLetter;
                        if (!matches) {
                            player.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 100, 1));
                            player.sendSystemMessage(
                                Component.literal("§c[LetterBlock] §fTagdagi blok §e" + currentLetter + " §fharfiga mos kelmadi!")
                            );
                        }
                    }
                }
            }
        });
    }
}
