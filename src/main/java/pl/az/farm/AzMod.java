package pl.az.farm;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandManager;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.text.Text;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import org.lwjgl.glfw.GLFW;

public class AzMod implements ClientModInitializer {
    public static AzConfig CONFIG = new AzConfig();
    public static KeyBinding POS1_KEY;
    public static KeyBinding POS2_KEY;
    private static boolean openGui = false;

    @Override
    public void onInitializeClient() {
        CONFIG = AzConfig.load();

        POS1_KEY = KeyBindingHelper.registerKeyBinding(
                new KeyBinding("key.az.pos1", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_X, "category.az"));
        POS2_KEY = KeyBindingHelper.registerKeyBinding(
                new KeyBinding("key.az.pos2", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_Y, "category.az"));

        ClientCommandRegistrationCallback.EVENT.register((dispatcher, registryAccess) -> {
            dispatcher.register(ClientCommandManager.literal("az")
                    .then(ClientCommandManager.literal("gui").executes(c -> {
                        openGui = true;
                        return 1;
                    }))
                    .then(ClientCommandManager.literal("start").executes(c -> {
                        AzBot.INSTANCE.start();
                        return 1;
                    }))
                    .then(ClientCommandManager.literal("stop").executes(c -> {
                        AzBot.INSTANCE.stop("Bot zatrzymany.");
                        return 1;
                    }))
                    .then(ClientCommandManager.literal("chest").executes(c -> {
                        setChestFromCrosshair();
                        return 1;
                    }))
                    .then(ClientCommandManager.literal("pos1").executes(c -> {
                        setCorner(1);
                        return 1;
                    }))
                    .then(ClientCommandManager.literal("pos2").executes(c -> {
                        setCorner(2);
                        return 1;
                    })));
        });

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            while (POS1_KEY.wasPressed()) {
                if (client.player != null && client.currentScreen == null) setCorner(1);
            }
            while (POS2_KEY.wasPressed()) {
                if (client.player != null && client.currentScreen == null) setCorner(2);
            }
            if (openGui) {
                openGui = false;
                client.setScreen(new AzScreen());
            }
            AzBot.INSTANCE.tick(client);
        });
    }

    public static void msg(String s) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.player != null) mc.player.sendMessage(Text.literal("§6[AZ] §f" + s), false);
    }

    public static void setCorner(int which) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.player == null) return;
        BlockPos p = mc.player.getBlockPos();
        if (which == 1) CONFIG.pos1 = AzConfig.arr(p);
        else CONFIG.pos2 = AzConfig.arr(p);
        CONFIG.save();
        msg("Pozycja " + which + " ustawiona: " + p.getX() + " " + p.getY() + " " + p.getZ());
    }

    public static void setChestFromCrosshair() {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.player == null || mc.world == null) return;
        HitResult hr = mc.player.raycast(6.0, 1.0f, false);
        if (hr instanceof BlockHitResult b && hr.getType() == HitResult.Type.BLOCK) {
            BlockState s = mc.world.getBlockState(b.getBlockPos());
            if (s.isOf(Blocks.CHEST) || s.isOf(Blocks.TRAPPED_CHEST) || s.isOf(Blocks.BARREL)) {
                CONFIG.chest = AzConfig.arr(b.getBlockPos());
                CONFIG.save();
                BlockPos c = b.getBlockPos();
                msg("Skrzynka ustawiona: " + c.getX() + " " + c.getY() + " " + c.getZ());
                return;
            }
        }
        msg("§cPatrz na skrzynke (max 6 blokow) i sprobuj ponownie.");
    }
}
