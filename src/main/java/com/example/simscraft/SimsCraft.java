package com.example.simscraft;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.CropBlock;
import net.minecraft.entity.mob.Monster;
import net.minecraft.entity.passive.VillagerEntity;
import net.minecraft.registry.tag.BlockTags;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Formatting;
import net.minecraft.util.Hand;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

public class SimsCraft implements ModInitializer {
    public static final Logger LOGGER = LoggerFactory.getLogger("simscraft");

    private static final Map<UUID, Long> LAST_TALK = new HashMap<>();
    private static final Map<UUID, Long> LAST_FUN = new HashMap<>();
    private static final Map<UUID, Long> LAST_HIT = new HashMap<>();
    @Override
    public void onInitialize() {
        ServerLifecycleEvents.SERVER_STARTING.register(server -> {
            Store.load(server);
            Police.reset();
            Social.reset();
            LAST_TALK.clear();
            LAST_FUN.clear();
            LAST_HIT.clear();
        });
        ServerLifecycleEvents.SERVER_STOPPING.register(Store::save);

        CommandRegistrationCallback.EVENT.register(
                (dispatcher, registryAccess, environment) -> Commands.register(dispatcher));

        ServerTickEvents.END_SERVER_TICK.register(server -> {
            Police.cleanLeftovers();
            // Автосохранение раз в минуту
            if (server.getTicks() % 1200 == 0) Store.save(server);
            if (server.getTicks() % 20 != 0) return;
            for (ServerPlayerEntity player : server.getPlayerManager().getPlayerList()) {
                if (!player.isAlive()) continue;
                SimData data = Store.get(player);
                if (!player.isCreative() && !player.isSpectator()) Needs.tick(player, data);
                Services.interest(player, data);
                Police.tick(player, data);
                if (data.hud) Ui.hud(player, data);
            }
        });

        ServerEntityEvents.ENTITY_LOAD.register((entity, world) -> Police.onLoad(entity));
        ServerPlayConnectionEvents.DISCONNECT.register(
                (handler, server) -> Police.dismiss(handler.player.getUuid()));

        // Общение: присесть + правая кнопка по жителю
        UseEntityCallback.EVENT.register((player, world, hand, entity, hit) -> {
            if (!(player instanceof ServerPlayerEntity sim) || !(entity instanceof VillagerEntity villager)
                    || sim.isSpectator()) {
                return ActionResult.PASS;
            }
            // Сотрудники зданий открывают меню услуг по обычному нажатию
            boolean staff = villager.getCommandTags().contains(Services.STAFF_TAG);
            if (!staff && !sim.isSneaking()) return ActionResult.PASS;
            long now = sim.getServer().getTicks();
            if (hand == Hand.MAIN_HAND && now - LAST_TALK.getOrDefault(sim.getUuid(), -100L) > 5) {
                LAST_TALK.put(sim.getUuid(), now);
                if (staff) Services.menu(sim, villager);
                else Social.menu(sim, villager);
            }
            return ActionResult.SUCCESS;
        });

        // Преступления: нападение на жителя или полицейского
        AttackEntityCallback.EVENT.register((player, world, hand, entity, hit) -> {
            if (player instanceof ServerPlayerEntity sim && !sim.isSpectator()) {
                boolean villager = entity instanceof VillagerEntity;
                boolean police = entity.getCommandTags().contains(Police.TAG);
                long now = sim.getServer().getTicks();
                if ((villager || police) && now - LAST_HIT.getOrDefault(sim.getUuid(), -1000L) > 40) {
                    LAST_HIT.put(sim.getUuid(), now);
                    Police.crime(sim, 1, villager ? "нападение на жителя" : "нападение на полицию");
                }
            }
            return ActionResult.PASS;
        });

        ServerLivingEntityEvents.AFTER_DEATH.register((entity, source) -> {
            if (entity instanceof ServerPlayerEntity dead) {
                SimData data = Store.get(dead);
                data.wanted = 0;
                data.energy = data.hygiene = data.fun = data.social = data.bladder = 70;
                Police.dismiss(dead.getUuid());
                return;
            }
            if (entity instanceof VillagerEntity) {
                String id = entity.getUuidAsString();
                for (ServerPlayerEntity p : entity.getServer().getPlayerManager().getPlayerList()) {
                    SimData d = Store.get(p);
                    d.relations.remove(id);
                    if (d.spouse.equals(id)) d.spouse = "";
                }
            }
            if (source.getAttacker() instanceof ServerPlayerEntity killer) {
                if (entity instanceof VillagerEntity) Police.crime(killer, 3, "убийство жителя");
                if (entity instanceof Monster) Career.progress(killer, Skill.COMBAT);
            }
        });

        // Туалет и развлечения
        UseBlockCallback.EVENT.register((player, world, hand, hit) -> {
            if (!(player instanceof ServerPlayerEntity sim) || hand != Hand.MAIN_HAND || sim.isSpectator()) {
                return ActionResult.PASS;
            }
            SimData data = Store.get(sim);
            BlockState state = world.getBlockState(hit.getBlockPos());
            boolean cauldron = state.isOf(Blocks.CAULDRON) || state.isOf(Blocks.WATER_CAULDRON);
            if (cauldron && sim.isSneaking() && sim.getMainHandStack().isEmpty()) {
                data.bladder = 100;
                Ui.say(sim, "Стало легче.", Formatting.GREEN);
                return ActionResult.SUCCESS;
            }
            if (state.isOf(Blocks.JUKEBOX) || state.isOf(Blocks.NOTE_BLOCK)) {
                long now = sim.getServer().getTicks();
                if (now - LAST_FUN.getOrDefault(sim.getUuid(), -1000L) > 200) {
                    LAST_FUN.put(sim.getUuid(), now);
                    data.fun = Math.min(100, data.fun + 25);
                    Ui.say(sim, "Музыка поднимает настроение!", Formatting.GREEN);
                }
            }
            return ActionResult.PASS;
        });

        // Под арестом ломать блоки нельзя
        PlayerBlockBreakEvents.BEFORE.register((world, player, pos, state, blockEntity) ->
                !(player instanceof ServerPlayerEntity sim) || Store.get(sim).jailTimer == 0);

        // Навыки за добычу
        PlayerBlockBreakEvents.AFTER.register((world, player, pos, state, blockEntity) -> {
            if (!(player instanceof ServerPlayerEntity sim) || sim.isCreative()) return;
            if (state.isOf(Blocks.BELL)) Police.crime(sim, 1, "порча колокола");
            if (state.isIn(BlockTags.LOGS)) {
                Career.progress(sim, Skill.WOODCUTTING);
            } else if (state.getBlock() instanceof CropBlock crop) {
                if (crop.isMature(state)) Career.progress(sim, Skill.GARDENING);
            } else if (state.isIn(BlockTags.PICKAXE_MINEABLE)) {
                Career.progress(sim, Skill.MINING);
            }
        });
    }
}
