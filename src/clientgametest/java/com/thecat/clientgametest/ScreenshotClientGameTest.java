package com.thecat.clientgametest;

import com.thecat.TheCatMod;
import com.thecat.entity.SpecialCatEntity;
import com.thecat.event.IslandRegistry;
import com.thecat.event.StarterKitHandler;
import com.thecat.logic.IslandSlotBook;
import com.thecat.logic.StarterLayout;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.gui.screens.inventory.BookViewScreen;
import net.minecraft.client.gui.screens.worldselection.WorldCreationUiState;
import net.minecraft.server.level.ServerPlayer;

import java.nio.file.Path;
import java.util.List;
import java.util.UUID;

/**
 * Release screenshots in a real client: creates a singleplayer world with the mod's {@code thecat:skyblock} world
 * preset, lets the real first-join flow build the island, then frames each scene with /tp ... facing and takes a
 * screenshot into {@code build/run/clientGameTest/screenshots/release}. Run with {@code ./gradlew runClientGameTest}.
 */
public class ScreenshotClientGameTest implements FabricClientGameTest {
	private static final int W = 1920, H = 1080;
	private Path dir;
	private ClientGameTestContext ctx;

	@Override
	public void runTest(ClientGameTestContext context) {
		this.ctx = context;
		dir = FabricLoader.getInstance().getGameDir().resolve("screenshots").resolve("release");
		context.getInput().resizeWindow(W, H);
		context.runOnClient(mc -> {
			mc.options.renderDistance().set(12);
			mc.options.pauseOnLostFocus = false;
			mc.options.chatVisibility().set(net.minecraft.world.entity.player.ChatVisiblity.HIDDEN); // no command feedback in shots
		});

		try (TestSingleplayerContext sp = context.worldBuilder()
			.setUseConsistentSettings(false)
			.adjustSettings(this::chooseSkyblock)
			.create()) {
			var server = sp.getServer();
			settle(sp);
			context.waitTicks(100); // first-join island build, entity spawn, chunk sync

			UUID me = server.computeOnServer(s -> s.getPlayerList().getPlayers().getFirst().getUUID());
			IslandSlotBook.Entry e = server.computeOnServer(s -> IslandRegistry.entry(s, me));
			if (e == null) throw new AssertionError("first-join flow did not allocate an island for the player");
			StarterLayout l = StarterKitHandler.layoutOf(e);
			TheCatMod.LOGGER.info("thecat-clientgametest: island origin {} {} {}", l.sx, l.sy, l.sz);

			server.runCommand("gamemode creative Player0");
			server.runCommand("weather clear 100000");
			server.runCommand("time set 12000");
			server.runOnServer(s -> {
				ServerPlayer p = s.getPlayerList().getPlayers().getFirst();
				p.getAbilities().flying = true;
				p.onUpdateAbilities();
			});
			context.runOnClient(mc -> { if (!mc.gui.hud.isHidden()) mc.gui.hud.toggle(); });
			context.waitTicks(20);

			// a) island overview: elevated, south-west of the island looking at its centre.
			tp(sp, l.sx - 22, l.sy + 16, l.sz + 24, "" + l.sx + " " + (l.sy + 1) + " " + l.sz);
			shot(sp, "01-island-overview");
			server.runCommand("time set 1000");
			context.waitTicks(5);
			shot(sp, "01-island-overview-day");
			server.runCommand("time set 12000");

			// b) cat close up (calm aura, collar, name tag).
			freezeCat(sp, true);
			Cat cat = cat(sp);
			tp(sp, cat.x + 2.2, cat.y + 1.2, cat.z + 2.2, cat.x + " " + (cat.y + 0.5) + " " + cat.z);
			context.waitTicks(30);
			shot(sp, "02-cat-closeup");
			// F1 (hidden HUD) also hides name tags, so a second frame with the HUD on shows the 'The Cat' tag.
			context.runOnClient(mc -> mc.gui.hud.toggle());
			context.waitTicks(3);
			shot(sp, "02-cat-closeup-nametag");
			context.runOnClient(mc -> mc.gui.hud.toggle());

			// c) dog pen (closed, looks like dirt), then with its front face opened to show the dog inside.
			StarterLayout.Cell d = l.dog();
			tp(sp, d.x() + 0.5 - 5, d.y() + 3, d.z() + 0.5 + 5, (d.x() + 0.5) + " " + d.y() + " " + (d.z() + 0.5));
			shot(sp, "03-dog-pen");
			server.runCommand("setblock " + d.x() + " " + d.y() + " " + (d.z() + 1) + " air");
			server.runCommand("setblock " + d.x() + " " + (d.y() + 1) + " " + (d.z() + 1) + " air");
			tp(sp, d.x() + 0.5, d.y() + 1.6, d.z() + 3.5, (d.x() + 0.5) + " " + (d.y() + 0.4) + " " + (d.z() + 0.5));
			context.waitTicks(3);
			shot(sp, "03-dog-pen-opened");
			server.runCommand("setblock " + d.x() + " " + d.y() + " " + (d.z() + 1) + " thecat:dog_pen_dirt");
			server.runCommand("setblock " + d.x() + " " + (d.y() + 1) + " " + (d.z() + 1) + " thecat:dog_pen_dirt");

			// d) dog asleep: a second dog on the open grass, sleepTicks merged into its NBT.
			double ax = l.sx + 6.5, az = l.sz + 7.5;
			server.runCommand("summon thecat:hostile_dog " + ax + " " + (l.sy + 1) + " " + az + " {sleepTicks:6000}");
			tp(sp, ax - 2.5, l.sy + 2.6, az + 2.5, ax + " " + (l.sy + 1.3) + " " + az);
			context.waitTicks(60); // lying transition and a few Z particles
			shot(sp, "04-dog-asleep");
			context.waitTicks(15);
			shot(sp, "04-dog-asleep-b");
			server.runCommand("kill @e[type=thecat:hostile_dog,x=" + ax + ",y=" + (l.sy + 1) + ",z=" + az + ",distance=..2]");

			// e) cat emerging: merge the remaining emerge ticks, capture around halfway through the 80.
			cat = cat(sp);
			tp(sp, cat.x - 3.2, cat.y + 1.9, cat.z + 3.2, cat.x + " " + (cat.y + 0.2) + " " + cat.z);
			context.waitTicks(10);
			server.runCommand("data merge entity " + cat.uuid + " {emergeTicks:48}");
			context.waitTicks(4);
			shot(sp, "05-cat-emerging-a");
			context.waitTicks(4);
			shot(sp, "05-cat-emerging");
			context.waitTicks(8);
			shot(sp, "05-cat-emerging-c");
			context.waitTicks(60);

			// f) hostile cat.
			server.runCommand("data merge entity " + cat.uuid + " {hostileUntilDay:100000L}");
			context.waitTicks(40);
			cat = cat(sp);
			tp(sp, cat.x + 2.4, cat.y + 1.3, cat.z + 2.4, cat.x + " " + (cat.y + 0.5) + " " + cat.z);
			context.waitTicks(20);
			shot(sp, "06-cat-hostile");
			server.runCommand("data merge entity " + cat.uuid + " {hostileUntilDay:0L}");
			freezeCat(sp, false);

			// g) guide book open on screen (the same stack the starter chest holds).
			BookViewScreen bookScreen = context.computeOnClient(mc -> new BookViewScreen(BookViewScreen.BookAccess.fromItem(StarterKitHandler.guideBook())));
			context.setScreen(() -> bookScreen);
			context.waitTicks(10);
			shot(sp, "07-guide-book");
			for (int page = 1; page < 4; page++) {
				int pg = page;
				context.runOnClient(mc -> bookScreen.setPage(pg));
				context.waitTicks(3);
				shot(sp, "07-guide-book-page" + (page + 1));
			}
			context.setScreen(() -> null);
			context.waitTicks(5);

			// h) neighbours: a second island built by the mod's per-player slot routine for a fresh owner UUID.
			IslandSlotBook.Entry n = server.computeOnServer(s -> {
				IslandSlotBook book = IslandRegistry.book(s);
				var start = StarterKitHandler.startIsland(s.overworld(), UUID.randomUUID(), book,
					b -> IslandRegistry.save(s, b), s.overworld().getRespawnData().pos(), 0F);
				return start.entry();
			});
			TheCatMod.LOGGER.info("thecat-clientgametest: neighbour island slot {} at {} {} {}", n.slot(), n.x(), n.y(), n.z());
			double mx = (l.sx + n.x()) / 2.0, mz = (l.sz + n.z()) / 2.0;
			double dx = n.x() - l.sx, dz = n.z() - l.sz, len = Math.max(1, Math.hypot(dx, dz));
			// stand off to the side of the line between the islands, high up, looking at the gap
			tp(sp, mx - dz / len * 40, l.sy + 22, mz + dx / len * 40, mx + " " + (l.sy - 4) + " " + mz);
			context.waitTicks(200);
			shot(sp, "08-skyblock-neighbours");
		}
	}

	/**
	 * Chunk render wait with a short timeout: in the void skyblock world waitForChunksRender never completes (observed:
	 * timed out after 60 s on the first run), so a timeout is logged and a fixed tick wait is used instead.
	 */
	private void settle(TestSingleplayerContext sp) {
		try {
			sp.getConnection().waitForChunksRender(false, 100);
		} catch (AssertionError e) {
			TheCatMod.LOGGER.warn("thecat-clientgametest: waitForChunksRender timed out (void world); continuing after a tick wait");
			ctx.waitTicks(20);
		}
	}

	private record Cat(String uuid, double x, double y, double z) {}

	private Cat cat(TestSingleplayerContext sp) {
		return sp.getServer().computeOnServer(s -> {
			List<? extends SpecialCatEntity> cats = s.overworld().getEntities(TheCatMod.SPECIAL_CAT, c -> true);
			if (cats.isEmpty()) throw new AssertionError("no special cat in the world");
			SpecialCatEntity c = cats.getFirst();
			return new Cat(c.getStringUUID(), c.getX(), c.getY(), c.getZ());
		});
	}

	/** Keeps the cat in place for framing (ordered to sit off; NoAI only while framing). */
	private void freezeCat(TestSingleplayerContext sp, boolean frozen) {
		sp.getServer().runOnServer(s -> {
			for (SpecialCatEntity c : s.overworld().getEntities(TheCatMod.SPECIAL_CAT, x -> true)) c.setNoAi(frozen);
		});
	}

	private void tp(TestSingleplayerContext sp, double x, double y, double z, String facing) {
		sp.getServer().runCommand("tp Player0 " + x + " " + y + " " + z + " facing " + facing);
		sp.getServer().runOnServer(s -> { // keep the camera player hovering (flying is lost after the book screen / long waits)
			ServerPlayer p = s.getPlayerList().getPlayers().getFirst();
			p.getAbilities().mayfly = true;
			p.getAbilities().flying = true;
			p.onUpdateAbilities();
			p.setNoGravity(true);
		});
		ctx.waitTicks(5);
		settle(sp);
		ctx.waitTicks(10);
	}

	private void shot(TestSingleplayerContext sp, String name) {
		Path p = ctx.takeScreenshot(TestScreenshotOptions.of(name).disableCounterPrefix().withSize(W, H).withDestinationDir(dir));
		TheCatMod.LOGGER.info("thecat-clientgametest: screenshot {}", p);
	}

	private void chooseSkyblock(WorldCreationUiState s) {
		var entry = s.getNormalPresetList().stream()
			.filter(t -> t.preset().unwrapKey().map(k -> k.identifier().toString().equals("thecat:skyblock")).orElse(false))
			.findFirst()
			.or(() -> s.getAltPresetList().stream()
				.filter(t -> t.preset().unwrapKey().map(k -> k.identifier().toString().equals("thecat:skyblock")).orElse(false))
				.findFirst())
			.orElseThrow(() -> new AssertionError("thecat:skyblock world preset not offered by the world creation screen"));
		s.setWorldType(entry);
		s.setGameMode(WorldCreationUiState.SelectedGameMode.CREATIVE);
	}
}
