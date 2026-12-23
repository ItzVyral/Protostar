package fr.vyral.protostar.story;

import com.mojang.serialization.JsonOps;
import com.google.gson.JsonObject;
import fr.vyral.protostar.Protostar;
import fr.vyral.protostar.config.ProtostarConfig;
import fr.vyral.protostar.gate.Panorama;
import fr.vyral.protostar.progress.ModCriteria;
import java.lang.reflect.Field;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;

/** What is kept of each player: small, once, and nothing when they do not want it. */
public class MemoryGameTest {
	@GameTest
	public void aPictureAlwaysFits(GameTestHelper helper) {
		byte[] calm = new byte[Panorama.WIDTH * Panorama.HEIGHT];
		Arrays.fill(calm, calm.length / 2, calm.length, (byte) 41);
		helper.assertTrue(Arrays.equals(Memory.unpack(Memory.pack(calm)), calm), "a simple land loses nothing");
		byte[] noise = new byte[calm.length];
		new Random(7).nextBytes(noise);
		byte[] packed = Memory.pack(noise);
		helper.assertTrue(packed.length <= Memory.MOST_BYTES, "the worst land weighs " + packed.length + " bytes");
		helper.assertTrue(Memory.unpack(packed).length == noise.length, "and can still be read");
		helper.assertTrue(Memory.unpack(new byte[] {1, 2, 3}).length == 0, "a broken picture is no picture");
		helper.succeed();
	}

	@GameTest
	public void theAlbumComesBackFromTheSave(GameTestHelper helper) {
		Memory memory = new Memory(12, "minecraft:overworld", new BlockPos(1, 2, 3), 27, List.of(new Memory.Figure(new UUID(1, 2), "Ada", 1, 0, -2, 90, "standing")), Memory.pack(new byte[Panorama.WIDTH * Panorama.HEIGHT]), 1, 2, 3);
		Memories.Album album = new Memories.Album(Map.of(Moment.FLIGHT, memory), 5);
		JsonObject saved = Memories.Album.CODEC.encodeStart(JsonOps.INSTANCE, album).getOrThrow().getAsJsonObject();
		JsonObject moments = saved.getAsJsonObject("moments");
		moments.add("from_another_version", moments.get("flight"));
		Memories.Album read = Memories.Album.CODEC.parse(JsonOps.INSTANCE, saved).getOrThrow();
		Memory back = read.kept().get(Moment.FLIGHT);
		helper.assertTrue(read.creepers() == 5 && read.kept().size() == 1 && back.number() == 27 && back.day() == 12 && back.figures().equals(memory.figures()) && Arrays.equals(back.picture(), memory.picture()), "the album changed on its way: " + saved);
		helper.succeed();
	}

	@GameTest(maxTicks = 1800)
	public void aMomentIsKeptOnceWithItsPicture(GameTestHelper helper) {
		ChunkPos here = ChunkPos.containing(helper.absolutePos(BlockPos.ZERO));
		helper.getLevel().getChunkSource().addTicketWithRadius(TicketType.DRAGON, here, 6);
		ServerPlayer player = join(helper, 2);
		ServerPlayer friend = join(helper, 4);
		ModCriteria.MACHINE_EVENT.trigger(player, "firebox_hot");
		ModCriteria.MACHINE_EVENT.trigger(player, "creeper_thrown");
		ModCriteria.MACHINE_EVENT.trigger(player, "creeper_thrown");
		helper.assertTrue(Memories.of(player).kept().containsKey(Moment.ARRIVAL), "the first arrival is a moment");
		helper.assertTrue(Memories.of(player).creepers() == 2, "every creeper counts");
		Memories.first(player);
		helper.succeedWhen(() -> {
			for (Moment moment : List.of(Moment.GENERATOR, Moment.CREEPER)) {
				helper.assertTrue(Memories.of(player).kept().get(moment).unpacked().length == Panorama.WIDTH * Panorama.HEIGHT, "no picture yet of " + moment.id());
			}
			Memory first = Memories.of(player).kept().get(Moment.GENERATOR);
			helper.assertTrue(first.figures().size() == 1 && first.figures().getFirst().name().equals(friend.getGameProfile().name()), "the friend should be on the picture");
			byte[] picture = first.unpacked();
			helper.assertTrue(picture[picture.length - 1] != 0, "the ground is under the feet");
			ModCriteria.MACHINE_EVENT.trigger(player, "firebox_hot");
			helper.assertTrue(Memories.of(player).kept().get(Moment.GENERATOR) == first, "a first time only happens once");
			helper.assertTrue(!Memories.of(friend).kept().containsKey(Moment.GENERATOR), "what somebody lived is not kept for the others");
			helper.getLevel().getServer().getPlayerList().remove(player);
			helper.getLevel().getServer().getPlayerList().remove(friend);
			helper.getLevel().getChunkSource().removeTicketWithRadius(TicketType.DRAGON, here, 6);
		});
	}

	@GameTest
	public void nothingIsKeptWithoutTheOption(GameTestHelper helper) {
		option(false);
		try {
			ServerPlayer player = join(helper, 2);
			ModCriteria.MACHINE_EVENT.trigger(player, "firebox_hot");
			ModCriteria.MACHINE_EVENT.trigger(player, "creeper_thrown");
			helper.assertTrue(Memories.of(player).equals(Memories.Album.EMPTY), "something was kept: " + Memories.of(player).kept().keySet());
			helper.getLevel().getServer().getPlayerList().remove(player);
		} finally {
			option(true);
		}
		helper.succeed();
	}

	@GameTest
	public void drawingCostsAlmostNothing(GameTestHelper helper) {
		Panorama panorama = null;
		long worst = 0;
		long total = 0;
		int ticks = 0;
		for (int turn = 0; turn < 4; turn++) {
			panorama = new Panorama(helper.getLevel(), Vec3.atCenterOf(helper.absolutePos(new BlockPos(2, 6, 2))), (pos, state, eye) -> false);
			total = 0;
			worst = 0;
			ticks = 0;
			boolean finished = false;
			while (!finished) {
				long before = System.nanoTime();
				finished = panorama.draw(Panorama.RAYS);
				long spent = System.nanoTime() - before;
				worst = Math.max(worst, spent);
				total += spent;
				ticks++;
			}
		}
		Protostar.LOGGER.info("Benchmark, one memory: {} ticks, {} ms each, {} ms for the worst one, {} bytes", ticks, String.format("%.3f", total / 1e6 / ticks), String.format("%.3f", worst / 1e6), Memory.pack(panorama.picture()).length);
		helper.assertTrue(total / 1e6 / ticks < 1, "a picture should cost less than a millisecond a tick");
		helper.succeed();
	}

	private static ServerPlayer join(GameTestHelper helper, int x) {
		ServerPlayer player = helper.makeMockServerPlayerInLevel();
		player.setGameMode(GameType.CREATIVE);
		BlockPos place = helper.absolutePos(new BlockPos(x, 2, 2));
		player.snapTo(place.getX() + 0.5, place.getY(), place.getZ() + 0.5);
		return player;
	}

	private static void option(boolean wanted) {
		try {
			Field field = ProtostarConfig.class.getDeclaredField("memories");
			field.setAccessible(true);
			field.set(ProtostarConfig.get(), wanted);
		} catch (ReflectiveOperationException e) {
			throw new AssertionError(e);
		}
	}
}
