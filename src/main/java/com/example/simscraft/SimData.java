package com.example.simscraft;

import java.util.HashMap;
import java.util.Map;

/** Всё, что мод помнит об одном игроке. Сохраняется в JSON внутри папки мира. */
public class SimData {
    // Потребности: 100 = всё отлично, 0 = критично
    public double energy = 100, hygiene = 100, fun = 100, social = 100, bladder = 100;

    public Map<String, Integer> skillXp = new HashMap<>();
    public int money = 100;

    public String job = "";
    public int jobRank = 1;
    public int workDone = 0;
    public long lastPayDay = -1;

    public Map<String, Relation> relations = new HashMap<>();

    public int wanted = 0;
    public int wantedTimer = 0;  // секунд до снятия одной звезды
    public int jailTimer = 0;    // секунд до освобождения
    public String jailWorld = "";
    public double jailX, jailY, jailZ;

    public boolean hud = true;

    public int bank = 0;
    public long lastInterestDay = -1;
    public long lastLessonDay = -1;

    public String spouse = "";           // id жителя-супруга
    public long lastChildDay = -10;

    public static class Relation {
        public String name = "";
        public int friendship = 0;
        public int romance = 0;
        public boolean child = false;    // ребёнок этого игрока
    }

    public int level(Skill skill) {
        // 1 уровень за 20 очков, 2-й ещё за 40 и так далее, максимум 10
        int xp = skillXp.getOrDefault(skill.name(), 0);
        int level = 0;
        while (level < 10 && xp >= 10 * (level + 1) * (level + 2)) level++;
        return level;
    }
}
