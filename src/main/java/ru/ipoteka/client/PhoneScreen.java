package ru.ipoteka.client;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.text.Text;
import ru.ipoteka.Ipoteka;
import ru.ipoteka.Logic;

public class PhoneScreen extends Screen {
    public PhoneScreen() { super(Text.literal("Телефон")); }

    void send(int a) {
        PacketByteBuf b = PacketByteBufs.create();
        b.writeInt(a);
        ClientPlayNetworking.send(Ipoteka.ACTION, b);
    }

    @Override
    protected void init() {
        int cx = width / 2, top = height / 2 - 85;
        addDrawableChild(ButtonWidget.builder(Text.literal("Оплатить платёж дня (" + Logic.money(Logic.DAILY) + ")"), b -> send(0))
                .dimensions(cx - 85, top + 70, 170, 20).build());
        addDrawableChild(ButtonWidget.builder(Text.literal("Погасить досрочно 100 000 ₽"), b -> send(1))
                .dimensions(cx - 85, top + 94, 170, 20).build());
        addDrawableChild(ButtonWidget.builder(Text.literal("Такси домой (" + Logic.money(Logic.TAXI) + ")"), b -> send(2))
                .dimensions(cx - 85, top + 118, 170, 20).build());
        addDrawableChild(ButtonWidget.builder(Text.literal("Закрыть"), b -> close())
                .dimensions(cx - 85, top + 148, 170, 20).build());
    }

    @Override
    public void render(DrawContext c, int mx, int my, float delta) {
        renderBackground(c);
        int cx = width / 2, top = height / 2 - 85;
        c.fill(cx - 98, top - 8, cx + 98, top + 178, 0xFF202024);
        c.fill(cx - 94, top - 4, cx + 94, top + 174, 0xFF0A1626);
        c.drawCenteredTextWithShadow(textRenderer, "ДолгоБанк", cx, top + 4, 0xFFFFC83D);
        c.drawCenteredTextWithShadow(textRenderer, "Баланс: " + Logic.money(IpotekaClient.balance), cx, top + 24, 0xFF3DDC5A);
        c.drawCenteredTextWithShadow(textRenderer, "Долг: " + Logic.money(IpotekaClient.debt), cx, top + 38, 0xFFFF4D4D);
        c.drawCenteredTextWithShadow(textRenderer, IpotekaClient.paid ? "Платёж сегодня: оплачено ✓" : "Платёж сегодня: ждёт оплаты", cx, top + 52,
                IpotekaClient.paid ? 0xFF3DDC5A : 0xFFFFC83D);
        super.render(c, mx, my, delta);
    }
}
