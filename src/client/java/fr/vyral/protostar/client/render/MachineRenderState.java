package fr.vyral.protostar.client.render;

import fr.vyral.protostar.machine.MachineStatus;
import fr.vyral.protostar.machine.Signal;
import fr.vyral.protostar.machine.Visual;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.core.Direction;
import org.joml.Quaternionf;

public final class MachineRenderState extends BlockEntityRenderState {
	Direction facing = Direction.NORTH;
	Signal signal = Signal.OFF;
	/** Heat or speed. */
	float intensity;
	float fill;
	/** Grows with the work done: drives every cycle. */
	float spin;
	final List<ItemStackRenderState> items = new ArrayList<>();
	List<Visual.Level> tanks = List.of();
	/** The length of a hose, or whether something shakes. */
	float detail;
	MachineStatus status = MachineStatus.WAITING_INPUT;
	/** Whether each side touches water, and how high the water goes above the machine. */
	final boolean[] wet = new boolean[6];
	float waterAbove;
	/** For tanks and batteries: the sides behind which the same content goes on, and the inner corners that no block frames. */
	final boolean[] joined = new boolean[6];
	final List<Direction[]> innerEdges = new ArrayList<>();
	/** Whether the block above goes on with the same liquid. */
	boolean fullAbove;
	/** Which way pictures must be turned to face whoever looks. */
	final Quaternionf towardsCamera = new Quaternionf();
	/** The light in each block below the machine, as deep as its hose goes. */
	int[] depthLights = {};
}
