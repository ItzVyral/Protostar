package fr.vyral.protostar.multiblock;

import fr.vyral.protostar.dome.DomeBlueprint;
import fr.vyral.protostar.gate.GateBlueprint;
import fr.vyral.protostar.plasma.ChamberBlueprint;
import fr.vyral.protostar.star.RingBlueprint;
import java.util.List;
import org.jspecify.annotations.Nullable;

/** Every plan of the mod, by the name that the pages of the Observatory use. */
public final class Blueprints {
	private static final List<Blueprint> ALL = List.of(ChamberBlueprint.PLAN, RingBlueprint.PLAN, GateBlueprint.PLAN, DomeBlueprint.PLAN);

	private Blueprints() {
	}

	public static @Nullable Blueprint byId(String id) {
		return ALL.stream().filter(plan -> plan.id().equals(id)).findFirst().orElse(null);
	}
}
