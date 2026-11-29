package com.example.simscraft;

import net.minecraft.entity.effect.StatusEffect;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Formatting;

public final class Needs {
    private Needs() {}

    private static double clamp(double value) {
        return Math.max(0, Math.min(100, value));
    }

    /** Вызывается раз в секунду. */
    public static void tick(ServerPlayerEntity player, SimData data) {
        if (player.isSleeping()) {
            data.energy = clamp(data.energy + 20);
        } else {
            data.energy = clamp(data.energy - 0.08);
            data.fun = clamp(data.fun - 0.08);
            data.social = clamp(data.social - 0.06);
            data.bladder = clamp(data.bladder - 0.10);
            data.hygiene = clamp(data.hygiene - (player.isSprinting() ? 0.20 : 0.06));
        }
        if (player.isTouchingWater()) data.hygiene = clamp(data.hygiene + 5);

        if (data.bladder <= 0) {
            data.bladder = 100;
            data.hygiene = 0;
            Ui.say(player, "Ой... Ты не успел(а) в туалет. Нужно помыться!", Formatting.YELLOW);
        }

        if (data.energy < 15) effect(player, StatusEffects.SLOWNESS);
        if (data.hygiene < 15) effect(player, StatusEffects.HUNGER);
        if (data.fun < 15) effect(player, StatusEffects.MINING_FATIGUE);
        if (data.social < 15) effect(player, StatusEffects.WEAKNESS);

        // Хорошее настроение: все потребности выше 70
        if (data.energy > 70 && data.hygiene > 70 && data.fun > 70
                && data.social > 70 && data.bladder > 70) {
            effect(player, StatusEffects.HASTE);
        }
    }

    private static void effect(ServerPlayerEntity player, RegistryEntry<StatusEffect> type) {
        player.addStatusEffect(new StatusEffectInstance(type, 60, 0, true, false, true));
    }
}
