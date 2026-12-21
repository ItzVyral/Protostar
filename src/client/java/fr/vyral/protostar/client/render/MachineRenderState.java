package fr.vyral.protostar.client.render;

import fr.vyral.protostar.machine.Signal;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.core.Direction;

public final class MachineRenderState extends BlockEntityRenderState {
	Direction facing = Direction.NORTH;
	Signal signal = Signal.OFF;
	/** Heat or speed. */
	float intensity;
	float fill;
	/** Grows with the work done: drives every cycle. */
	float spin;
	final List<ItemStackRenderState> items = new ArrayList<>();
}
