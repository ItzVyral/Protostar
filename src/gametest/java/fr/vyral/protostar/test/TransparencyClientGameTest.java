package fr.vyral.protostar.test;

import fr.vyral.protostar.gadget.GravityGloveItem;
import fr.vyral.protostar.gadget.PlasmaLanceItem;
import fr.vyral.protostar.machine.PlasmaChamberBlockEntity;
import fr.vyral.protostar.registry.ModBlocks;
import io.netty.channel.embedded.EmbeddedChannel;
import java.util.UUID;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.core.BlockPos;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;

/**
 * Every light of the mod with the game's option "Improved transparency". What is see-through then takes another way,
 * and a kind of drawing that is not ready for it stops the game.
 */
@SuppressWarnings("UnstableApiUsage")
public class TransparencyClientGameTest implements FabricClientGameTest {
	private static final BlockPos CHAMBER = new BlockPos(0, -59, 8);

	@Override
	public void runTest(ClientGameTestContext context) {
		ProtostarClientGameTest.useFrench(context);
		context.getInput().resizeWindow(1280, 720);
		try (TestSingleplayerContext game = context.worldBuilder().create()) {
			TestServerContext server = game.getServer();
			server.runCommand("gamerule advance_time false");
			server.runCommand("gamerule spawn_mobs false");
			server.runCommand("time set 13500");
			server.runCommand("gamemode spectator @a");
			ProtostarClientGameTest.view(context, server, "0.5 -59.2 0.5 0 6");
			game.getConnection().waitForChunksRender();
			build(server);
			context.runOnClient(client -> client.options.fov().set(70));
			for (boolean improved : new boolean[] {false, true}) {
				context.runOnClient(client -> client.options.improvedTransparency().set(improved));
				String suffix = improved ? "-improved" : "-ordinary";
				hold(context, server, 8_800, 0, 40);
				shot(context, "transparency-hot" + suffix);
				hold(context, server, 11_400, 0.7F, 30);
				shot(context, "transparency-alarm" + suffix);
			}
			// The accident, its wave and the ghosts of the panes that flew away.
			hold(context, server, 11_400, 0.999F, 4);
			context.waitTicks(8);
			shot(context, "transparency-burst-improved");
			context.waitTicks(40);
			shot(context, "transparency-ghosts-improved");
			context.runOnClient(client -> client.options.improvedTransparency().set(false));
			server.runOnServer(running -> java.util.List.copyOf(running.getPlayerList().getPlayers()).stream().filter(player -> !player.isSpectator()).forEach(running.getPlayerList()::remove));
			context.waitTicks(5);
		}
	}

	private static void build(TestServerContext server) {
		server.runCommand("fill -7 -60 7 -5 -56 7 minecraft:stone_bricks");
		server.runCommand("summon minecraft:creeper 7.5 -60 6.5 {NoAI:1b}");
		server.runOnServer(running -> {
			ChamberKit.fill(ChamberKit.build(running.overworld(), CHAMBER, ModBlocks.WATER_JACKET, ModBlocks.RADIATOR, ModBlocks.THERMOPILE));
			neighbour(running, "Lancier", 14, PlasmaLanceItem.charged(), -5.5, 3.5, 0);
			neighbour(running, "Gantier", 15, GravityGloveItem.charged(), 4.5, 3.5, -45);
		});
	}

	/** Somebody else in the world, already firing. */
	private static ServerPlayer neighbour(MinecraftServer running, String name, int number, ItemStack gadget, double x, double z, float yaw) {
		CommonListenerCookie cookie = CommonListenerCookie.createInitial(new com.mojang.authlib.GameProfile(new UUID(0, number), name), false);
		ServerPlayer player = new ServerPlayer(running, running.overworld(), cookie.gameProfile(), cookie.clientInformation());
		player.setItemInHand(InteractionHand.MAIN_HAND, gadget);
		Connection connection = new Connection(PacketFlow.SERVERBOUND);
		new EmbeddedChannel(connection);
		running.getPlayerList().placeNewPlayer(connection, player, cookie);
		player.setGameMode(GameType.CREATIVE);
		player.snapTo(x, -60, z, yaw, 0);
		player.setYHeadRot(yaw);
		player.startUsingItem(InteractionHand.MAIN_HAND);
		return player;
	}

	/** Keeps the chamber at one temperature, and the neighbours at work: a lance locks itself after seven seconds. */
	private static void hold(ClientGameTestContext context, TestServerContext server, float kelvin, float strain, int ticks) {
		for (int tick = 0; tick < ticks; tick += 2) {
			server.runOnServer(running -> {
				PlasmaChamberBlockEntity chamber = (PlasmaChamberBlockEntity) running.overworld().getBlockEntity(CHAMBER);
				chamber.setLever(4);
				chamber.setKelvin(kelvin);
				chamber.setStrain(strain);
				for (ServerPlayer player : running.getPlayerList().getPlayers()) {
					if (!player.isSpectator() && !player.isUsingItem()) {
						player.setItemInHand(InteractionHand.MAIN_HAND, player.getX() < 0 ? PlasmaLanceItem.charged() : GravityGloveItem.charged());
						player.startUsingItem(InteractionHand.MAIN_HAND);
					}
				}
			});
			context.waitTicks(2);
		}
	}

	private static void shot(ClientGameTestContext context, String name) {
		context.runOnClient(client -> {
			client.gui.toastManager().clear();
			client.gui.hud.getChat().clearMessages(false);
		});
		context.waitTicks(1);
		ProtostarClientGameTest.shot(context, name);
	}
}
