package fr.vyral.protostar.remote;

import fr.vyral.protostar.machine.MachineBlockEntity;
import fr.vyral.protostar.network.Cluster;
import fr.vyral.protostar.registry.ModComponents;
import fr.vyral.protostar.registry.ModItems;
import java.util.List;
import java.util.Locale;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/** Every question a tablet asks from afar goes through here, on the server. */
public final class RemoteAccess {
	public static final int RANGE = 128;

	/** Why a machine answers or not. */
	public enum Answer {
		OK, OTHER_DIMENSION, TOO_FAR, NOT_LOADED, GONE, FORBIDDEN, NOT_LINKED;

		private static final Answer[] VALUES = values();

		static Answer byIndex(int index) {
			return VALUES[Math.floorMod(index, VALUES.length)];
		}

		public Component text() {
			return Component.translatable("remote.protostar." + name().toLowerCase(Locale.ROOT));
		}
	}

	private RemoteAccess() {
	}

	public static List<MachineLink> links(ItemStack tablet) {
		return tablet.getOrDefault(ModComponents.MACHINE_LINKS, List.of());
	}

	/** The tablet in the hands of a player, or an empty stack. */
	public static ItemStack heldBy(ServerPlayer player) {
		for (InteractionHand hand : InteractionHand.values()) {
			if (player.getItemInHand(hand).is(ModItems.LINK_TABLET)) {
				return player.getItemInHand(hand);
			}
		}
		return ItemStack.EMPTY;
	}

	/** Whether a player may see and set a machine from where they stand. Never loads a chunk. */
	public static Answer ask(ServerPlayer player, MachineLink link) {
		ServerLevel level = player.level();
		BlockPos pos = link.place().pos();
		if (!links(heldBy(player)).contains(link)) {
			return Answer.NOT_LINKED;
		}
		if (!link.place().dimension().equals(level.dimension())) {
			return Answer.OTHER_DIMENSION;
		}
		if (!player.position().closerThan(Vec3.atCenterOf(pos), RANGE)) {
			return Answer.TOO_FAR;
		}
		if (!Cluster.isPresent(level, pos)) {
			return Answer.NOT_LOADED;
		}
		if (!(level.getBlockEntity(pos) instanceof MachineBlockEntity)) {
			return Answer.GONE;
		}
		return player.isSpectator() || !level.mayInteract(player, pos) ? Answer.FORBIDDEN : Answer.OK;
	}

	/** The machine behind a link, only when the player may reach it. */
	public static @Nullable MachineBlockEntity find(ServerPlayer player, MachineLink link) {
		return ask(player, link) == Answer.OK && player.level().getBlockEntity(link.place().pos()) instanceof MachineBlockEntity machine ? machine : null;
	}
}
