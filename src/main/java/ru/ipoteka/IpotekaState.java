package ru.ipoteka;

import net.minecraft.nbt.NbtCompound;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.PersistentState;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

public class IpotekaState extends PersistentState {
    public final Map<UUID, PlayerData> players = new HashMap<>();
    public final Map<Long, Integer> looted = new HashMap<>();
    public BlockPos home = null;
    public String homeLabel = "кв. 5, 3 эт.";

    public static IpotekaState get(MinecraftServer s) {
        return s.getOverworld().getPersistentStateManager()
                .getOrCreate(IpotekaState::fromNbt, IpotekaState::new, "ipoteka");
    }

    public PlayerData of(UUID id) {
        return players.computeIfAbsent(id, k -> new PlayerData());
    }

    @Override
    public NbtCompound writeNbt(NbtCompound nbt) {
        NbtCompound ps = new NbtCompound();
        players.forEach((k, v) -> ps.put(k.toString(), v.toNbt()));
        nbt.put("players", ps);
        NbtCompound lo = new NbtCompound();
        looted.forEach((k, v) -> lo.putInt(Long.toString(k), v));
        nbt.put("looted", lo);
        nbt.putBoolean("hasHome", home != null);
        if (home != null) nbt.putLong("home", home.asLong());
        nbt.putString("label", homeLabel);
        return nbt;
    }

    public static IpotekaState fromNbt(NbtCompound nbt) {
        IpotekaState s = new IpotekaState();
        NbtCompound ps = nbt.getCompound("players");
        for (String k : ps.getKeys()) s.players.put(UUID.fromString(k), PlayerData.fromNbt(ps.getCompound(k)));
        NbtCompound lo = nbt.getCompound("looted");
        for (String k : lo.getKeys()) s.looted.put(Long.parseLong(k), lo.getInt(k));
        if (nbt.getBoolean("hasHome")) s.home = BlockPos.fromLong(nbt.getLong("home"));
        if (nbt.contains("label")) s.homeLabel = nbt.getString("label");
        return s;
    }
}
