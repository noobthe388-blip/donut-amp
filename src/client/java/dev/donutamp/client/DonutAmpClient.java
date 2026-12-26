package dev.donutamp.client;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.brigadier.arguments.DoubleArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import dev.donutamp.core.AlertController;
import dev.donutamp.core.AlertQueue;
import dev.donutamp.core.AlertRenderer;
import dev.donutamp.core.DonationParser;
import dev.donutamp.core.DonutConfig;
import dev.donutamp.core.DonutService;
import dev.donutamp.core.Tier;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.math.BigDecimal;

public class DonutAmpClient implements ClientModInitializer {
	public static final String MOD_ID = "donutamp";
	private static final Logger LOGGER = LoggerFactory.getLogger("Donut AMP");

	private final McCanvas canvas = new McCanvas();
	private DonutService service;
	private KeyMapping skipKey;
	private KeyMapping settingsKey;
	private boolean openSettings;
	private long lastFrame;

	@Override
	public void onInitializeClient() {
		service = new DonutService(FabricLoader.getInstance().getConfigDir().resolve("donutamp.json"), LOGGER::info);
		service.connect();

		KeyMapping.Category category = KeyMapping.Category.register(Identifier.fromNamespaceAndPath(MOD_ID, "main"));
		skipKey = KeyMappingHelper.registerKeyMapping(new KeyMapping(
				"key.donutamp.skip", InputConstants.Type.KEYBOARD, InputConstants.KEY_K, category));
		settingsKey = KeyMappingHelper.registerKeyMapping(new KeyMapping(
				"key.donutamp.settings", InputConstants.Type.KEYBOARD, InputConstants.KEY_O, category));

		HudElementRegistry.addLast(Identifier.fromNamespaceAndPath(MOD_ID, "alerts"), this::render);
		ClientTickEvents.END_CLIENT_TICK.register(this::tick);
		ClientCommandRegistrationCallback.EVENT.register((dispatcher, context) -> dispatcher.register(commands()));
		ClientLifecycleEvents.CLIENT_STOPPING.register(client -> service.close());
	}

	private void tick(Minecraft client) {
		while (skipKey.consumeClick()) service.controller.skip();
		while (settingsKey.consumeClick()) openSettings = true;
		// Opened here, not inside the command, so closing the chat box does not immediately close it again.
		if (openSettings && client.gui.screen() == null) {
			openSettings = false;
			client.gui.setScreen(new SettingsScreen(service));
		}
	}

	private void render(GuiGraphicsExtractor graphics) {
		Minecraft client = Minecraft.getInstance();
		long now = System.nanoTime();
		double seconds = lastFrame == 0 ? 0 : (now - lastFrame) / 1e9;
		lastFrame = now;
		Screen screen = client.gui.screen();
		// Alerts wait (and keep their place) while the HUD is hidden or a menu is open. Chat is fine.
		if (client.player == null || client.gui.hud.isHidden() || (screen != null && !(screen instanceof ChatScreen))) return;

		DonutConfig cfg = service.config();
		service.controller.advance(seconds, cfg, alert -> play(client, cfg, alert));
		AlertController.Active active = service.controller.active();
		if (active == null) return;
		// Status effect icons sit in the top right corner; move the small alert below them.
		int inset = client.player.getActiveEffects().isEmpty() ? 0 : 52;
		canvas.graphics = graphics;
		AlertRenderer.draw(canvas, active, cfg, inset, skipKey.getTranslatedKeyMessage().getString());
		canvas.graphics = null;
	}

	private void play(Minecraft client, DonutConfig cfg, AlertController.Active alert) {
		if (!cfg.soundsEnabled || cfg.volume <= 0) return;
		String name = switch (alert.tier) {
			case SMALL -> "alert_small";
			case MEDIUM -> "alert_medium";
			case FULLSCREEN -> "alert_mega";
		};
		SoundEvent sound = SoundEvent.createVariableRangeEvent(Identifier.fromNamespaceAndPath(MOD_ID, name));
		client.getSoundManager().play(SimpleSoundInstance.forUI(net.minecraft.core.Holder.direct(sound), 1.0F, (float) cfg.volume));
	}

	private LiteralArgumentBuilder<FabricClientCommandSource> commands() {
		var test = ClientCommands.literal("test");
		for (var preset : new String[] {"small", "medium", "mega"}) {
			Tier tier = preset.equals("small") ? Tier.SMALL : preset.equals("medium") ? Tier.MEDIUM : Tier.FULLSCREEN;
			test.then(ClientCommands.literal(preset)
					.executes(c -> test(c.getSource(), "TestDonor", service.testAmount(tier)))
					.then(ClientCommands.argument("name", StringArgumentType.greedyString())
							.executes(c -> test(c.getSource(), StringArgumentType.getString(c, "name"), service.testAmount(tier)))));
		}
		test.then(ClientCommands.argument("amount", DoubleArgumentType.doubleArg(0.01, 1_000_000))
				.executes(c -> test(c.getSource(), "TestDonor", amount(DoubleArgumentType.getDouble(c, "amount"))))
				.then(ClientCommands.argument("name", StringArgumentType.greedyString())
						.executes(c -> test(c.getSource(), StringArgumentType.getString(c, "name"),
								amount(DoubleArgumentType.getDouble(c, "amount"))))));

		return ClientCommands.literal(MOD_ID)
				.then(test)
				.then(ClientCommands.literal("settings").executes(c -> {
					openSettings = true;
					return 1;
				}))
				.then(ClientCommands.literal("status").executes(c -> say(c.getSource(), service.status())))
				.then(ClientCommands.literal("reload").executes(c -> {
					service.reload();
					return say(c.getSource(), "Settings reloaded.\n" + service.status());
				}))
				.then(ClientCommands.literal("skip").executes(c -> {
					service.controller.skip();
					return 1;
				}))
				.then(ClientCommands.literal("clear").executes(c -> {
					service.queue.clear();
					service.controller.skip();
					return say(c.getSource(), "Cleared all waiting alerts.");
				}));
	}

	private static BigDecimal amount(double value) {
		return DonationParser.amount(BigDecimal.valueOf(value).toPlainString());
	}

	private int test(FabricClientCommandSource source, String name, BigDecimal amount) {
		AlertQueue.Result result = service.test(name, amount);
		return say(source, result == AlertQueue.Result.ACCEPTED
				? "Queued a TEST alert (not a real donation)." : "The alert queue is full.");
	}

	private static int say(FabricClientCommandSource source, String message) {
		source.sendFeedback(Component.literal("[Donut AMP] " + message));
		return 1;
	}
}
