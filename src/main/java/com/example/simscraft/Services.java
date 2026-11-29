package com.example.simscraft;

import net.minecraft.entity.passive.VillagerEntity;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;

import java.util.Locale;

/** Услуги, которые оказывают сотрудники зданий. */
public final class Services {
    public static final String STAFF_TAG = "simscraft_staff";

    private Services() {}

    public static String tag(Buildings.Type type) {
        return STAFF_TAG + "_" + type.name().toLowerCase(Locale.ROOT);
    }

    public static void menu(ServerPlayerEntity p, VillagerEntity staff) {
        SimData d = Store.get(p);
        if (d.jailTimer > 0) return;
        if (staff.getCommandTags().contains(tag(Buildings.Type.BANK))) {
            Ui.say(p, "Банк. Наличные: " + d.money + " §, вклад: " + d.bank + " §", Formatting.GOLD);
            p.sendMessage(Text.empty()
                    .append(Ui.button("Положить 50", "/sims service deposit"))
                    .append(Ui.button("Снять 50", "/sims service withdraw")), false);
        } else if (staff.getCommandTags().contains(tag(Buildings.Type.HOSPITAL))) {
            Ui.say(p, "Больница", Formatting.GOLD);
            p.sendMessage(Ui.button("Лечение — 30 §", "/sims service heal"), false);
        } else if (staff.getCommandTags().contains(tag(Buildings.Type.SCHOOL))) {
            Ui.say(p, "Школа: один урок в день, 25 §", Formatting.GOLD);
            for (Skill s : Skill.values()) {
                p.sendMessage(Ui.button(s.title,
                        "/sims service " + s.name().toLowerCase(Locale.ROOT)), false);
            }
        } else if (staff.getCommandTags().contains(tag(Buildings.Type.SHOP))) {
            Commands.shop(p);
        } else if (staff.getCommandTags().contains(tag(Buildings.Type.POLICE))) {
            Ui.say(p, "Полицейский участок. Розыск: " + d.wanted, Formatting.BLUE);
            p.sendMessage(Ui.button("Оплатить штраф", "/sims surrender"), false);
        }
    }

    private static boolean near(ServerPlayerEntity p, Buildings.Type type) {
        boolean found = !p.getServerWorld().getEntitiesByClass(VillagerEntity.class,
                p.getBoundingBox().expand(6), v -> v.getCommandTags().contains(tag(type))).isEmpty();
        if (!found) Ui.say(p, "Подойди к сотруднику.", Formatting.GRAY);
        return found;
    }

    public static void act(ServerPlayerEntity p, String action) {
        SimData d = Store.get(p);
        if (d.jailTimer > 0) return;
        switch (action) {
            case "deposit", "withdraw" -> {
                if (!near(p, Buildings.Type.BANK)) return;
                boolean in = action.equals("deposit");
                int sum = Math.min(50, in ? d.money : d.bank);
                d.money += in ? -sum : sum;
                d.bank += in ? sum : -sum;
                Ui.say(p, "Наличные: " + d.money + " §, вклад: " + d.bank + " §", Formatting.GREEN);
            }
            case "heal" -> {
                if (!near(p, Buildings.Type.HOSPITAL)) return;
                if (d.money < 30) {
                    Ui.say(p, "Не хватает денег.", Formatting.RED);
                    return;
                }
                d.money -= 30;
                p.setHealth(p.getMaxHealth());
                p.clearStatusEffects();
                Ui.say(p, "Ты здоров(а)!", Formatting.GREEN);
            }
            default -> lesson(p, d, action);
        }
    }

    private static void lesson(ServerPlayerEntity p, SimData d, String action) {
        for (Skill s : Skill.values()) {
            if (!s.name().equalsIgnoreCase(action)) continue;
            if (!near(p, Buildings.Type.SCHOOL)) return;
            long day = p.getServer().getOverworld().getTimeOfDay() / 24000L;
            if (d.lastLessonDay == day) {
                Ui.say(p, "Сегодня урок уже был.", Formatting.GRAY);
            } else if (d.money < 25) {
                Ui.say(p, "Не хватает денег.", Formatting.RED);
            } else {
                d.money -= 25;
                d.lastLessonDay = day;
                d.skillXp.merge(s.name(), 15, Integer::sum);
                Ui.say(p, "Урок пройден: " + s.title + ", уровень " + d.level(s), Formatting.GREEN);
            }
            return;
        }
    }

    /** Проценты по вкладу раз в игровой день. */
    public static void interest(ServerPlayerEntity p, SimData d) {
        long day = p.getServer().getOverworld().getTimeOfDay() / 24000L;
        if (d.lastInterestDay >= 0 && day > d.lastInterestDay) {
            d.bank += Math.min(100, d.bank * 2 / 100);
        }
        d.lastInterestDay = day;
    }
}
