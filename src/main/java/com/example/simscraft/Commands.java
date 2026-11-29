package com.example.simscraft;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.server.command.ServerCommandSource;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;

import java.util.function.Consumer;

import static net.minecraft.server.command.CommandManager.argument;
import static net.minecraft.server.command.CommandManager.literal;

public final class Commands {
    private enum Goods {
        BREAD("Хлеб x4", Items.BREAD, 4, 20),
        CAKE("Торт", Items.CAKE, 1, 40),
        BED("Кровать", Items.RED_BED, 1, 80),
        CAULDRON("Котёл (туалет)", Items.CAULDRON, 1, 60),
        JUKEBOX("Проигрыватель", Items.JUKEBOX, 1, 120);

        final String title;
        final Item item;
        final int count;
        final int price;

        Goods(String title, Item item, int count, int price) {
            this.title = title;
            this.item = item;
            this.count = count;
            this.price = price;
        }
    }

    private Commands() {}

    public static void register(CommandDispatcher<ServerCommandSource> dispatcher) {
        dispatcher.register(literal("sims")
                .executes(c -> run(c.getSource(), Commands::status))
                .then(literal("help").executes(c -> run(c.getSource(), Commands::help)))
                .then(literal("hud").executes(c -> run(c.getSource(), p -> {
                    SimData d = Store.get(p);
                    d.hud = !d.hud;
                })))
                .then(literal("job")
                        .executes(c -> run(c.getSource(), Commands::jobs))
                        .then(literal("quit").executes(c -> run(c.getSource(), p -> join(p, ""))))
                        .then(literal("join").then(argument("name", StringArgumentType.word())
                                .executes(c -> {
                                    String name = StringArgumentType.getString(c, "name");
                                    return run(c.getSource(), p -> join(p, name));
                                }))))
                .then(literal("shop").executes(c -> run(c.getSource(), Commands::shop)))
                .then(literal("buy").then(argument("item", StringArgumentType.word())
                        .executes(c -> {
                            String item = StringArgumentType.getString(c, "item");
                            return run(c.getSource(), p -> buy(p, item));
                        })))
                .then(literal("relations").executes(c -> run(c.getSource(), Commands::relations)))
                .then(literal("social").then(argument("id", StringArgumentType.word())
                        .then(argument("action", StringArgumentType.word())
                                .executes(c -> {
                                    String id = StringArgumentType.getString(c, "id");
                                    String action = StringArgumentType.getString(c, "action");
                                    return run(c.getSource(), p -> Social.act(p, id, action));
                                }))))
                .then(literal("city").executes(c -> run(c.getSource(), Buildings::city)))
                .then(literal("village").executes(c -> run(c.getSource(), Buildings::village)))
                .then(literal("build").then(argument("type", StringArgumentType.word())
                        .executes(c -> {
                            String type = StringArgumentType.getString(c, "type");
                            return run(c.getSource(), p -> Buildings.single(p, type));
                        })))
                .then(literal("service").then(argument("action", StringArgumentType.word())
                        .executes(c -> {
                            String action = StringArgumentType.getString(c, "action");
                            return run(c.getSource(), p -> Services.act(p, action));
                        })))
                .then(literal("surrender").executes(c -> run(c.getSource(), Commands::payFine)))
                .then(literal("setjail").requires(s -> s.hasPermissionLevel(2))
                        .executes(c -> run(c.getSource(), p -> {
                            Police.setPlace(p, Store.jail());
                            Ui.say(p, "Тюрьма назначена здесь.", Formatting.GREEN);
                        }))));
    }

    private static int run(ServerCommandSource source, Consumer<ServerPlayerEntity> action)
            throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        action.accept(source.getPlayerOrThrow());
        return 1;
    }

    private static void status(ServerPlayerEntity p) {
        SimData d = Store.get(p);
        Ui.say(p, "=== Твой персонаж ===", Formatting.GOLD);
        Ui.say(p, "Деньги: " + d.money + " §, в банке: " + d.bank + " §", Formatting.WHITE);
        for (Skill s : Skill.values()) {
            Ui.say(p, s.title + ": уровень " + d.level(s), Formatting.WHITE);
        }
        Career job = Career.find(d.job);
        if (job == null) {
            Ui.say(p, "Работы нет.", Formatting.GRAY);
        } else {
            Ui.say(p, "Работа: " + job.title + ", ранг " + d.jobRank + ". Норма на день: "
                    + job.task + " (" + d.workDone + "/" + job.quota + ")", Formatting.WHITE);
        }
        p.sendMessage(Text.empty()
                .append(Ui.button("Работа", "/sims job"))
                .append(Ui.button("Магазин", "/sims shop"))
                .append(Ui.button("Отношения", "/sims relations"))
                .append(Ui.button("Помощь", "/sims help")), false);
    }

    private static void help(ServerPlayerEntity p) {
        String[] lines = {
                "Сон: спи в кровати.",
                "Гигиена: залезь в воду.",
                "Туалет: присядь и нажми правой кнопкой по котлу.",
                "Веселье: проигрыватель или нотный блок, шутки с жителями.",
                "Общение: присядь и нажми правой кнопкой по жителю.",
                "Сытость: обычная полоска голода.",
                "Полиция: не бей жителей и не ломай колокол. /sims surrender — заплатить штраф.",
                "Города: /sims city, /sims village, /sims build bank|police|hospital|shop|school|house",
                "Услуги: нажми правой кнопкой по сотруднику в здании.",
                "Семья: дружба 40 открывает флирт, романтика 60 — предложение, потом дети."
        };
        for (String line : lines) Ui.say(p, line, Formatting.WHITE);
    }

    private static void jobs(ServerPlayerEntity p) {
        Ui.say(p, "=== Вакансии ===", Formatting.GOLD);
        for (Career c : Career.values()) {
            p.sendMessage(Ui.button(c.title, "/sims job join " + c.name().toLowerCase(java.util.Locale.ROOT))
                    .append(Text.literal(c.task).formatted(Formatting.GRAY)), false);
        }
        p.sendMessage(Ui.button("Уволиться", "/sims job quit"), false);
    }

    private static void join(ServerPlayerEntity p, String name) {
        SimData d = Store.get(p);
        Career career = Career.find(name);
        if (!name.isEmpty() && career == null) {
            Ui.say(p, "Такой работы нет.", Formatting.RED);
            return;
        }
        String id = career == null ? "" : career.name();
        if (d.job.equals(id)) return;
        // lastPayDay не сбрасываем, чтобы нельзя было получить две зарплаты в день
        d.job = id;
        d.jobRank = 1;
        d.workDone = 0;
        Ui.say(p, career == null ? "Ты уволился(ась)." : "Ты теперь " + career.title + "!", Formatting.GREEN);
    }

    static void shop(ServerPlayerEntity p) {
        Ui.say(p, "=== Магазин ===", Formatting.GOLD);
        for (Goods g : Goods.values()) {
            p.sendMessage(Ui.button(g.title + " — " + g.price + " §",
                    "/sims buy " + g.name().toLowerCase(java.util.Locale.ROOT)), false);
        }
    }

    private static void buy(ServerPlayerEntity p, String name) {
        SimData d = Store.get(p);
        if (d.jailTimer > 0) return;
        for (Goods g : Goods.values()) {
            if (!g.name().equalsIgnoreCase(name)) continue;
            if (d.money < g.price) {
                Ui.say(p, "Не хватает денег.", Formatting.RED);
                return;
            }
            d.money -= g.price;
            p.getInventory().offerOrDrop(new ItemStack(g.item, g.count));
            Ui.say(p, "Куплено: " + g.title, Formatting.GREEN);
            return;
        }
    }

    private static void relations(ServerPlayerEntity p) {
        SimData d = Store.get(p);
        if (d.relations.isEmpty()) {
            Ui.say(p, "Ты пока ни с кем не знаком(а).", Formatting.GRAY);
        }
        for (SimData.Relation r : d.relations.values()) {
            Ui.say(p, r.name + ": дружба " + r.friendship + ", романтика " + r.romance
                    + " (" + Social.status(r) + ")", Formatting.WHITE);
        }
    }

    static void payFine(ServerPlayerEntity p) {
        SimData d = Store.get(p);
        if (d.wanted == 0) {
            Ui.say(p, "Ты не в розыске.", Formatting.GRAY);
            return;
        }
        int fine = d.wanted * 40;
        if (d.money < fine) {
            Ui.say(p, "Для штрафа нужно " + fine + " §.", Formatting.RED);
            return;
        }
        d.money -= fine;
        d.wanted = 0;
        Police.dismiss(p.getUuid());
        Ui.say(p, "Штраф " + fine + " § оплачен. Розыск снят.", Formatting.GREEN);
    }
}
