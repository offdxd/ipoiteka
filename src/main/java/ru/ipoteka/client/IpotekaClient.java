package ru.ipoteka.client;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import ru.ipoteka.Ipoteka;

public class IpotekaClient implements ClientModInitializer {
    public static long balance, debt, arrestFine;
    public static boolean paid, wanted;
    public static String home = "";
    public static int arrestItems;
    public static long arrestUntil = 0;

    @Override
    public void onInitializeClient() {
        ClientPlayNetworking.registerGlobalReceiver(Ipoteka.SYNC, (client, handler, buf, sender) -> {
            long b = buf.readLong(), d = buf.readLong();
            boolean p = buf.readBoolean(), w = buf.readBoolean();
            String h = buf.readString();
            client.execute(() -> { balance = b; debt = d; paid = p; wanted = w; home = h; });
        });
        ClientPlayNetworking.registerGlobalReceiver(Ipoteka.OPEN_PHONE, (client, handler, buf, sender) ->
                client.execute(() -> client.setScreen(new PhoneScreen())));
        ClientPlayNetworking.registerGlobalReceiver(Ipoteka.ARREST, (client, handler, buf, sender) -> {
            long f = buf.readLong();
            int n = buf.readInt();
            client.execute(() -> { arrestFine = f; arrestItems = n; arrestUntil = System.currentTimeMillis() + 5000; });
        });
        HudRenderCallback.EVENT.register(Hud::render);
    }
}
