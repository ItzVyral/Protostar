package fr.vyral.protostar.gadget;

import fr.vyral.protostar.registry.ModComponents;
import fr.vyral.protostar.registry.ModItems;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.game.ServerboundPlayerLoadedPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

/**
 * A survival player with a jetpack, flown within one server tick. Each step does what the client does with its
 * keys, then what the server does with the movement it receives.
 */
final class Pilot implements AutoCloseable {
	static final long FULL = JetpackItem.CAPACITY;

	final ServerPlayer player;
	private final double floor;
	private double speed;
	private float spool;

	Pilot(GameTestHelper helper, double height, long fuel, boolean hovering) {
		for (int x = 0; x <= 4; x++) {
			for (int z = 0; z <= 4; z++) {
				helper.setBlock(x, 1, z, Blocks.STONE);
			}
		}
		CommonListenerCookie cookie = CommonListenerCookie.createInitial(new com.mojang.authlib.GameProfile(java.util.UUID.randomUUID(), "test-pilot"), false);
		player = new ServerPlayer(helper.getLevel().getServer(), helper.getLevel(), cookie.gameProfile(), cookie.clientInformation());
		Connection connection = new Connection(PacketFlow.SERVERBOUND);
		new io.netty.channel.embedded.EmbeddedChannel(connection);
		helper.getLevel().getServer().getPlayerList().placeNewPlayer(connection, player, cookie);
		player.setGameMode(GameType.SURVIVAL);
		player.connection.handleAcceptPlayerLoad(new ServerboundPlayerLoadedPacket());
		Vec3 ground = Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(2, 2, 2)));
		floor = ground.y;
		player.setPos(ground.x, floor + height, ground.z);
		player.setOnGroundWithMovement(height == 0, Vec3.ZERO);
		ItemStack jetpack = new ItemStack(ModItems.JETPACK);
		jetpack.set(ModComponents.JETPACK, new JetpackState(fuel, hovering, false));
		player.setItemSlot(EquipmentSlot.CHEST, jetpack);
	}

	double height() {
		return player.getY() - floor;
	}

	double speed() {
		return speed;
	}

	long fuel() {
		return JetpackItem.state(JetpackItem.wornBy(player)).fuel();
	}

	/** Same physics as the client. Returns what the engine did during this step. */
	JetpackFlight.Mode step(boolean jump, boolean sneak) {
		JetpackFlight.Mode mode = JetpackFlight.mode(player, JetpackItem.wornBy(player), jump);
		spool = Math.clamp(spool + (mode == JetpackFlight.Mode.OFF ? -0.12F : 0.14F), 0F, 1F);
		if (mode == JetpackFlight.Mode.THRUST) {
			speed = Math.min(0.62, speed + 0.06 + 0.09 * spool);
		} else if (mode == JetpackFlight.Mode.HOVER) {
			double beforeGravity = speed / 0.98 + 0.08;
			double settling = speed + (beforeGravity - speed) * spool;
			speed = settling + ((sneak ? -0.28 : 0) - settling) * 0.3 * spool;
		}
		boolean landed = speed <= 0 && height() + speed <= 0;
		Vec3 movement = new Vec3(0, landed ? -height() : speed, 0);
		player.tickCount++;
		player.setPos(player.getX(), player.getY() + movement.y, player.getZ());
		player.setLastClientInput(new Input(false, false, false, false, jump, sneak, false));
		player.setOnGroundWithMovement(landed, movement);
		player.updateFallDistanceAndCheckFallDamageForClientControlledEntity(movement, landed);
		player.setKnownMovement(movement);
		if (movement.y > 0) {
			player.resetFallDistance();
		}
		speed = ((landed ? 0 : speed) - 0.08) * 0.98;
		JetpackFlight.tick(player);
		return mode;
	}

	@Override
	public void close() {
		player.level().getServer().getPlayerList().remove(player);
	}
}
