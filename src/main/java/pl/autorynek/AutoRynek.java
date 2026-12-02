package pl.autorynek;

import com.mojang.brigadier.CommandDispatcher;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandManager;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.minecraft.client.MinecraftClient;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenKeyboardEvents;
import net.minecraft.client.gui.screen.ingame.HandledScreen;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import org.lwjgl.glfw.GLFW;

public class AutoRynek implements ClientModInitializer {
    public static Bot bot;

    @Override
    public void onInitializeClient() {
        bot = new Bot();

        KeyBinding toggle = KeyBindingHelper.registerKeyBinding(new KeyBinding(
            "key.autorynek.toggle", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_G, "key.categories.autorynek"));

        KeyBinding guiKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
            "key.autorynek.gui", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_RIGHT_SHIFT, "key.categories.autorynek"));

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            while (toggle.wasPressed()) bot.set(!bot.on);
            while (guiKey.wasPressed()) bot.openGui = true;
            bot.tick();
            if (bot.openGui) {
                bot.openGui = false;
                client.setScreen(new Gui(bot));
            }
        });

        HudRenderCallback.EVENT.register((ctx, tickCounter) -> {
            if (bot.cfg.hud && bot.on) {
                MinecraftClient mc = MinecraftClient.getInstance();
                ctx.drawTextWithShadow(mc.textRenderer, bot.hudLine(), 6, 6, 0xFFFFFFFF);
            }
        });

        ClientReceiveMessageEvents.GAME.register(bot::onMessage);
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> bot.onDisconnect());
        ClientPlayConnectionEvents.JOIN.register((handler, sender, client) -> bot.onJoin());

        // F8 w otwartym oknie (np. rynek) = zrzut do pliku autorynek_dump.txt
        ScreenEvents.AFTER_INIT.register((client, screen, w, h) -> {
            if (screen instanceof HandledScreen<?>) {
                ScreenKeyboardEvents.afterKeyPress(screen).register((s, key, scancode, mods) -> {
                    if (key == GLFW.GLFW_KEY_F8) bot.dump();
                });
            }
        });

        ClientCommandRegistrationCallback.EVENT.register((dispatcher, registry) -> register(dispatcher));
    }

    private static void register(CommandDispatcher<FabricClientCommandSource> d) {
        d.register(ClientCommandManager.literal("ar")
            .then(ClientCommandManager.literal("on").executes(c -> { bot.set(true); return 1; }))
            .then(ClientCommandManager.literal("off").executes(c -> { bot.set(false); return 1; }))
            .then(ClientCommandManager.literal("status").executes(c -> { bot.say(bot.statusText()); return 1; }))
            .then(ClientCommandManager.literal("stats").executes(c -> { bot.say(bot.statsText()); return 1; }))
            .then(ClientCommandManager.literal("reset").executes(c -> { bot.resetStats(); bot.say("Statystyki wyzerowane."); return 1; }))
            .then(ClientCommandManager.literal("reload").executes(c -> { bot.reload(); bot.say("Config wczytany ponownie."); return 1; }))
            .then(ClientCommandManager.literal("gui").executes(c -> { bot.openGui = true; return 1; }))
            .then(ClientCommandManager.literal("dump").executes(c -> { bot.dump(); return 1; }))
            .then(ClientCommandManager.literal("log").executes(c -> {
                bot.logChat = !bot.logChat;
                bot.say("Zapis czatu do autorynek_chat.log: " + (bot.logChat ? "WLACZONY" : "wylaczony"));
                return 1;
            }))
            .executes(c -> {
                bot.say("/ar gui | on | off | status | stats | reset | reload | dump | log   (G = wlacz/wylacz, Prawy Shift = GUI, F8 w oknie = zrzut)");
                return 1;
            }));
    }
}
