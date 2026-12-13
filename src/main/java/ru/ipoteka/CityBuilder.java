package ru.ipoteka;

import net.minecraft.block.*;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.block.entity.LockableContainerBlockEntity;
import net.minecraft.block.entity.SignBlockEntity;
import net.minecraft.block.entity.SignText;
import net.minecraft.block.enums.BedPart;
import net.minecraft.block.enums.DoubleBlockHalf;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.passive.VillagerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.Text;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;

/** Строит город процедурно: хрущёвка, панелька, частные дома, магазин, ломбард, улица с соседями. */
public class CityBuilder {
    static final int W = 100, D = 70;
    static final BlockState AIR = Blocks.AIR.getDefaultState();
    final ServerWorld w;
    final int ox, y0, oz;

    public CityBuilder(ServerWorld w, BlockPos o) {
        this.w = w; this.ox = o.getX(); this.y0 = o.getY(); this.oz = o.getZ();
    }

    // ------------------------------------------------------------ помощники
    BlockPos P(int x, int y, int z) { return new BlockPos(ox + x, y0 + y, oz + z); }
    void set(int x, int y, int z, BlockState s) { w.setBlockState(P(x, y, z), s, Block.NOTIFY_LISTENERS | Block.FORCE_STATE); }
    void set(int x, int y, int z, Block b) { set(x, y, z, b.getDefaultState()); }
    void fill(int x1, int y1, int z1, int x2, int y2, int z2, Block b) {
        BlockState s = b.getDefaultState();
        for (int x = x1; x <= x2; x++) for (int y = y1; y <= y2; y++) for (int z = z1; z <= z2; z++) set(x, y, z, s);
    }
    void door(int x, int y, int z, Direction f, Block b) {
        set(x, y, z, b.getDefaultState().with(DoorBlock.FACING, f).with(DoorBlock.HALF, DoubleBlockHalf.LOWER));
        set(x, y + 1, z, b.getDefaultState().with(DoorBlock.FACING, f).with(DoorBlock.HALF, DoubleBlockHalf.UPPER));
    }
    void bed(int x, int y, int z, Block b) { // изголовье на север
        set(x, y, z, b.getDefaultState().with(BedBlock.FACING, Direction.NORTH).with(BedBlock.PART, BedPart.FOOT));
        set(x, y, z - 1, b.getDefaultState().with(BedBlock.FACING, Direction.NORTH).with(BedBlock.PART, BedPart.HEAD));
    }
    void chest(int x, int y, int z, Direction f, String name) {
        set(x, y, z, Blocks.CHEST.getDefaultState().with(ChestBlock.FACING, f));
        BlockEntity be = w.getBlockEntity(P(x, y, z));
        if (be instanceof LockableContainerBlockEntity l) l.setCustomName(Text.literal(name));
    }
    void sign(int x, int y, int z, Direction f, String l1, String l2) {
        set(x, y, z, Blocks.OAK_WALL_SIGN.getDefaultState().with(WallSignBlock.FACING, f));
        BlockEntity be = w.getBlockEntity(P(x, y, z));
        if (be instanceof SignBlockEntity s) {
            SignText t = new SignText().withMessage(0, Text.literal(l1)).withMessage(1, Text.literal(l2));
            s.setText(t, true);
            s.markDirty();
        }
    }
    void npc(int x, int z, String name, String tag, boolean still) {
        VillagerEntity v = EntityType.VILLAGER.create(w);
        if (v == null) return;
        v.refreshPositionAndAngles(ox + x + .5, y0, oz + z + .5, 180f, 0f);
        v.setCustomName(Text.literal(name));
        v.setCustomNameVisible(true);
        v.addCommandTag(tag);
        v.setPersistent();
        v.setInvulnerable(true);
        if (still) v.setAiDisabled(true);
        w.spawnEntity(v);
    }

    // ------------------------------------------------------------ город
    public void build(IpotekaState st) {
        // 1. Площадка
        fill(0, 0, 0, W - 1, 30, D - 1, Blocks.AIR);
        fill(0, -4, 0, W - 1, -2, D - 1, Blocks.DIRT);
        fill(0, -1, 0, W - 1, -1, D - 1, Blocks.GRASS_BLOCK);

        // 2. Дорога, тротуары, фонари
        fill(0, -1, 26, W - 1, -1, 33, Blocks.BLACK_CONCRETE);
        for (int x = 0; x < W; x += 4) { set(x, -1, 29, Blocks.YELLOW_CONCRETE); set(x + 1, -1, 29, Blocks.YELLOW_CONCRETE); }
        fill(0, -1, 24, W - 1, -1, 25, Blocks.SMOOTH_STONE);
        fill(0, -1, 34, W - 1, -1, 35, Blocks.SMOOTH_STONE);
        for (int x = 5; x < W; x += 10) {
            fill(x, 0, 24, x, 2, 24, Blocks.OAK_FENCE); set(x, 3, 24, Blocks.LANTERN);
            fill(x + 5, 0, 35, x + 5, 2, 35, Blocks.OAK_FENCE); set(x + 5, 3, 35, Blocks.LANTERN);
        }

        // 3. Северный ряд
        block(6, 10, 20, 12, 5, true, st);      // хрущёвка (ваш дом)
        block(32, 10, 20, 12, 4, false, st);    // панелька
        shop(74, 12, 16, 10, false);            // магазин
        shop(58, 12, 12, 10, true);             // ломбард

        // 4. Южный ряд: частные дома
        for (int x : new int[]{6, 30, 54, 78}) house(x, 40, 14, 11);

        // 5. Люди на улице
        String[] names = {"Дядя Боря", "Баба Нина", "Сосед Вова", "Тётя Люда", "Дед Михалыч", "Студент Паша"};
        int[][] pos = {{20, 25}, {40, 25}, {62, 35}, {80, 25}, {30, 35}, {70, 25}};
        for (int i = 0; i < names.length; i++) npc(pos[i][0], pos[i][1], names[i], Logic.NEIGHBOR, false);
    }

    // ------------------------------------------------------------ многоквартирный дом
    void block(int x, int z, int wd, int dp, int floors, boolean home, IpotekaState st) {
        int H = floors * 4;
        fill(x, 0, z, x + wd - 1, H - 1, z + dp - 1, Blocks.LIGHT_GRAY_CONCRETE);
        fill(x + 1, 0, z + 1, x + wd - 2, H - 2, z + dp - 2, Blocks.AIR);
        fill(x, -1, z, x + wd - 1, -1, z + dp - 1, Blocks.STONE_BRICKS);
        for (int k = 1; k < floors; k++) fill(x + 1, k * 4 - 1, z + 1, x + wd - 2, k * 4 - 1, z + dp - 2, Blocks.SMOOTH_STONE);
        fill(x, H - 1, z, x + wd - 1, H - 1, z + dp - 1, Blocks.GRAY_CONCRETE); // крыша

        for (int k = 0; k < floors; k++) {
            int y = k * 4;
            // окна
            for (int i = 2; i < wd - 2; i += 3) {
                if (i == 10 && k == 0) continue;
                fill(x + i, y + 1, z + dp - 1, x + i, y + 2, z + dp - 1, Blocks.GLASS);
                fill(x + i, y + 1, z, x + i, y + 2, z, Blocks.GLASS);
            }
            fill(x, y + 1, z + dp / 2, x, y + 2, z + dp / 2, Blocks.GLASS);
            fill(x + wd - 1, y + 1, z + dp / 2, x + wd - 1, y + 2, z + dp / 2, Blocks.GLASS);
            // перегородки лестничной клетки
            fill(x + 8, y, z + 1, x + 8, y + 2, z + dp - 2, Blocks.WHITE_CONCRETE);
            fill(x + 11, y, z + 1, x + 11, y + 2, z + dp - 2, Blocks.WHITE_CONCRETE);
            door(x + 8, y, z + 5, Direction.EAST, Blocks.SPRUCE_DOOR);
            door(x + 11, y, z + 5, Direction.WEST, Blocks.SPRUCE_DOOR);
            // свет
            set(x + 4, y + 3, z + 6, Blocks.GLOWSTONE);
            set(x + 15, y + 3, z + 6, Blocks.GLOWSTONE);
            set(x + 10, y + 3, z + 5, Blocks.GLOWSTONE);
            // квартиры: левая и правая
            for (int side = 0; side < 2; side++) {
                int fx = side == 0 ? x + 2 : x + 17;
                bed(fx, y, z + dp - 3, Blocks.RED_BED);
                set(fx + (side == 0 ? 2 : -2), y, z + dp - 3, Blocks.CRAFTING_TABLE);
                boolean mine = home && k == 2 && side == 0;
                chest(fx, y, z + 2, Direction.SOUTH, mine ? Logic.MY_CHEST : Logic.NEIGHBOR_CHEST);
            }
        }
        // лестница (лестничная клетка x+9..x+10): люки и лестницы вдоль задней стены
        for (int k = 1; k < floors; k++) set(x + 9, k * 4 - 1, z + 1, Blocks.AIR);
        for (int y = 0; y <= H - 2; y++) set(x + 9, y, z + 1, Blocks.LADDER.getDefaultState().with(LadderBlock.FACING, Direction.SOUTH));
        // подъездная дверь и дорожка
        door(x + 10, 0, z + dp - 1, Direction.SOUTH, Blocks.SPRUCE_DOOR);
        fill(x + 10, -1, z + dp, x + 10, -1, 23, Blocks.STONE_BRICKS);
        sign(x + 11, 2, z + dp, Direction.SOUTH, home ? "Хрущёвка" : "Дом", home ? "(ваш дом)" : "");

        if (home) {
            st.home = P(x + 4, 8, z + 6);
            st.homeLabel = "кв. 5, 3 эт.";
        }
    }

    // ------------------------------------------------------------ частный дом
    void house(int x, int z, int wd, int dp) {
        fill(x, 0, z, x + wd - 1, 3, z + dp - 1, Blocks.BRICKS);
        fill(x + 1, 0, z + 1, x + wd - 2, 2, z + dp - 2, Blocks.AIR);
        fill(x, -1, z, x + wd - 1, -1, z + dp - 1, Blocks.OAK_PLANKS);
        fill(x - 1, 4, z - 1, x + wd, 4, z + dp, Blocks.SPRUCE_SLAB);
        fill(x + 1, 5, z + 1, x + wd - 2, 5, z + dp - 2, Blocks.SPRUCE_SLAB);
        for (int i = 2; i < wd - 2; i += 4) {
            fill(x + i, 1, z + dp - 1, x + i, 2, z + dp - 1, Blocks.GLASS);
            fill(x + i, 1, z, x + i, 2, z, Blocks.GLASS);
        }
        fill(x, 1, z + dp / 2, x, 2, z + dp / 2, Blocks.GLASS);
        fill(x + wd - 1, 1, z + dp / 2, x + wd - 1, 2, z + dp / 2, Blocks.GLASS);
        door(x + wd / 2, 0, z, Direction.NORTH, Blocks.OAK_DOOR);
        fill(x + wd / 2, -1, 36, x + wd / 2, -1, z - 1, Blocks.STONE_BRICKS);
        bed(x + 2, 0, z + dp - 3, Blocks.BLUE_BED);
        chest(x + wd - 3, 0, z + dp - 3, Direction.NORTH, Logic.NEIGHBOR_CHEST);
        set(x + wd / 2, 0, z + dp - 3, Blocks.CRAFTING_TABLE);
        set(x + wd / 2, 3, z + dp / 2, Blocks.GLOWSTONE);
        set(x + 3, 3, z + 3, Blocks.GLOWSTONE);
        // небольшой палисадник
        for (int i = 0; i < wd; i += 2) set(x + i, 0, 38, Blocks.OAK_FENCE);
    }

    // ------------------------------------------------------------ магазин / ломбард
    void shop(int x, int z, int wd, int dp, boolean pawn) {
        fill(x, 0, z, x + wd - 1, 4, z + dp - 1, pawn ? Blocks.BRICKS : Blocks.WHITE_CONCRETE);
        fill(x + 1, 0, z + 1, x + wd - 2, 3, z + dp - 2, Blocks.AIR);
        fill(x, -1, z, x + wd - 1, -1, z + dp - 1, Blocks.SMOOTH_STONE);
        fill(x - 1, 5, z - 1, x + wd, 5, z + dp, pawn ? Blocks.YELLOW_CONCRETE : Blocks.GREEN_CONCRETE);
        // витрина
        fill(x + 1, 1, z + dp - 1, x + wd - 2, 3, z + dp - 1, pawn ? Blocks.IRON_BARS : Blocks.GLASS);
        door(x + wd / 2, 0, z + dp - 1, Direction.SOUTH, Blocks.SPRUCE_DOOR);
        fill(x + wd / 2, -1, z + dp, x + wd / 2, -1, 23, Blocks.STONE_BRICKS);
        sign(x + wd / 2, 3, z + dp, Direction.SOUTH, pawn ? "ЛОМБАРД" : "МАГАЗИН", pawn ? "скупка всего" : "продукты");
        // полки и прилавок
        fill(x + 2, 0, z + 1, x + wd - 3, 1, z + 1, Blocks.BARREL);
        fill(x + 2, 0, z + dp - 4, x + wd - 3, 0, z + dp - 4, Blocks.SPRUCE_PLANKS);
        set(x + 3, 3, z + 3, Blocks.GLOWSTONE);
        set(x + wd - 4, 3, z + 3, Blocks.GLOWSTONE);
        set(x + wd / 2, 3, z + dp - 5, Blocks.GLOWSTONE);
        npc(x + wd / 2, z + dp - 6, pawn ? "Скупщик" : "Продавец", pawn ? Logic.PAWN : Logic.SHOP, true);
    }
}
