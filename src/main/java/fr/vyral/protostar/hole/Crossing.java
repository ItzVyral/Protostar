package fr.vyral.protostar.hole;

import fr.vyral.protostar.progress.ModCriteria;
import fr.vyral.protostar.star.StarPayloads;
import java.util.Optional;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.LodestoneTracker;
import net.minecraft.world.level.portal.TeleportTransition;
import net.minecraft.world.phys.Vec3;

/** What lives goes through a hole. A player comes out of the white one, unhurt, floating down on the ash, with a compass that shows the way home. */
public final class Crossing {
	/** Below the middle of the white hole, so that it is the first thing they see when they look up. */
	private static final double BELOW = 9;
	private static final int FLOATS = 500;

	private Crossing() {
	}

	/** @return whether they are gone */
	public static boolean through(ServerPlayer player, Aphelia.Mouth mouth) {
		ServerLevel there = player.level().getServer().overworld();
		WhiteHoles.prepare(there.getServer(), mouth);
		Vec3 exit = Aphelia.exit(Aphelia.of(there.getServer()).settle(there.getServer()), mouth.slot()).subtract(0, BELOW, 0);
		player.stopRiding();
		ServerPlayNetworking.send(player, new StarPayloads.Iris(true));
		if (player.teleport(new TeleportTransition(there, exit, Vec3.ZERO, player.getYRot(), -50, TeleportTransition.DO_NOTHING)) == null) {
			return false;
		}
		player.resetFallDistance();
		player.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, FLOATS, 0, false, false));
		mouth.origin().ifPresent(origin -> guide(player, origin));
		ModCriteria.MACHINE_EVENT.trigger(player, "hole_plunge");
		return true;
	}

	/** Only one: whoever goes back and forth does not fill their bag with them. */
	private static void guide(ServerPlayer player, GlobalPos home) {
		LodestoneTracker way = new LodestoneTracker(Optional.of(home), false);
		if (!player.getInventory().contains(stack -> way.equals(stack.get(DataComponents.LODESTONE_TRACKER)))) {
			player.getInventory().placeItemBackInInventory(compass(home, "item.protostar.compass_home"), net.minecraft.util.Prediction.SERVER_ONLY);
		}
	}

	static ItemStack compass(GlobalPos to, String name) {
		ItemStack compass = new ItemStack(Items.COMPASS);
		compass.set(DataComponents.LODESTONE_TRACKER, new LodestoneTracker(Optional.of(to), false));
		compass.set(DataComponents.ITEM_NAME, Component.translatable(name));
		return compass;
	}

	static ItemStack compassToAphelia(ServerLevel level) {
		BlockPos middle = Aphelia.of(level.getServer()).settle(level.getServer());
		return compass(GlobalPos.of(level.getServer().overworld().dimension(), middle), "item.protostar.compass_aphelia");
	}
}
