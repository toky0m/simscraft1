package com.example.simscraft;

import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.ClickEvent;
import net.minecraft.text.MutableText;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;

public final class Ui {
    private Ui() {}

    public static void say(ServerPlayerEntity player, String message, Formatting color) {
        player.sendMessage(Text.literal(message).formatted(color), false);
    }

    /** Кнопка в чате: при нажатии выполняет команду. */
    public static MutableText button(String label, String command) {
        return Text.literal("[" + label + "] ").styled(style -> style
                .withColor(Formatting.AQUA)
                .withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, command)));
    }

    public static void hud(ServerPlayerEntity player, SimData data) {
        StringBuilder line = new StringBuilder();
        line.append("Сон ").append((int) data.energy)
                .append(" | Гигиена ").append((int) data.hygiene)
                .append(" | Веселье ").append((int) data.fun)
                .append(" | Общение ").append((int) data.social)
                .append(" | Туалет ").append((int) data.bladder)
                .append(" | ").append(data.money).append(" §");
        if (data.wanted > 0) line.append(" | Розыск ").append("★".repeat(data.wanted));
        if (data.jailTimer > 0) line.append(" | Арест ").append(data.jailTimer).append(" с");
        player.sendMessage(Text.literal(line.toString())
                .formatted(data.wanted > 0 ? Formatting.RED : Formatting.WHITE), true);
    }
}
