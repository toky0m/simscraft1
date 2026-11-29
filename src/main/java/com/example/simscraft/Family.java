package com.example.simscraft;

import net.minecraft.entity.EntityType;
import net.minecraft.entity.passive.VillagerEntity;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;

import java.util.Random;

public final class Family {
    public static final String CHILD_TAG = "simscraft_child";
    private static final String[] NAMES = {
            "Саша", "Маша", "Миша", "Даша", "Ваня", "Катя", "Лёва", "Соня", "Тима", "Алиса"};
    private static final Random RANDOM = new Random();

    private Family() {}

    public static void marry(ServerPlayerEntity player, VillagerEntity villager, SimData.Relation r) {
        SimData data = Store.get(player);
        if (!data.spouse.isEmpty() || !Social.canRomance(villager) || r.child || r.romance < 60) return;
        data.spouse = villager.getUuidAsString();
        villager.setPersistent();
        Ui.say(player, "Свадьба! " + r.name + " теперь твоя семья.", Formatting.LIGHT_PURPLE);
    }

    public static void baby(ServerPlayerEntity player, VillagerEntity spouse) {
        SimData data = Store.get(player);
        if (!data.spouse.equals(spouse.getUuidAsString()) || spouse.isBaby()) return;
        long day = player.getServer().getOverworld().getTimeOfDay() / 24000L;
        long children = data.relations.values().stream().filter(r -> r.child).count();
        if (children >= 4) {
            Ui.say(player, "В семье уже четверо детей.", Formatting.GRAY);
            return;
        }
        if (day - data.lastChildDay < 2) {
            Ui.say(player, "Пока рано: подожди пару игровых дней.", Formatting.GRAY);
            return;
        }

        ServerWorld world = player.getServerWorld();
        VillagerEntity child = EntityType.VILLAGER.create(world);
        if (child == null) return;
        String name = NAMES[RANDOM.nextInt(NAMES.length)];
        child.refreshPositionAndAngles(spouse.getX(), spouse.getY(), spouse.getZ(), 0, 0);
        child.setBaby(true);
        child.setCustomName(Text.literal(name));
        child.setCustomNameVisible(true);
        child.addCommandTag(CHILD_TAG);
        child.setPersistent();
        if (!world.spawnEntity(child)) return;

        SimData.Relation r = Social.relation(data, child);
        r.name = name;
        r.child = true;
        r.friendship = 50;
        data.lastChildDay = day;
        Ui.say(player, "В семье пополнение: " + name + "!", Formatting.LIGHT_PURPLE);
    }
}
