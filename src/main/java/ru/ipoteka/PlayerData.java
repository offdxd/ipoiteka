package ru.ipoteka;

import net.minecraft.nbt.NbtCompound;

public class PlayerData {
    public long balance = 2_040_250L;
    public long debt = 7_050_000L;
    public boolean paidToday = false;
    public int lastDay = 0;
    public boolean gaveStart = false;

    // временные данные (не сохраняются)
    public boolean wanted = false;
    public long lastSeen = 0;
    public double lastX, lastY, lastZ;

    public NbtCompound toNbt() {
        NbtCompound n = new NbtCompound();
        n.putLong("balance", balance);
        n.putLong("debt", debt);
        n.putBoolean("paid", paidToday);
        n.putInt("lastDay", lastDay);
        n.putBoolean("gave", gaveStart);
        return n;
    }

    public static PlayerData fromNbt(NbtCompound n) {
        PlayerData d = new PlayerData();
        d.balance = n.getLong("balance");
        d.debt = n.getLong("debt");
        d.paidToday = n.getBoolean("paid");
        d.lastDay = n.getInt("lastDay");
        d.gaveStart = n.getBoolean("gave");
        return d;
    }
}
