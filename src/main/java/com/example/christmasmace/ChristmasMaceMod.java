package com.example.christmasmace;

import com.mojang.authlib.GameProfile;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents;
import net.minecraft.entity.LivingEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemGroups;
import net.minecraft.item.ItemStack;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.server.BannedPlayerEntry;
import net.minecraft.server.BannedPlayerList;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Identifier;
import net.minecraft.util.Rarity;

public class ChristmasMaceMod implements ModInitializer {
    public static final String MOD_ID = "christmas_mace";

    /** Защищать ли операторов и хозяина мира от бана? Поставь false, чтобы булава банила и их. */
    private static final boolean PROTECT_OPERATORS = true;

    public static final Item CHRISTMAS_MACE = Registry.register(
            Registries.ITEM,
            Identifier.of(MOD_ID, "christmas_mace"),
            new Item(new Item.Settings().maxCount(1).rarity(Rarity.EPIC).fireproof()) {
                @Override
                public boolean hasGlint(ItemStack stack) {
                    return true;
                }
            }
    );

    @Override
    public void onInitialize() {
        ItemGroupEvents.modifyEntriesEvent(ItemGroups.COMBAT).register(entries -> entries.add(CHRISTMAS_MACE));

        AttackEntityCallback.EVENT.register((player, world, hand, entity, hitResult) -> {
            if (world.isClient() || player.isSpectator()) return ActionResult.PASS;
            if (!player.getStackInHand(hand).isOf(CHRISTMAS_MACE)) return ActionResult.PASS;
            if (!(entity instanceof LivingEntity target)) return ActionResult.PASS;
            if (!(player instanceof ServerPlayerEntity attacker)) return ActionResult.PASS;

            MinecraftServer server = attacker.getServer();
            if (server == null) return ActionResult.PASS;

            // Пользоваться булавой могут операторы и хозяин мира (в одиночной игре и на LAN),
            // чтобы на серверах её не использовали друг на друге все подряд.
            GameProfile attackerProfile = attacker.getGameProfile();
            boolean allowed = server.getPlayerManager().isOperator(attackerProfile) || server.isHost(attackerProfile);
            if (!allowed) return ActionResult.PASS;

            ServerWorld serverWorld = (ServerWorld) world;
            serverWorld.spawnParticles(ParticleTypes.SNOWFLAKE,
                    target.getX(), target.getY() + 1.0, target.getZ(), 40, 0.4, 0.6, 0.4, 0.05);
            serverWorld.playSound(null, target.getBlockPos(),
                    SoundEvents.ENTITY_FIREWORK_ROCKET_BLAST, SoundCategory.PLAYERS, 1.0f, 1.0f);

            if (target instanceof ServerPlayerEntity victim) {
                GameProfile profile = victim.getGameProfile();
                if (victim == attacker) return ActionResult.PASS;
                if (PROTECT_OPERATORS && (server.getPlayerManager().isOperator(profile) || server.isHost(profile))) {
                    return ActionResult.PASS;
                }

                BannedPlayerList banList = server.getPlayerManager().getUserBanList();
                if (!banList.contains(profile)) {
                    banList.add(new BannedPlayerEntry(profile, null, attacker.getName().getString(), null,
                            "Получил рождественской булавой"));
                }
                victim.networkHandler.disconnect(Text.literal("Тебя забанила рождественская булава!"));
            } else {
                target.damage(serverWorld.getDamageSources().genericKill(), Float.MAX_VALUE);
            }
            return ActionResult.SUCCESS;
        });
    }
}
