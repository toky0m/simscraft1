package com.example.simscraft;

import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.enums.BedPart;
import net.minecraft.block.enums.DoubleBlockHalf;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.passive.VillagerEntity;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.state.property.Properties;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;

/** Строит здания 9 x 7 прямо в мире. Дверь смотрит на юг, а при flip — на север. */
public final class Buildings {
    public enum Type {
        BANK("Банк", Blocks.QUARTZ_BLOCK, Blocks.YELLOW_CONCRETE),
        POLICE("Полиция", Blocks.STONE_BRICKS, Blocks.BLUE_CONCRETE),
        HOSPITAL("Больница", Blocks.WHITE_CONCRETE, Blocks.RED_CONCRETE),
        SHOP("Магазин", Blocks.BRICKS, Blocks.GREEN_CONCRETE),
        SCHOOL("Школа", Blocks.OAK_PLANKS, Blocks.ORANGE_CONCRETE),
        HOUSE("Дом", Blocks.SPRUCE_PLANKS, Blocks.DARK_OAK_PLANKS);

        final String title;
        final Block wall;
        final Block roof;

        Type(String title, Block wall, Block roof) {
            this.title = title;
            this.wall = wall;
            this.roof = roof;
        }
    }

    // Ставим блоки без обновления соседей, чтобы двери и кровати не ломались
    private static final int FLAGS = Block.NOTIFY_LISTENERS | Block.FORCE_STATE;

    private Buildings() {}

    public static void city(ServerPlayerEntity p) {
        settlement(p, new Type[]{Type.BANK, Type.POLICE, Type.HOSPITAL},
                new Type[]{Type.SHOP, Type.SCHOOL, Type.HOUSE}, Blocks.GRAY_CONCRETE);
    }

    public static void village(ServerPlayerEntity p) {
        settlement(p, new Type[]{Type.HOUSE, Type.SHOP, Type.HOUSE},
                new Type[]{Type.HOUSE, Type.SCHOOL, Type.HOUSE}, Blocks.COBBLESTONE);
    }

    public static void single(ServerPlayerEntity p, String name) {
        for (Type type : Type.values()) {
            if (!type.name().equalsIgnoreCase(name)) continue;
            BlockPos origin = p.getBlockPos().add(3, -1, 3);
            if (!allowed(p, origin, 9, 7)) return;
            build(p.getServerWorld(), origin, type, false);
            Ui.say(p, "Построено: " + type.title, Formatting.GREEN);
            return;
        }
        Ui.say(p, "Нет такого здания.", Formatting.RED);
    }

    private static void settlement(ServerPlayerEntity p, Type[] north, Type[] south, Block road) {
        BlockPos origin = p.getBlockPos().add(3, -1, 3);
        if (!allowed(p, origin, 33, 19)) return;
        ServerWorld world = p.getServerWorld();
        for (int x = 0; x < 33; x++) {
            for (int z = 7; z < 12; z++) {
                BlockPos pos = origin.add(x, 0, z);
                foundation(world, pos);
                set(world, pos, road.getDefaultState());
                for (int y = 1; y <= 6; y++) set(world, pos.up(y), Blocks.AIR.getDefaultState());
            }
        }
        for (int i = 0; i < 3; i++) {
            build(world, origin.add(i * 12, 0, 0), north[i], false);
            build(world, origin.add(i * 12, 0, 12), south[i], true);
        }
        // Фонари вдоль дороги, между зданиями
        for (int x : new int[]{10, 22}) {
            set(world, origin.add(x, 1, 9), Blocks.OAK_FENCE.getDefaultState());
            set(world, origin.add(x, 2, 9), Blocks.OAK_FENCE.getDefaultState());
            set(world, origin.add(x, 3, 9), Blocks.GLOWSTONE.getDefaultState());
        }
        Ui.say(p, "Поселение построено!", Formatting.GREEN);
    }

    private static boolean allowed(ServerPlayerEntity p, BlockPos origin, int width, int depth) {
        if (!p.isCreative() && !p.hasPermissionLevel(2)) {
            Ui.say(p, "Строить можно в творческом режиме или с читами.", Formatting.RED);
            return false;
        }
        ServerWorld world = p.getServerWorld();
        if (origin.getY() - 4 < world.getBottomY() || origin.getY() + 7 >= world.getTopY()) return false;
        for (BlockPos pos : BlockPos.iterate(origin, origin.add(width - 1, 6, depth - 1))) {
            if (world.getBlockEntity(pos) != null) {
                Ui.say(p, "Здесь есть сундуки или другие важные блоки. Выбери другое место.", Formatting.RED);
                return false;
            }
        }
        return true;
    }

    private static void set(ServerWorld world, BlockPos pos, BlockState state) {
        world.setBlockState(pos, state, FLAGS);
    }

    private static void foundation(ServerWorld world, BlockPos floor) {
        for (int y = 1; y <= 4; y++) {
            if (world.isAir(floor.down(y))) set(world, floor.down(y), Blocks.DIRT.getDefaultState());
        }
    }

    private static BlockPos at(BlockPos origin, int x, int y, int z, boolean flip) {
        return origin.add(x, y, flip ? 6 - z : z);
    }

    private static void build(ServerWorld world, BlockPos o, Type type, boolean flip) {
        for (int x = 0; x < 9; x++) {
            for (int z = 0; z < 7; z++) {
                BlockPos floor = at(o, x, 0, z, flip);
                foundation(world, floor);
                set(world, floor, Blocks.SMOOTH_STONE.getDefaultState());
                boolean wall = x == 0 || x == 8 || z == 0 || z == 6;
                for (int y = 1; y <= 4; y++) {
                    boolean window = y == 2 && (x == 2 || x == 6 || z == 3);
                    Block block = !wall ? Blocks.AIR : window ? Blocks.GLASS : type.wall;
                    set(world, at(o, x, y, z, flip), block.getDefaultState());
                }
                set(world, at(o, x, 5, z, flip), type.roof.getDefaultState());
                set(world, at(o, x, 6, z, flip), Blocks.AIR.getDefaultState());
            }
        }
        // Дверь и свет
        BlockState door = Blocks.OAK_DOOR.getDefaultState()
                .with(Properties.HORIZONTAL_FACING, flip ? Direction.SOUTH : Direction.NORTH);
        set(world, at(o, 4, 1, 6, flip), door.with(Properties.DOUBLE_BLOCK_HALF, DoubleBlockHalf.LOWER));
        set(world, at(o, 4, 2, 6, flip), door.with(Properties.DOUBLE_BLOCK_HALF, DoubleBlockHalf.UPPER));
        set(world, at(o, 2, 4, 3, flip), Blocks.GLOWSTONE.getDefaultState());
        set(world, at(o, 6, 4, 3, flip), Blocks.GLOWSTONE.getDefaultState());

        switch (type) {
            case BANK -> {
                for (int x = 1; x <= 3; x++) set(world, at(o, x, 1, 3, flip), Blocks.POLISHED_ANDESITE.getDefaultState());
            }
            case POLICE -> jail(world, o, flip);
            case HOSPITAL -> {
                bed(world, o, 5, flip, Blocks.WHITE_BED);
                bed(world, o, 7, flip, Blocks.WHITE_BED);
                set(world, at(o, 1, 1, 5, flip), Blocks.CAULDRON.getDefaultState());
            }
            case SHOP -> {
                for (int x = 5; x <= 7; x++) set(world, at(o, x, 1, 1, flip), Blocks.BARREL.getDefaultState());
            }
            case SCHOOL -> {
                for (int x = 5; x <= 7; x++) {
                    set(world, at(o, x, 1, 1, flip), Blocks.BOOKSHELF.getDefaultState());
                    set(world, at(o, x, 1, 3, flip), Blocks.OAK_SLAB.getDefaultState());
                }
            }
            case HOUSE -> {
                bed(world, o, 7, flip, Blocks.RED_BED);
                set(world, at(o, 1, 1, 1, flip), Blocks.CRAFTING_TABLE.getDefaultState());
                set(world, at(o, 1, 1, 5, flip), Blocks.CAULDRON.getDefaultState());
                set(world, at(o, 7, 1, 5, flip), Blocks.NOTE_BLOCK.getDefaultState());
            }
        }
        villager(world, at(o, 2, 1, 2, flip), type, flip);
    }

    /** Кровать изголовьем к задней стене. */
    private static void bed(ServerWorld world, BlockPos o, int x, boolean flip, Block block) {
        BlockState state = block.getDefaultState()
                .with(Properties.HORIZONTAL_FACING, flip ? Direction.SOUTH : Direction.NORTH);
        set(world, at(o, x, 1, 1, flip), state.with(Properties.BED_PART, BedPart.HEAD));
        set(world, at(o, x, 1, 2, flip), state.with(Properties.BED_PART, BedPart.FOOT));
    }

    /** Камера в углу участка; она становится общей тюрьмой. */
    private static void jail(ServerWorld world, BlockPos o, boolean flip) {
        BlockPos[] bars = new BlockPos[18];
        int n = 0;
        for (int y = 1; y <= 3; y++) {
            for (int z = 1; z <= 2; z++) bars[n++] = at(o, 4, y, z, flip);
            for (int x = 4; x <= 7; x++) bars[n++] = at(o, x, y, 3, flip);
        }
        for (BlockPos pos : bars) set(world, pos, Blocks.IRON_BARS.getDefaultState());
        // Вторым проходом соединяем решётки между собой
        for (BlockPos pos : bars) {
            set(world, pos, Block.postProcessState(world.getBlockState(pos), world, pos));
        }
        // Дверь, чтобы выйти после освобождения (под арестом мод всё равно возвращает в камеру)
        BlockState door = Blocks.OAK_DOOR.getDefaultState()
                .with(Properties.HORIZONTAL_FACING, flip ? Direction.SOUTH : Direction.NORTH);
        set(world, at(o, 6, 1, 3, flip), door.with(Properties.DOUBLE_BLOCK_HALF, DoubleBlockHalf.LOWER));
        set(world, at(o, 6, 2, 3, flip), door.with(Properties.DOUBLE_BLOCK_HALF, DoubleBlockHalf.UPPER));
        BlockPos cell = at(o, 6, 1, 2, flip);
        SimData jail = Store.jail();
        jail.jailWorld = world.getRegistryKey().getValue().toString();
        jail.jailX = cell.getX() + 0.5;
        jail.jailY = cell.getY();
        jail.jailZ = cell.getZ() + 0.5;
    }

    /** В домах живёт обычный житель, в остальных зданиях стоит сотрудник. */
    private static void villager(ServerWorld world, BlockPos pos, Type type, boolean flip) {
        VillagerEntity v = EntityType.VILLAGER.create(world);
        if (v == null) return;
        v.refreshPositionAndAngles(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, flip ? 180 : 0, 0);
        v.setPersistent();
        if (type != Type.HOUSE) {
            v.addCommandTag(Services.STAFF_TAG);
            v.addCommandTag(Services.tag(type));
            v.setCustomName(Text.literal(type.title).formatted(Formatting.GOLD));
            v.setCustomNameVisible(true);
            v.setAiDisabled(true);
        }
        world.spawnEntity(v);
    }
}
