package fr.vyral.protostar.star;

import fr.vyral.protostar.Protostar;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.level.ChunkPos;

/** Keeps the ring awake while a star is born or dies, even if the last player runs away. Never longer than that. */
public final class StarTicket {
	/** It has to be asked again this often, in ticks: forgotten, it ends by itself. */
	public static final int RENEWAL = 20;
	/** In chunks: the widest crater must find all its land there. */
	private static final int RADIUS = 4;
	private static final TicketType TYPE = Registry.register(BuiltInRegistries.TICKET_TYPE, Protostar.id("star"), new TicketType(60, TicketType.FLAG_LOADING | TicketType.FLAG_SIMULATION));

	private StarTicket() {
	}

	public static void initialize() {
	}

	public static void renew(ServerLevel level, BlockPos anchor) {
		level.getChunkSource().addTicketWithRadius(TYPE, ChunkPos.containing(anchor), RADIUS);
	}
}
