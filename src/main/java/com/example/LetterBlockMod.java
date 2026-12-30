package com.example;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Random;

public class LetterBlockMod implements ModInitializer {
    public static final String MOD_ID = "letterblock";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

    private static final String LETTERS = "ABCDEFGHIJKLMNOPQRSTUVWXYZ";
    private static final int CYCLE_TICKS = 60 * 20;      // har 60 soniyada yangi harf
    private static final int GRACE_TICKS = 5 * 20;       // 5 soniya muhlat
    private static final int RESTORE_DELAY_TICKS = 7 * 20; // 7 soniyadan keyin qaytarish
    private static final int RESTORE_PER_TICK = 2500;    // lag bo'lmasligi uchun bo'lib qaytarish
    private static final Random RANDOM = new Random();

    private record SavedBlock(BlockPos pos, BlockState state) {}

    private static final class PendingRestore {
        final ServerLevel level;
        int delayTicks;
        final Deque<SavedBlock> blocks;

        PendingRestore(ServerLevel level, int delayTicks, Deque<SavedBlock> blocks) {
            this.level = level;
            this.delayTicks = delayTicks;
            this.blocks = blocks;
        }
    }

    private final List<PendingRestore> pendingRestores = new ArrayList<>();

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
                        applyChunkErase(player, currentLetter);
                    }
                }
            }

            tickRestores();
        });
    }

    private void applyChunkErase(ServerPlayer player, char letter) {
        ServerLevel level = player.level();
        ChunkPos center = player.chunkPosition();

        int minY = Math.max(level.getMinY(), player.getBlockY() - 16);
        int maxY = Math.min(level.getMaxY() - 1, player.getBlockY() + 16);

        Deque<SavedBlock> saved = new ArrayDeque<>();
        int removedCount = 0;

        for (int cx = center.x - 1; cx <= center.x + 1; cx++) {
            for (int cz = center.z - 1; cz <= center.z + 1; cz++) {
                int startX = cx << 4;
                int startZ = cz << 4;

                for (int x = startX; x < startX + 16; x++) {
                    for (int z = startZ; z < startZ + 16; z++) {
                        for (int y = minY; y <= maxY; y++) {
                            BlockPos pos = new BlockPos(x, y, z);
                            BlockState state = level.getBlockState(pos);
                            if (state.isAir()) continue;

                            if (!matchesLetter(state, letter)) {
                                saved.add(new SavedBlock(pos.immutable(), state));
                                level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
                                removedCount++;
                            }
                        }
                    }
                }
            }
        }

        if (!saved.isEmpty()) {
            pendingRestores.add(new PendingRestore(level, RESTORE_DELAY_TICKS, saved));
        }

        if (removedCount > 0) {
            player.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 100, 1));
            player.sendSystemMessage(Component.literal(
                    "§c[LetterBlock] §e" + letter + " §fharfiga mos kelmaydigan §e" + removedCount +
                            " §fta blok 7s ga yo'qoldi!"
            ));
        }
    }

    private boolean matchesLetter(BlockState state, char letter) {
        char target = Character.toUpperCase(letter);

        // Inglizcha ko'rinadigan nom (masalan: Netherrack)
        String displayName = state.getBlock().getName().getString().trim().toUpperCase(Locale.ROOT);
        if (!displayName.isEmpty() && displayName.charAt(0) == target) {
            return true;
        }

        // Registry path (masalan: netherrack, nether_bricks)
        ResourceLocation key = BuiltInRegistries.BLOCK.getKey(state.getBlock());
        if (key != null) {
            String path = key.getPath().toUpperCase(Locale.ROOT);
            return !path.isEmpty() && path.charAt(0) == target;
        }
        return false;
    }

    private void tickRestores() {
        Iterator<PendingRestore> it = pendingRestores.iterator();
        while (it.hasNext()) {
            PendingRestore restore = it.next();
            if (restore.delayTicks > 0) {
                restore.delayTicks--;
                continue;
            }

            int budget = RESTORE_PER_TICK;
            while (budget > 0 && !restore.blocks.isEmpty()) {
                SavedBlock entry = restore.blocks.pollFirst();
                if (entry != null) {
                    restore.level.setBlock(entry.pos(), entry.state(), Block.UPDATE_CLIENTS);
                    budget--;
                }
            }

            if (restore.blocks.isEmpty()) {
                it.remove();
            }
        }
    }
}
