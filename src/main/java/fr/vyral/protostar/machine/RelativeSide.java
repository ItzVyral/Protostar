package fr.vyral.protostar.machine;

import net.minecraft.core.Direction;

/** A side of a machine as seen by someone standing in front of it, so settings survive a rotation. */
public enum RelativeSide {
	FRONT, BACK, LEFT, RIGHT, TOP, BOTTOM;

	private static final RelativeSide[] VALUES = values();

	public static RelativeSide of(Direction facing, Direction side) {
		if (side == Direction.UP) {
			return TOP;
		}
		if (side == Direction.DOWN) {
			return BOTTOM;
		}
		if (side == facing) {
			return FRONT;
		}
		if (side == facing.getOpposite()) {
			return BACK;
		}
		return side == facing.getClockWise() ? LEFT : RIGHT;
	}

	public Direction toDirection(Direction facing) {
		return switch (this) {
			case FRONT -> facing;
			case BACK -> facing.getOpposite();
			case LEFT -> facing.getClockWise();
			case RIGHT -> facing.getCounterClockWise();
			case TOP -> Direction.UP;
			case BOTTOM -> Direction.DOWN;
		};
	}

	public static RelativeSide byIndex(int index) {
		return VALUES[index];
	}

	public String translationKey() {
		return "side.protostar." + name().toLowerCase(java.util.Locale.ROOT);
	}
}
