package com.example.simscraft;

import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.passive.IronGolemEntity;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;

/** Розыск от 1 до 5 звёзд. Полицейские — это железные големы, которых ведёт мод. */
public final class Police {
    public static final String TAG = "simscraft_police";
    private static final int STAR_SECONDS = 90;
    private static final Random RANDOM = new Random();

    // игрок -> его преследователи
    private static final Map<UUID, List<IronGolemEntity>> SQUADS = new HashMap<>();
    private static final Set<UUID> ACTIVE = new HashSet<>();
    private static final List<Entity> LEFTOVERS = new ArrayList<>();

    private Police() {}

    public static void reset() {
        SQUADS.clear();
        ACTIVE.clear();
        LEFTOVERS.clear();
    }

    /** Полицейские, оставшиеся в мире с прошлого запуска, удаляются. */
    public static void onLoad(Entity entity) {
        if (entity.getCommandTags().contains(TAG) && !ACTIVE.contains(entity.getUuid())) {
            LEFTOVERS.add(entity);
        }
    }

    public static void cleanLeftovers() {
        LEFTOVERS.forEach(Entity::discard);
        LEFTOVERS.clear();
    }

    public static void crime(ServerPlayerEntity player, int stars, String reason) {
        if (player.isCreative() || player.isSpectator()) return;
        SimData data = Store.get(player);
        if (data.jailTimer > 0) return;
        data.wanted = Math.min(5, data.wanted + stars);
        data.wantedTimer = STAR_SECONDS;
        Ui.say(player, "Преступление: " + reason + ". Розыск " + "★".repeat(data.wanted), Formatting.RED);
    }

    /** Вызывается раз в секунду. */
    public static void tick(ServerPlayerEntity player, SimData data) {
        if (data.jailTimer > 0) {
            holdInJail(player, data);
            return;
        }
        if (data.wanted <= 0 || player.isCreative() || player.isSpectator() || !player.isAlive()) {
            dismiss(player.getUuid());
            return;
        }

        ServerWorld world = player.getServerWorld();
        List<IronGolemEntity> squad = SQUADS.computeIfAbsent(player.getUuid(), id -> new ArrayList<>());
        squad.removeIf(g -> {
            boolean gone = !g.isAlive() || g.getWorld() != world || g.squaredDistanceTo(player) > 64 * 64;
            if (gone) {
                ACTIVE.remove(g.getUuid());
                if (g.isAlive()) g.discard();
            }
            return gone;
        });

        // Больше трёх одновременно не вызываем; новый наряд раз в несколько секунд
        if (squad.size() < Math.min(3, data.wanted) && RANDOM.nextInt(8) == 0) {
            spawn(world, player, squad);
        }

        boolean chased = false;
        for (IronGolemEntity officer : squad) {
            officer.getNavigation().startMovingTo(player, 1.0 + data.wanted * 0.08);
            if (officer.squaredDistanceTo(player) < 6 && officer.canSee(player)) {
                arrest(player, data);
                return;
            }
            if (officer.squaredDistanceTo(player) < 24 * 24 && officer.canSee(player)) chased = true;
        }

        // Если спрятаться от полиции, звёзды постепенно пропадают
        if (chased) {
            data.wantedTimer = STAR_SECONDS;
        } else if (--data.wantedTimer <= 0) {
            data.wanted--;
            data.wantedTimer = STAR_SECONDS;
            Ui.say(player, data.wanted == 0 ? "Розыск снят." : "Розыск ослабевает.", Formatting.GREEN);
        }
    }

    private static void spawn(ServerWorld world, ServerPlayerEntity player, List<IronGolemEntity> squad) {
        for (int attempt = 0; attempt < 20; attempt++) {
            double angle = RANDOM.nextDouble() * Math.PI * 2;
            int distance = 10 + RANDOM.nextInt(8);
            BlockPos start = player.getBlockPos().add(
                    (int) (Math.cos(angle) * distance), 0, (int) (Math.sin(angle) * distance));
            for (int dy = -5; dy <= 5; dy++) {
                BlockPos pos = start.up(dy);
                if (!world.getBlockState(pos.down()).isSolidBlock(world, pos.down())
                        || !world.isAir(pos) || !world.isAir(pos.up()) || !world.isAir(pos.up(2))) continue;

                IronGolemEntity officer = EntityType.IRON_GOLEM.create(world);
                if (officer == null) return;
                officer.refreshPositionAndAngles(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, 0, 0);
                officer.addCommandTag(TAG);
                officer.setCustomName(Text.literal("Полиция").formatted(Formatting.BLUE));
                officer.setCustomNameVisible(true);
                officer.setPersistent();
                ACTIVE.add(officer.getUuid());
                if (world.spawnEntity(officer)) squad.add(officer);
                return;
            }
        }
    }

    private static void arrest(ServerPlayerEntity player, SimData data) {
        int fine = data.wanted * 50;
        int paid = Math.min(fine, data.money);
        data.money -= paid;
        // Нечем платить — сидеть дольше
        data.jailTimer = data.wanted * 20 + (fine - paid) / 5;
        data.wanted = 0;
        // Общая тюрьма, если она задана, важнее места ареста
        SimData common = Store.jail();
        if (common.jailWorld.isEmpty()) {
            setPlace(player, data);
        } else {
            data.jailWorld = common.jailWorld;
            data.jailX = common.jailX;
            data.jailY = common.jailY;
            data.jailZ = common.jailZ;
        }
        dismiss(player.getUuid());
        Ui.say(player, "Ты арестован(а)! Штраф: " + paid + " §, срок: " + data.jailTimer + " с", Formatting.RED);
    }

    public static void setPlace(ServerPlayerEntity player, SimData data) {
        data.jailWorld = player.getWorld().getRegistryKey().getValue().toString();
        data.jailX = player.getX();
        data.jailY = player.getY();
        data.jailZ = player.getZ();
    }

    private static void holdInJail(ServerPlayerEntity player, SimData data) {
        MinecraftServer server = player.getServer();
        RegistryKey<World> key = RegistryKey.of(RegistryKeys.WORLD, Identifier.of(data.jailWorld));
        ServerWorld jail = server.getWorld(key);
        if (jail != null && (player.getServerWorld() != jail
                || player.squaredDistanceTo(data.jailX, data.jailY, data.jailZ) > 9)) {
            player.teleport(jail, data.jailX, data.jailY, data.jailZ, player.getYaw(), player.getPitch());
        }
        if (--data.jailTimer <= 0) {
            data.jailTimer = 0;
            data.jailWorld = "";
            Ui.say(player, "Ты свободен(а). Больше не нарушай!", Formatting.GREEN);
        }
    }

    public static void dismiss(UUID playerId) {
        List<IronGolemEntity> squad = SQUADS.remove(playerId);
        if (squad == null) return;
        for (IronGolemEntity officer : squad) {
            ACTIVE.remove(officer.getUuid());
            officer.discard();
        }
    }
}
