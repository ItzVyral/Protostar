package fr.vyral.protostar.multiblock;

/** A core whose sides are ports in its walls: see {@code ChamberPortBlockEntity}. */
public interface PortCore extends MultiblockCore {
	/** One of the ports has a new neighbour, or a new signal. */
	void redstoneChanged();
}
