package com.example.simscraft;

import net.minecraft.entity.Entity;
import net.minecraft.entity.passive.VillagerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.registry.tag.ItemTags;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.MutableText;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Hand;

import java.util.HashMap;
import java.util.Map;
import java.util.Random;
import java.util.UUID;

public final class Social {
    private static final Random RANDOM = new Random();
    private static final Map<String, Long> COOLDOWNS = new HashMap<>();

    private Social() {}

    public static void reset() {
        COOLDOWNS.clear();
    }

    public static void menu(ServerPlayerEntity player, VillagerEntity villager) {
        SimData.Relation relation = relation(Store.get(player), villager);
        String base = "/sims social " + villager.getUuidAsString() + " ";

        Ui.say(player, "— " + relation.name + ": дружба " + relation.friendship
                + (canRomance(villager) ? ", романтика " + relation.romance : "")
                + " (" + status(relation) + ")", Formatting.YELLOW);

        MutableText buttons = Text.empty()
                .append(Ui.button("Поболтать", base + "talk"))
                .append(Ui.button("Пошутить", base + "joke"))
                .append(Ui.button("Комплимент", base + "compliment"))
                .append(Ui.button("Подарок", base + "gift"))
                .append(Ui.button("Нагрубить", base + "insult"));
        SimData data = Store.get(player);
        if (relation.child) {
            buttons.append(Ui.button("Поиграть", base + "play"));
        } else if (data.spouse.equals(villager.getUuidAsString())) {
            buttons.append(Ui.button("Завести ребёнка", base + "baby"));
        } else if (canRomance(villager)) {
            if (relation.friendship >= 40) buttons.append(Ui.button("Флирт", base + "flirt"));
            if (relation.romance >= 60 && data.spouse.isEmpty()) {
                buttons.append(Ui.button("Сделать предложение", base + "marry"));
            }
        }
        player.sendMessage(buttons, false);
    }

    /** Романтика только со взрослыми, и никогда с теми, кто родился ребёнком игрока. */
    public static boolean canRomance(VillagerEntity villager) {
        return !villager.isBaby()
                && !villager.getCommandTags().contains(Family.CHILD_TAG)
                && !villager.getCommandTags().contains(Services.STAFF_TAG);
    }

    static SimData.Relation relation(SimData data, VillagerEntity villager) {
        return data.relations.computeIfAbsent(villager.getUuidAsString(), id -> {
            SimData.Relation r = new SimData.Relation();
            r.name = villager.getName().getString() + " #" + id.substring(0, 4);
            return r;
        });
    }

    public static String status(SimData.Relation r) {
        if (r.romance >= 60) return "пара";
        if (r.friendship >= 70) return "лучшие друзья";
        if (r.friendship >= 30) return "друзья";
        if (r.friendship <= -30) return "враги";
        return "знакомые";
    }

    public static void act(ServerPlayerEntity player, String id, String action) {
        Entity entity;
        try {
            entity = player.getServerWorld().getEntity(UUID.fromString(id));
        } catch (IllegalArgumentException e) {
            return;
        }
        if (!(entity instanceof VillagerEntity villager) || !villager.isAlive()
                || player.squaredDistanceTo(villager) > 36) {
            Ui.say(player, "Подойди поближе к жителю.", Formatting.GRAY);
            return;
        }

        SimData data = Store.get(player);
        if (data.jailTimer > 0) return;
        SimData.Relation r = relation(data, villager);

        if (action.equals("marry")) {
            Family.marry(player, villager, r);
            return;
        }
        if (action.equals("baby")) {
            Family.baby(player, villager);
            return;
        }

        String key = player.getUuidAsString() + id;
        long now = player.getServer().getTicks();
        if (now < COOLDOWNS.getOrDefault(key, 0L)) {
            Ui.say(player, "Дай жителю немного отдохнуть от разговора.", Formatting.GRAY);
            return;
        }

        int charisma = data.level(Skill.CHARISMA);
        boolean success = RANDOM.nextInt(100) < 70 + charisma * 3;
        int change;
        switch (action) {
            case "talk" -> change = success ? 5 : -2;
            case "joke" -> change = success ? 8 : -5;
            case "compliment" -> change = success ? 7 : -3;
            case "insult" -> change = -15;
            case "gift" -> {
                ItemStack stack = player.getStackInHand(Hand.MAIN_HAND);
                if (!stack.isOf(Items.EMERALD) && !stack.isOf(Items.CAKE)
                        && !stack.isIn(ItemTags.SMALL_FLOWERS)) {
                    Ui.say(player, "Возьми в руку цветок, торт или изумруд.", Formatting.GRAY);
                    return;
                }
                stack.decrement(1);
                success = true;
                change = 15;
            }
            case "flirt" -> {
                if (!canRomance(villager) || r.friendship < 40) return;
                change = success ? 3 : -5;
                r.romance = clamp(r.romance + (success ? 10 : -5));
            }
            case "play" -> {
                if (!r.child) return;
                success = true;
                change = 10;
                data.fun = Math.min(100, data.fun + 20);
            }
            default -> {
                return;
            }
        }

        COOLDOWNS.put(key, now + 20L * 20);
        r.friendship = clamp(r.friendship + change);

        if (change > 0) {
            data.social = Math.min(100, data.social + 20);
            data.fun = Math.min(100, data.fun + (action.equals("joke") ? 15 : 5));
            Career.progress(player, Skill.CHARISMA);
            Ui.say(player, r.name + " доволен(а). Дружба: " + r.friendship, Formatting.GREEN);
        } else {
            Ui.say(player, r.name + " обиделся(ась). Дружба: " + r.friendship, Formatting.RED);
        }
    }

    private static int clamp(int value) {
        return Math.max(-100, Math.min(100, value));
    }
}
