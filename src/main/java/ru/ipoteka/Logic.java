package ru.ipoteka;

import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.mob.VindicatorEntity;
import net.minecraft.inventory.Inventory;
import net.minecraft.item.DyeableItem;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.network.packet.s2c.play.TitleS2CPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.random.Random;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public final class Logic {
    public static final String COP = "ipoteka_police", NEIGHBOR = "ipoteka_neighbor",
            SHOP = "ipoteka_shop", PAWN = "ipoteka_pawn";
    public static final String NEIGHBOR_CHEST = "Сундук соседа", MY_CHEST = "Мой сундук";
    public static final long DAILY = 25_000L, FINE = 30_000L, FOOD_PRICE = 1_800L, TAXI = 5_000L, PHONE_PRICE = 3_000L;

    /** Цены скупщика (₽ за штуку). Первые 5 — мелочь, остальное — ценное. */
    static final Map<Item, Integer> VALUE = new LinkedHashMap<>();
    static final List<Item> CHEAP = new ArrayList<>(), RICH = new ArrayList<>();
    static {
        Object[][] t = {
                {Items.GOLD_NUGGET, 1500}, {Items.IRON_INGOT, 4000}, {Items.LEAD, 2000}, {Items.NAME_TAG, 5000}, {Items.SPYGLASS, 9000},
                {Items.COMPASS, 12000}, {Items.GOLD_INGOT, 15000}, {Items.ENDER_PEARL, 20000}, {Items.CLOCK, 25000},
                {Items.BELL, 30000}, {Items.EMERALD, 40000}, {Items.DIAMOND, 80000}};
        for (int i = 0; i < t.length; i++) {
            Item it = (Item) t[i][0];
            VALUE.put(it, (Integer) t[i][1]);
            (i < 5 ? CHEAP : RICH).add(it);
        }
    }
    static final String[] PHRASES = {"Здравствуйте!", "Опять платёж по ипотеке...", "Не видели мою кошку?",
            "Говорят, в ломбард принимают всё.", "Лифт опять не работает.", "Ночью кто-то лазил по квартирам..."};
    static final Map<UUID, Long> pocketCooldown = new HashMap<>();

    public static String money(long v) {
        String s = Long.toString(Math.abs(v));
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < s.length(); i++) {
            if (i > 0 && (s.length() - i) % 3 == 0) b.append(' ');
            b.append(s.charAt(i));
        }
        return (v < 0 ? "-" : "") + b + " ₽";
    }

    static void msg(ServerPlayerEntity p, String s, Formatting f) {
        p.sendMessage(Text.literal(s).formatted(f), false);
    }

    // ---------------------------------------------------------------- тик
    public static void tick(MinecraftServer server) {
        ServerWorld ow = server.getOverworld();
        IpotekaState st = IpotekaState.get(server);
        long time = ow.getTime();
        int day = (int) (ow.getTimeOfDay() / 24000L) + 1;
        for (ServerPlayerEntity p : server.getPlayerManager().getPlayerList()) {
            PlayerData d = st.of(p.getUuid());
            if (d.lastDay == 0) d.lastDay = day;
            if (d.lastDay != day) {
                if (!d.paidToday && d.debt > 0) {
                    d.debt += DAILY / 10;
                    msg(p, "Платёж просрочен! Пени " + money(DAILY / 10) + " добавлены к долгу.", Formatting.RED);
                }
                d.paidToday = false;
                d.lastDay = day;
                msg(p, "Новый день. Платёж ДолгоБанку: " + money(DAILY), Formatting.YELLOW);
            }
            if (d.wanted) chase(server, p, d, time);
            if (time % 20 == 0) {
                sync(p, st, d);
                st.markDirty();
            }
        }
    }

    public static void sync(ServerPlayerEntity p) {
        IpotekaState st = IpotekaState.get(p.getServer());
        sync(p, st, st.of(p.getUuid()));
    }

    static void sync(ServerPlayerEntity p, IpotekaState st, PlayerData d) {
        PacketByteBuf b = PacketByteBufs.create();
        b.writeLong(d.balance);
        b.writeLong(d.debt);
        b.writeBoolean(d.paidToday);
        b.writeBoolean(d.wanted);
        b.writeString(st.homeLabel);
        ServerPlayNetworking.send(p, Ipoteka.SYNC, b);
    }

    // ---------------------------------------------------------------- телефон
    public static void action(ServerPlayerEntity p, int a) {
        IpotekaState st = IpotekaState.get(p.getServer());
        PlayerData d = st.of(p.getUuid());
        if (a == 0) {
            long pay = Math.min(DAILY, d.debt);
            if (d.paidToday) msg(p, "Платёж за сегодня уже внесён.", Formatting.GRAY);
            else if (d.balance < pay) msg(p, "Недостаточно средств.", Formatting.RED);
            else { d.balance -= pay; d.debt -= pay; d.paidToday = true; msg(p, "Платёж " + money(pay) + " оплачен.", Formatting.GREEN); }
        } else if (a == 1) {
            long pay = Math.min(100_000L, d.debt);
            if (d.balance < pay || pay <= 0) msg(p, "Недостаточно средств.", Formatting.RED);
            else { d.balance -= pay; d.debt -= pay; msg(p, "Досрочно погашено " + money(pay) + ".", Formatting.GREEN); }
        } else if (a == 2) {
            if (d.wanted) { msg(p, "Нельзя: вас ищет милиция!", Formatting.RED); }
            else if (st.home == null) msg(p, "Город ещё не построен (/ipoteka city).", Formatting.GRAY);
            else if (d.balance < TAXI) msg(p, "Нет денег на такси.", Formatting.RED);
            else {
                d.balance -= TAXI;
                BlockPos h = st.home;
                p.teleport(p.getServer().getOverworld(), h.getX() + .5, h.getY(), h.getZ() + .5, p.getYaw(), p.getPitch());
                msg(p, "Такси привезло вас домой (" + money(TAXI) + ").", Formatting.YELLOW);
            }
        }
        if (d.debt <= 0 && a <= 1) msg(p, "Ипотека полностью погашена! Вы свободны!", Formatting.GOLD);
        sync(p, st, d);
        st.markDirty();
    }

    // ---------------------------------------------------------------- кражи
    static ItemStack stolen(Item it, int n) {
        ItemStack s = new ItemStack(it, n);
        s.getOrCreateNbt().putBoolean("stolen", true);
        return s;
    }

    public static void stealChest(ServerPlayerEntity p, ServerWorld w, BlockPos pos) {
        IpotekaState st = IpotekaState.get(p.getServer());
        PlayerData d = st.of(p.getUuid());
        int day = (int) (w.getTimeOfDay() / 24000L) + 1;
        Integer last = st.looted.get(pos.asLong());
        if (last != null && last >= day) {
            p.sendMessage(Text.literal("Здесь уже пусто."), true);
            return;
        }
        st.looted.put(pos.asLong(), day);
        st.markDirty();
        StringBuilder sb = new StringBuilder();
        int n = 1 + w.random.nextInt(3);
        for (int i = 0; i < n; i++) {
            List<Item> pool = w.random.nextFloat() < 0.7f ? CHEAP : RICH;
            Item it = pool.get(w.random.nextInt(pool.size()));
            p.getInventory().offerOrDrop(stolen(it, 1));
            sb.append(new ItemStack(it).getName().getString()).append(i < n - 1 ? ", " : "");
        }
        p.sendMessage(Text.literal("Вы украли: " + sb), true);
        if (w.random.nextFloat() < 0.65f) {
            w.playSound(null, pos, SoundEvents.BLOCK_BELL_RESONATE, SoundCategory.BLOCKS, 6f, 0.6f);
            w.playSound(null, pos, SoundEvents.ENTITY_ELDER_GUARDIAN_CURSE, SoundCategory.BLOCKS, 3f, 1.4f);
            msg(p, "🚨 Сработала сигнализация!", Formatting.RED);
            setWanted(p, d, w);
        }
    }

    public static void npc(ServerPlayerEntity p, Entity e) {
        IpotekaState st = IpotekaState.get(p.getServer());
        PlayerData d = st.of(p.getUuid());
        ServerWorld w = p.getServerWorld();
        var tags = e.getCommandTags();
        String name = e.getName().getString();

        if (tags.contains(PAWN)) {
            long total = 0;
            int cnt = 0;
            Inventory inv = p.getInventory();
            for (int i = 0; i < inv.size(); i++) {
                ItemStack s = inv.getStack(i);
                Integer v = VALUE.get(s.getItem());
                if (v != null) { total += (long) v * s.getCount(); cnt += s.getCount(); inv.setStack(i, ItemStack.EMPTY); }
            }
            if (total == 0) msg(p, name + ": Нечего покупать. Приноси золото, часы, камушки...", Formatting.GRAY);
            else {
                d.balance += total;
                msg(p, name + ": Беру " + cnt + " шт. Держи " + money(total) + ". Вопросов не задаю.", Formatting.GOLD);
            }
        } else if (tags.contains(SHOP)) {
            if (p.isSneaking()) {
                if (p.getInventory().count(Ipoteka.PHONE) > 0) msg(p, name + ": У вас уже есть телефон.", Formatting.GRAY);
                else if (d.balance < PHONE_PRICE) msg(p, name + ": Нужно " + money(PHONE_PRICE) + ".", Formatting.RED);
                else { d.balance -= PHONE_PRICE; p.getInventory().offerOrDrop(new ItemStack(Ipoteka.PHONE)); msg(p, "Куплен телефон.", Formatting.GREEN); }
            } else if (d.balance < FOOD_PRICE) msg(p, name + ": Продуктовый набор — " + money(FOOD_PRICE) + ". Не хватает.", Formatting.RED);
            else {
                d.balance -= FOOD_PRICE;
                p.getInventory().offerOrDrop(new ItemStack(Items.BREAD, 8));
                p.getInventory().offerOrDrop(new ItemStack(Items.COOKED_BEEF, 4));
                msg(p, "Куплен продуктовый набор за " + money(FOOD_PRICE) + ". (Shift+ПКМ — купить телефон)", Formatting.GREEN);
            }
        } else if (tags.contains(NEIGHBOR)) {
            if (!p.isSneaking()) {
                msg(p, name + ": " + PHRASES[w.random.nextInt(PHRASES.length)], Formatting.GRAY);
            } else {
                long now = w.getTime();
                Long cd = pocketCooldown.get(e.getUuid());
                if (cd != null && now - cd < 2400) { p.sendMessage(Text.literal("Карманы пусты."), true); }
                else {
                    pocketCooldown.put(e.getUuid(), now);
                    Item it = CHEAP.get(w.random.nextInt(CHEAP.size()));
                    p.getInventory().offerOrDrop(stolen(it, 1));
                    p.sendMessage(Text.literal("Вы вытащили: " + new ItemStack(it).getName().getString()), true);
                    if (w.random.nextFloat() < 0.45f) {
                        w.playSound(null, e.getBlockPos(), SoundEvents.ENTITY_VILLAGER_NO, SoundCategory.NEUTRAL, 2f, 1f);
                        msg(p, name + ": «ВОР! МИЛИЦИЯ!»", Formatting.RED);
                        setWanted(p, d, w);
                    }
                }
            }
        }
        sync(p, st, d);
        st.markDirty();
    }

    // ---------------------------------------------------------------- розыск
    public static void setWanted(ServerPlayerEntity p, PlayerData d, ServerWorld w) {
        if (d.wanted) { d.lastSeen = w.getTime(); return; }
        d.wanted = true;
        d.lastSeen = w.getTime();
        d.lastX = p.getX(); d.lastY = p.getY(); d.lastZ = p.getZ();
        p.networkHandler.sendPacket(new TitleS2CPacket(Text.literal("РОЗЫСК!").formatted(Formatting.RED, Formatting.BOLD)));
        msg(p, "Милиция выехала! Беги или прячься — потеряй их из виду на 20 секунд.", Formatting.RED);
        sync(p);
    }

    static void chase(MinecraftServer server, ServerPlayerEntity p, PlayerData d, long time) {
        if (time % 10 != 0) return;
        ServerWorld w = p.getServerWorld();
        Box box = p.getBoundingBox().expand(90);
        List<VindicatorEntity> cops = w.getEntitiesByClass(VindicatorEntity.class, box, e -> e.getCommandTags().contains(COP));
        boolean seen = false;
        for (VindicatorEntity c : cops) {
            boolean sees = c.squaredDistanceTo(p) < 32 * 32 && c.canSee(p);
            if (sees) {
                seen = true;
                c.getNavigation().startMovingTo(p, 1.0);
                if (c.squaredDistanceTo(p) < 6.0) { arrest(server, p, d, cops); return; }
            }
        }
        if (seen) {
            d.lastSeen = time;
            d.lastX = p.getX(); d.lastY = p.getY(); d.lastZ = p.getZ();
        }
        for (VindicatorEntity c : cops) {
            if (!(c.squaredDistanceTo(p) < 32 * 32 && c.canSee(p)))
                c.getNavigation().startMovingTo(d.lastX, d.lastY, d.lastZ, 1.0);
        }
        if (time - d.lastSeen > 400) {
            d.wanted = false;
            cops.forEach(Entity::discard);
            msg(p, "Вы скрылись от милиции. Розыск снят.", Formatting.GREEN);
            sync(p);
            return;
        }
        if (cops.size() < 3 && time % 60 == 0) spawnCop(w, p);
    }

    static void spawnCop(ServerWorld w, ServerPlayerEntity p) {
        Random r = w.random;
        for (int tries = 0; tries < 12; tries++) {
            double ang = r.nextDouble() * Math.PI * 2;
            int dist = 20 + r.nextInt(8);
            int x = (int) (p.getX() + Math.cos(ang) * dist), z = (int) (p.getZ() + Math.sin(ang) * dist);
            for (int y = p.getBlockY() + 4; y > p.getBlockY() - 8; y--) {
                BlockPos b = new BlockPos(x, y, z);
                if (!w.isChunkLoaded(b)) break;
                if (w.getBlockState(b.down()).isSolidBlock(w, b.down()) && w.getBlockState(b).isAir()
                        && w.getBlockState(b.up()).isAir() && w.getBlockState(b.up(2)).isAir()) {
                    VindicatorEntity c = EntityType.VINDICATOR.create(w);
                    if (c == null) return;
                    c.refreshPositionAndAngles(x + .5, y, z + .5, r.nextFloat() * 360f, 0f);
                    c.addCommandTag(COP);
                    c.setCustomName(Text.literal("Милиционер").formatted(Formatting.BLUE));
                    c.setCustomNameVisible(true);
                    c.setPersistent();
                    c.setInvulnerable(true);
                    c.getAttributeInstance(EntityAttributes.GENERIC_MOVEMENT_SPEED).setBaseValue(0.26);
                    ItemStack cap = new ItemStack(Items.LEATHER_HELMET), vest = new ItemStack(Items.LEATHER_CHESTPLATE);
                    ((DyeableItem) cap.getItem()).setColor(cap, 0x1E3A8A);
                    ((DyeableItem) vest.getItem()).setColor(vest, 0x1E3A8A);
                    c.equipStack(EquipmentSlot.HEAD, cap);
                    c.equipStack(EquipmentSlot.CHEST, vest);
                    w.spawnEntity(c);
                    return;
                }
            }
        }
    }

    static void arrest(MinecraftServer server, ServerPlayerEntity p, PlayerData d, List<VindicatorEntity> cops) {
        IpotekaState st = IpotekaState.get(server);
        Inventory inv = p.getInventory();
        int lost = 0;
        for (int i = 0; i < inv.size(); i++) {
            ItemStack s = inv.getStack(i);
            if (s.hasNbt() && s.getNbt().getBoolean("stolen")) { lost += s.getCount(); inv.setStack(i, ItemStack.EMPTY); }
        }
        if (d.balance >= FINE) d.balance -= FINE; else d.debt += FINE;
        d.wanted = false;
        cops.forEach(Entity::discard);
        if (st.home != null) {
            BlockPos h = st.home;
            p.teleport(server.getOverworld(), h.getX() + .5, h.getY(), h.getZ() + .5, p.getYaw(), 0f);
        }
        p.setHealth(p.getMaxHealth());
        PacketByteBuf b = PacketByteBufs.create();
        b.writeLong(FINE);
        b.writeInt(lost);
        ServerPlayNetworking.send(p, Ipoteka.ARREST, b);
        msg(p, "Вас задержала милиция. Штраф " + money(FINE) + ", краденое изъято (" + lost + " шт.).", Formatting.RED);
        sync(p, st, d);
        st.markDirty();
    }
}
