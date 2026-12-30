package com.example;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.block.Block;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.util.math.BlockPos;

import java.util.Locale;
import java.util.Random;

public class LetterBlockMod implements ModInitializer {
    private static final String LETTERS = "ABCDEFGHIJKLMNOPQRSTUVWXYZ";
    private static final int CYCLE_TICKS = 60 * 20;
    private static final int GRACE_TICKS = 5 * 20;
    private static final Random RANDOM = new Random();

    private int tickCounter = 0;
    private char currentLetter = 0;
    private int graceRemaining = 0;
    private boolean challengeActive = false;

    @Override
    public void onInitialize() {
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            tickCounter++;

            if (tickCounter % CYCLE_TICKS == 0) {
                currentLetter = LETTERS.charAt(RANDOM.nextInt(LETTERS.length()));
                graceRemaining = GRACE_TICKS;
                challengeActive = true;

                Text msg = Text.literal("§e[LetterBlock] §fHarf: §a§l" + currentLetter + " §7(5s vaqt!)");
                for (ServerPlayerEntity player : server.getPlayerManager().getPlayerList()) {
                    player.sendMessage(msg, false);
                }
            }

            if (challengeActive && graceRemaining > 0) {
                graceRemaining--;
                if (graceRemaining == 0) {
                    challengeActive = false;
                    for (ServerPlayerEntity player : server.getPlayerManager().getPlayerList()) {
                        BlockPos belowPos = player.getBlockPos().down();
                        Block belowBlock = player.getEntityWorld().getBlockState(belowPos).getBlock();
                        String blockName = belowBlock.getName().getString().trim().toUpperCase(Locale.ROOT);

                        boolean matches = !blockName.isEmpty() && blockName.charAt(0) == currentLetter;
                        if (!matches) {
                            player.addStatusEffect(new StatusEffectInstance(StatusEffects.SLOWNESS, 100, 1));
                            player.sendMessage(
                                Text.literal("§c[LetterBlock] §fTagdagi blok §e" + currentLetter + " §fharfiga mos kelmadi!"),
                                false
                            );
                        }
                    }
                }
            }
        });
    }
}
