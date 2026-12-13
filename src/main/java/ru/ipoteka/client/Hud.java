package ru.ipoteka.client;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.util.Identifier;
import ru.ipoteka.Logic;

public final class Hud {
    static final Identifier ARREST = new Identifier("ipoteka", "textures/gui/arrested.png");

    public static void render(DrawContext c, float tickDelta) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.player == null || mc.world == null) return;
        TextRenderer tr = mc.textRenderer;
        if (!mc.options.hudHidden) panel(c, mc, tr);
        if (System.currentTimeMillis() < IpotekaClient.arrestUntil) arrest(c, mc, tr);
    }

    static void right(DrawContext c, TextRenderer tr, String s, int xr, int y, int col) {
        c.drawTextWithShadow(tr, s, xr - tr.getWidth(s), y, col);
    }

    static void panel(DrawContext c, MinecraftClient mc, TextRenderer tr) {
        long t = mc.world.getTimeOfDay();
        int day = (int) (t / 24000L) + 1;
        int hh = (int) (((t % 24000L) / 1000L + 6) % 24), mm = (int) ((t % 1000L) * 60 / 1000L);
        boolean wanted = IpotekaClient.wanted;
        int x = 6, y = 6, w = 196, h = wanted ? 100 : 72, xr = x + w - 6;

        c.fill(x - 1, y - 1, x + w + 1, y + h + 1, 0xFF2A4B7C);
        c.fill(x, y, x + w, y + h, 0xE00A1626);
        c.drawTextWithShadow(tr, "ДолгоБанк", x + 6, y + 5, 0xFFFFC83D);
        right(c, tr, "День " + day + " · " + String.format("%02d:%02d", hh, mm), xr, y + 5, 0xFFFFFFFF);
        c.fill(x + 4, y + 17, x + w - 4, y + 18, 0xFF2A4B7C);

        c.drawTextWithShadow(tr, "Баланс:", x + 6, y + 23, 0xFFB0B8C4);
        right(c, tr, Logic.money(IpotekaClient.balance), xr, y + 23, 0xFF3DDC5A);
        c.drawTextWithShadow(tr, "Долг:", x + 6, y + 35, 0xFFB0B8C4);
        right(c, tr, Logic.money(IpotekaClient.debt), xr, y + 35, 0xFFFF4D4D);
        c.drawTextWithShadow(tr, "Платёж сегодня:", x + 6, y + 47, 0xFFB0B8C4);
        right(c, tr, IpotekaClient.paid ? "оплачено ✓" : "ждёт оплаты!", xr, y + 47, IpotekaClient.paid ? 0xFF3DDC5A : 0xFFFFC83D);
        c.drawTextWithShadow(tr, "⌂ " + IpotekaClient.home, x + 6, y + 59, 0xFFFFFFFF);

        if (wanted) {
            boolean blink = (System.currentTimeMillis() / 400) % 2 == 0;
            c.fill(x + 4, y + 73, x + w - 4, y + 74, 0xFF7A1F1F);
            c.drawTextWithShadow(tr, "⚠ РОЗЫСК!", x + 6, y + 79, blink ? 0xFFFF3030 : 0xFFFF9090);
            c.drawTextWithShadow(tr, "Беги или прячься", x + 6, y + 90, 0xFF7FB2FF);
        }
    }

    static void arrest(DrawContext c, MinecraftClient mc, TextRenderer tr) {
        int sw = mc.getWindow().getScaledWidth(), sh = mc.getWindow().getScaledHeight();
        c.drawTexture(ARREST, 0, 0, sw, sh, 0f, 0f, 320, 180, 320, 180);
        c.getMatrices().push();
        c.getMatrices().scale(3f, 3f, 1f);
        String s = "ЗАДЕРЖАН!";
        c.drawTextWithShadow(tr, s, (int) ((sw / 2f) / 3f - tr.getWidth(s) / 2f), (int) ((sh / 2f - 30) / 3f), 0xFFFF3030);
        c.getMatrices().pop();
        String a = "Вас поймала милиция";
        String b = "Штраф: " + Logic.money(IpotekaClient.arrestFine) + " · изъято краденого: " + IpotekaClient.arrestItems;
        c.drawCenteredTextWithShadow(tr, a, sw / 2, sh / 2 + 5, 0xFFFFFFFF);
        c.drawCenteredTextWithShadow(tr, b, sw / 2, sh / 2 + 20, 0xFFFFC83D);
    }
}
