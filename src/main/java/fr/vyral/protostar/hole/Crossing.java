package fr.vyral.protostar.hole;

import fr.vyral.protostar.Protostar;
import fr.vyral.protostar.aphelia.Aphelion;
import fr.vyral.protostar.aphelia.Rift;
import fr.vyral.protostar.gate.GateCrossing;
import fr.vyral.protostar.progress.ModCriteria;
import fr.vyral.protostar.star.StarPayloads;
import fr.vyral.protostar.star.Survivors;
import java.util.List;
import java.util.Optional;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Prediction;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.LodestoneTracker;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/** What lives goes through a hole. A player comes out over the Wound, unhurt, floating down on the ash, with a compass that shows the only way out. */
public final class Crossing {
	/** By which hole or scar somebody came: that is where the Rift gives them back. */
	public static final AttachmentType<GlobalPos> CAME_BY = AttachmentRegistry.create(Protostar.id("came_by"), builder -> builder.persistent(GlobalPos.CODEC));
	/** Below the middle of the white hole, so that it is the first thing they see when they look up. */
	private static final double BELOW = 9;
	private static final int FLOATS = 500;
	private static final int MERCY = 300;
	private static final double SAFE_FALL = 3;

	private Crossing() {
	}

	static void initialize() {
		ServerPlayConnectionEvents.JOIN.register((listener, sender, server) -> welcome(listener.player));
	}

	/** They left the game with their feet on the ground, and that ground has been eaten since: they come down slowly instead of dying in the bowl. */
	static void welcome(ServerPlayer player) {
		if (!player.onGround() || player.isSpectator() || player.isPassenger()) {
			return;
		}
		ServerLevel level = player.level();
		if (BlockPos.betweenClosedStream(player.getBoundingBox().deflate(1.0E-3).expandTowards(0, -SAFE_FALL, 0)).allMatch(pos -> level.getBlockState(pos).getCollisionShape(level, pos).isEmpty())) {
			Survivors.protect(level, player, MERCY);
			player.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, FLOATS, 0, false, false));
		}
	}

	/** @return whether they are gone */
	public static boolean through(ServerPlayer player, Aphelia.Mouth mouth) {
		return through(player, mouth, mouth.origin().orElse(null));
	}

	/** With those who ride with them, and the animals that follow. @param mouth null once it has closed: the scar still leads to the same place. @param from where they come from */
	static boolean through(ServerPlayer player, Aphelia.@Nullable Mouth mouth, @Nullable GlobalPos from) {
		ServerLevel there = Aphelion.level(player.level().getServer());
		if (there == null) {
			return false;
		}
		Vec3 exit = Aphelia.exit(mouth == null ? 0 : mouth.slot()).subtract(0, BELOW, 0);
		// Something may have been built, or given back, right under it, or close enough to touch a shoulder.
		double free = exit.y;
		for (BlockPos column : BlockPos.betweenClosed(BlockPos.containing(exit).offset(-1, 0, -1), BlockPos.containing(exit).offset(1, 0, 1))) {
			there.getChunk(column.getX() >> 4, column.getZ() >> 4);
			free = Math.max(free, there.getHeight(Heightmap.Types.MOTION_BLOCKING, column.getX(), column.getZ()) + 2);
		}
		exit = new Vec3(exit.x, free, exit.z);
		List<Entity> travellers = GateCrossing.bring(player, there, exit, player.getYRot(), -50);
		Survivors.protectAll(there, travellers, MERCY);
		for (Entity traveller : travellers) {
			if (traveller instanceof LivingEntity living) {
				living.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, FLOATS, 0, false, false));
			}
			if (traveller instanceof ServerPlayer arrived) {
				arrived(arrived, there, from);
			}
		}
		return !travellers.isEmpty();
	}

	private static void arrived(ServerPlayer player, ServerLevel there, @Nullable GlobalPos from) {
		ServerPlayNetworking.send(player, new StarPayloads.Iris(true));
		if (from != null && !from.dimension().equals(Aphelion.LEVEL)) {
			player.setAttached(CAME_BY, from);
		}
		guide(player, GlobalPos.of(Aphelion.LEVEL, Rift.foot(there)));
		player.sendOverlayMessage(Component.translatable("message.protostar.aphelia_arrived"));
		ModCriteria.MACHINE_EVENT.trigger(player, "hole_plunge");
	}

	/** Only one: whoever goes back and forth does not fill their bag with them. */
	private static void guide(ServerPlayer player, GlobalPos rift) {
		LodestoneTracker way = new LodestoneTracker(Optional.of(rift), false);
		if (!player.getInventory().contains(stack -> way.equals(stack.get(DataComponents.LODESTONE_TRACKER)))) {
			ItemStack compass = new ItemStack(Items.COMPASS);
			compass.set(DataComponents.LODESTONE_TRACKER, way);
			compass.set(DataComponents.ITEM_NAME, Component.translatable("item.protostar.compass_rift"));
			player.getInventory().placeItemBackInInventory(compass, Prediction.SERVER_ONLY);
		}
	}
}
