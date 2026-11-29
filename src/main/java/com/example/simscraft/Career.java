package com.example.simscraft;

import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Formatting;

public enum Career {
    MINER("Шахтёр", Skill.MINING, 30, "добыть 30 блоков киркой"),
    LUMBERJACK("Лесоруб", Skill.WOODCUTTING, 20, "срубить 20 брёвен"),
    FARMER("Фермер", Skill.GARDENING, 20, "собрать 20 спелых культур"),
    GUARD("Охранник", Skill.COMBAT, 8, "победить 8 монстров"),
    DIPLOMAT("Дипломат", Skill.CHARISMA, 8, "8 раз удачно пообщаться с жителями");

    public final String title;
    public final Skill skill;
    public final int quota;
    public final String task;

    Career(String title, Skill skill, int quota, String task) {
        this.title = title;
        this.skill = skill;
        this.quota = quota;
        this.task = task;
    }

    public static Career find(String id) {
        for (Career c : values()) {
            if (c.name().equalsIgnoreCase(id)) return c;
        }
        return null;
    }

    public int salary(int rank) {
        return 50 + 40 * (rank - 1);
    }

    /** Начисляет опыт навыка и засчитывает рабочую норму. */
    public static void progress(ServerPlayerEntity player, Skill skill) {
        SimData data = Store.get(player);
        int before = data.level(skill);
        data.skillXp.merge(skill.name(), 1, Integer::sum);
        if (data.level(skill) > before) {
            Ui.say(player, "Навык «" + skill.title + "» повышен до " + data.level(skill) + "!", Formatting.GREEN);
        }

        Career job = find(data.job);
        long day = player.getServer().getOverworld().getTimeOfDay() / 24000L;
        if (job == null || job.skill != skill || data.lastPayDay == day) return;

        data.workDone++;
        if (data.workDone < job.quota) return;

        int pay = job.salary(data.jobRank);
        data.money += pay;
        data.workDone = 0;
        data.lastPayDay = day;
        Ui.say(player, "Смена отработана! Зарплата: " + pay + " §", Formatting.GOLD);

        // Повышение: нужен уровень навыка не меньше следующего ранга x2
        if (data.jobRank < 5 && data.level(skill) >= data.jobRank * 2) {
            data.jobRank++;
            Ui.say(player, "Повышение! Теперь твой ранг: " + data.jobRank, Formatting.GOLD);
        }
    }
}
