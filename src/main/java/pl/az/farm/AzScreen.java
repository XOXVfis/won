package pl.az.farm;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.text.Text;

public class AzScreen extends Screen {
    private int y0;

    public AzScreen() {
        super(Text.literal("AZ - Drewno"));
    }

    @Override
    protected void init() {
        int cx = width / 2;
        y0 = height / 2 - 80;

        addDrawableChild(ButtonWidget.builder(Text.literal("§aSTART"), b -> {
            AzBot.INSTANCE.start();
            close();
        }).dimensions(cx - 102, y0, 100, 20).build());

        addDrawableChild(ButtonWidget.builder(Text.literal("§cSTOP"), b ->
                AzBot.INSTANCE.stop("Bot zatrzymany.")
        ).dimensions(cx + 2, y0, 100, 20).build());

        addDrawableChild(ButtonWidget.builder(Text.literal("Pozycja 1 = tu gdzie stoje (X)"), b ->
                AzMod.setCorner(1)
        ).dimensions(cx - 102, y0 + 28, 204, 20).build());

        addDrawableChild(ButtonWidget.builder(Text.literal("Pozycja 2 = tu gdzie stoje (Y)"), b ->
                AzMod.setCorner(2)
        ).dimensions(cx - 102, y0 + 52, 204, 20).build());

        addDrawableChild(ButtonWidget.builder(Text.literal("Ustaw skrzynke (patrz na nia)"), b ->
                AzMod.setChestFromCrosshair()
        ).dimensions(cx - 102, y0 + 76, 204, 20).build());

        addDrawableChild(ButtonWidget.builder(Text.literal("Wyczysc ustawienia"), b -> {
            AzMod.CONFIG.pos1 = null;
            AzMod.CONFIG.pos2 = null;
            AzMod.CONFIG.chest = null;
            AzMod.CONFIG.save();
        }).dimensions(cx - 102, y0 + 100, 204, 20).build());
    }

    @Override
    public void render(DrawContext ctx, int mouseX, int mouseY, float delta) {
        super.render(ctx, mouseX, mouseY, delta);
        int cx = width / 2;
        ctx.drawCenteredTextWithShadow(textRenderer, Text.literal("§6AZ - Auto Zbieranie Drewna"), cx, y0 - 16, 0xFFFFFF);
        ctx.drawCenteredTextWithShadow(textRenderer, Text.literal("Pozycja 1: " + AzConfig.fmt(AzMod.CONFIG.pos1)), cx, y0 + 128, 0xFFFFFF);
        ctx.drawCenteredTextWithShadow(textRenderer, Text.literal("Pozycja 2: " + AzConfig.fmt(AzMod.CONFIG.pos2)), cx, y0 + 140, 0xFFFFFF);
        ctx.drawCenteredTextWithShadow(textRenderer, Text.literal("Skrzynka: " + AzConfig.fmt(AzMod.CONFIG.chest)), cx, y0 + 152, 0xFFFFFF);
        ctx.drawCenteredTextWithShadow(textRenderer,
                Text.literal("Bot: " + (AzBot.INSTANCE.running ? "§aWLACZONY" : "§cWYLACZONY")), cx, y0 + 168, 0xFFFFFF);
    }

    @Override
    public boolean shouldPause() {
        return false;
    }
}
