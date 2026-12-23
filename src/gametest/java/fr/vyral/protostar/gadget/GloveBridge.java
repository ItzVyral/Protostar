package fr.vyral.protostar.gadget;

/** What the tests of the other packages need from the glove. */
public final class GloveBridge {
	private GloveBridge() {
	}

	/** As if the player had opened the hand. */
	public static void letGo(LiftedBlockEntity block) {
		block.setHeld(false);
	}
}
