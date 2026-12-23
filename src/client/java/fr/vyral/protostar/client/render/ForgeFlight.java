package fr.vyral.protostar.client.render;

import fr.vyral.protostar.client.star.ClientStar;
import fr.vyral.protostar.client.star.ClientStars;
import fr.vyral.protostar.machine.StarForgeBlockEntity;
import fr.vyral.protostar.star.HoleShape;
import fr.vyral.protostar.star.StarStage;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * Where the pieces of a forge are in the sky. Every client works it out from the moment they left: up in a curve, round and
 * round the star on a leaning circle, then home like a meteor.
 */
final class ForgeFlight {
	private final Vec3 cradle;
	private final Vec3 middle;
	private final double reach;
	private final Vec3 out;
	private final Vec3 side;
	private final StarForgeBlockEntity.Flight flight;

	private ForgeFlight(BlockPos forge, ClientStar star, StarForgeBlockEntity.Flight flight) {
		this.flight = flight;
		cradle = StarForgeBlockEntity.cradle(forge).add(0, 0.25, 0);
		middle = star.view().centre();
		// Around a hole, right above the outer rim of its disc.
		reach = star.view().radius() * (star.view().stage() == StarStage.BLACK_HOLE ? HoleShape.DISC_OUTER : 1) + StarForgeBlockEntity.ALTITUDE;
		Vec3 flat = cradle.subtract(middle).multiply(1, 0, 1);
		out = flat.lengthSqr() < 0.5 ? new Vec3(0, 0, 1) : flat.normalize();
		// Two forges side by side do not throw on the same circle.
		double lean = Math.toRadians(14 + Math.floorMod(forge.hashCode(), 5) * 7) * (Math.floorMod(forge.getX() + forge.getZ(), 2) == 0 ? 1 : -1);
		side = new Vec3(-out.z, 0, out.x).scale(Math.cos(lean)).add(0, Math.sin(lean), 0);
	}

	static @Nullable ForgeFlight of(BlockPos forge, StarForgeBlockEntity.Flight flight) {
		ClientStar star = flight.anchor() == null ? null : ClientStars.at(flight.anchor());
		return flight.phase() == StarForgeBlockEntity.IDLE || star == null ? null : new ForgeFlight(forge, star, flight);
	}

	private Vec3 circle(double turns) {
		double angle = turns * Mth.TWO_PI;
		return middle.add(out.scale(Math.cos(angle) * reach)).add(side.scale(Math.sin(angle) * reach));
	}

	private Vec3 way(double turns) {
		double angle = turns * Mth.TWO_PI;
		return out.scale(-Math.sin(angle)).add(side.scale(Math.cos(angle)));
	}

	private Vec3 rise(double part) {
		double t = Math.clamp(part, 0, 1);
		t = t * t * (3 - 2 * t);
		Vec3 end = circle(0);
		return curve(cradle, cradle.add(0, (end.y - cradle.y) * 0.65, 0), end.subtract(way(0).scale(reach * 0.8)), end, t);
	}

	private static Vec3 curve(Vec3 a, Vec3 b, Vec3 c, Vec3 d, double t) {
		double u = 1 - t;
		return a.scale(u * u * u).add(b.scale(3 * u * u * t)).add(c.scale(3 * u * t * t)).add(d.scale(t * t * t));
	}

	/** @param time in ticks, in the time of the game */
	Vec3 place(double time) {
		double age = Math.max(0, time - flight.since());
		return switch (flight.phase()) {
			case StarForgeBlockEntity.RISING -> rise(age / StarForgeBlockEntity.TRIP);
			case StarForgeBlockEntity.CIRCLING -> age + flight.turns() * flight.lapTicks() < 1 ? rise(1) : circle(flight.turns() + age / flight.lapTicks());
			default -> fall(age / StarForgeBlockEntity.TRIP);
		};
	}

	private Vec3 fall(double part) {
		double t = Math.clamp(part, 0, 1);
		t *= t;
		boolean early = flight.left() < 0;
		Vec3 from = early ? rise(-flight.left()) : circle(flight.left());
		Vec3 thrown = early ? new Vec3(0, 3, 0) : way(flight.left()).scale(reach * 0.9);
		return curve(from, from.add(thrown), cradle.add(0, (from.y - cradle.y) * 0.7, 0), cradle, t);
	}

	/** How hot the pieces are, from 0 to 1 when they are ready. */
	float heat(double time) {
		if (flight.phase() == StarForgeBlockEntity.RISING) {
			return 0;
		}
		double turns = flight.phase() == StarForgeBlockEntity.CIRCLING ? flight.turns() + Math.max(0, time - flight.since()) / flight.lapTicks() : Math.max(0, flight.left());
		return (float) Math.min(1, turns / Math.max(1, flight.needed()));
	}

	boolean falling() {
		return flight.phase() == StarForgeBlockEntity.FALLING;
	}
}
