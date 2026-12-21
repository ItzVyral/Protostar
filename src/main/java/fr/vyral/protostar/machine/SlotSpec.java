package fr.vyral.protostar.machine;

/** A slot of a machine: what it is for, and where it is drawn in the interface. */
public record SlotSpec(Role role, int x, int y) {
	public enum Role {
		INPUT, FUEL, OUTPUT
	}
}
