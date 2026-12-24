package fr.vyral.protostar.star;

import fr.vyral.protostar.registry.ModItems;
import fr.vyral.protostar.registry.ModSounds;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

/** The shards that the upper jet of a quasar throws, one for each minute: they fall around the dome like shooting stars, and wait for ever. */
public final class QuasarShards {
	/** From the anchor: over the crown of the dome, then where they land, outside of it. */
	private static final double THROWN_FROM = 128;
	private static final double LEAST_AWAY = 64;
	private static final double MOST_AWAY = 82;
	private static final int FLIGHT = 90;
	private static final double DEEP = 8;
	private static final double GRAVITY = 0.04;
	private static final double DRAG = 0.98;
	private static final int TRIES = 24;
	private static final List<ItemEntity> FALLING = new ArrayList<>();

	private QuasarShards() {
	}

	public static void initialize() {
		ServerEntityEvents.ENTITY_LOAD.register((entity, level) -> {
			if (entity instanceof ItemEntity item && item.getItem().is(ModItems.QUASAR_SHARD)) {
				item.setGlowingTag(true);
				item.setUnlimitedLifetime();
			}
		});
		ServerTickEvents.END_LEVEL_TICK.register(level -> FALLING.removeIf(shard -> shard.level() == level && !shine(level, shard)));
		ServerLifecycleEvents.SERVER_STOPPED.register(server -> FALLING.clear());
	}

	/** @return whether it still falls */
	private static boolean shine(ServerLevel level, ItemEntity shard) {
		if (shard.isRemoved()) {
			return false;
		}
		if (shard.getY() < level.getMinY() + 2) {
			// Over nothing at all, it stays there.
			shard.setNoGravity(true);
			shard.setDeltaMovement(Vec3.ZERO);
			shard.setPos(shard.getX(), level.getMinY() + 2, shard.getZ());
			return false;
		}
		level.sendParticles(ParticleTypes.END_ROD, true, true, shard.getX(), shard.getY() + 0.2, shard.getZ(), 3, 0.1, 0.1, 0.1, 0.01);
		level.sendParticles(ParticleTypes.ELECTRIC_SPARK, true, true, shard.getX(), shard.getY() + 0.2, shard.getZ(), 4, 0.25, 0.25, 0.25, 0.05);
		if (!shard.onGround()) {
			return true;
		}
		level.playSound(null, shard.blockPosition(), ModSounds.STAR_NOTE, SoundSource.BLOCKS, 4, 0.7F);
		level.sendParticles(ParticleTypes.END_ROD, true, true, shard.getX(), shard.getY() + 0.3, shard.getZ(), 40, 0.3, 0.2, 0.3, 0.12);
		return false;
	}

	/** On solid ground if there is any around. Otherwise it waits in the air, where it can be seen. */
	public static ItemEntity launch(ServerLevel level, BlockPos anchor) {
		RandomSource random = level.getRandom();
		Vec3 from = Vec3.atBottomCenterOf(anchor).add(0, THROWN_FROM, 0);
		Vec3 to = null;
		for (int tries = 0; tries < TRIES && to == null; tries++) {
			double angle = random.nextDouble() * Math.PI * 2;
			double away = LEAST_AWAY + random.nextDouble() * (MOST_AWAY - LEAST_AWAY);
			BlockPos place = anchor.offset((int) Math.round(Math.cos(angle) * away), 0, (int) Math.round(Math.sin(angle) * away));
			int ground = level.getHeight(Heightmap.Types.MOTION_BLOCKING, place.getX(), place.getZ());
			to = level.hasChunkAt(place) && ground > level.getMinY() ? new Vec3(place.getX() + 0.5, ground, place.getZ() + 0.5) : null;
		}
		to = to == null ? Vec3.atBottomCenterOf(anchor).add(LEAST_AWAY, 0, 0) : to;
		// Over a valley it still flies as if the ground were at the feet of the dome: a steeper fall would end on a walkway.
		to = new Vec3(to.x, Math.max(to.y, anchor.getY() - DEEP), to.z);
		double carried = (1 - Math.pow(DRAG, FLIGHT)) / (1 - DRAG);
		double fallen = 0;
		double speed = 0;
		for (int tick = 0; tick < FLIGHT; tick++) {
			speed = (speed - GRAVITY) * DRAG;
			fallen += speed;
		}
		ItemEntity shard = new ItemEntity(level, from.x, from.y, from.z, new ItemStack(ModItems.QUASAR_SHARD), (to.x - from.x) / carried, (to.y - from.y - fallen) / carried, (to.z - from.z) / carried);
		shard.setPickUpDelay(10);
		level.addFreshEntity(shard);
		FALLING.add(shard);
		return shard;
	}
}
