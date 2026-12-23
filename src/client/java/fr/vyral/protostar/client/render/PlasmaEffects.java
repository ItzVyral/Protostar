package fr.vyral.protostar.client.render;

import fr.vyral.protostar.Protostar;
import fr.vyral.protostar.config.ProtostarConfig;
import fr.vyral.protostar.machine.MachineBlockEntity;
import fr.vyral.protostar.machine.MachineStatus;
import fr.vyral.protostar.multiblock.Blueprint;
import fr.vyral.protostar.plasma.ChamberBlueprint;
import fr.vyral.protostar.registry.ModBlocks;
import java.util.HashMap;
import java.util.Map;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/** What escapes from a chamber: steam, sparks, and once in a while a flash. */
public final class PlasmaEffects {
	private static final int WAVE_TICKS = 18;
	private static final int FLASH_TICKS = 14;
	private static final double FLASH_RANGE = 32;

	/** What the client remembers of a chamber between two ticks. */
	private static final class Memory {
		private MachineStatus status;
		private long burst = Long.MIN_VALUE / 2;
	}

	private static final Map<BlockPos, Memory> MEMORIES = new HashMap<>();
	private static int flash;
	private static int flashColor = 0xFFF7DC;

	private PlasmaEffects() {
	}

	public static void initialize() {
		ClientPlayConnectionEvents.DISCONNECT.register((listener, client) -> client.execute(() -> {
			MEMORIES.clear();
			flash = 0;
		}));
		net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents.END_CLIENT_TICK.register(client -> flash = Math.max(0, flash - 1));
		HudElementRegistry.attachElementBefore(VanillaHudElements.CROSSHAIR, Protostar.id("plasma_flash"), PlasmaEffects::drawFlash);
	}

	static void tick(MachineBlockEntity chamber) {
		Level level = chamber.getLevel();
		if (level == null) {
			return;
		}
		Memory memory = MEMORIES.computeIfAbsent(chamber.getBlockPos().immutable(), pos -> new Memory());
		MachineStatus status = chamber.visual().status();
		if (status == MachineStatus.RECOVERING && memory.status == MachineStatus.OVERHEATING) {
			memory.burst = level.getGameTime();
			dazzle(chamber.getBlockPos(), 0xFFF7DC);
		}
		memory.status = status;
		if (ProtostarConfig.get().animations()) {
			particles(chamber, level);
		}
	}

	/** A flash of a colour, for those who are close enough and who want any. */
	public static void dazzle(BlockPos from, int color) {
		var player = Minecraft.getInstance().player;
		if (player != null && ProtostarConfig.get().flashes() && player.position().closerThan(Vec3.atCenterOf(from), FLASH_RANGE)) {
			flash = FLASH_TICKS;
			flashColor = color;
		}
	}

	/** The age of the shock wave between 0 and 1, or below 0 when there is none. */
	static float burst(MachineBlockEntity chamber, float partialTick) {
		Memory memory = MEMORIES.get(chamber.getBlockPos());
		if (memory == null || chamber.getLevel() == null) {
			return -1;
		}
		float age = (chamber.getLevel().getGameTime() - memory.burst + partialTick) / WAVE_TICKS;
		return age <= 1 ? Math.max(0, age) : -1;
	}

	private static void particles(MachineBlockEntity chamber, Level level) {
		RandomSource random = level.getRandom();
		float heat = chamber.shownIntensity(1);
		BlockPos core = chamber.getBlockPos();
		if (heat > 0.05F && heat < 0.5F && random.nextFloat() < 0.25F) {
			double angle = random.nextDouble() * Math.PI * 2;
			level.addParticle(ParticleTypes.ELECTRIC_SPARK, core.getX() + 0.5 + Math.cos(angle), core.getY() + 0.1 + random.nextDouble() * 0.5, core.getZ() + 0.5 + Math.sin(angle), 0, 0.02, 0);
		}
		if (!PlasmaChamberRenderer.boils(heat) || random.nextFloat() > 0.5F) {
			return;
		}
		Blueprint.Cell cell = ChamberBlueprint.PLAN.cells().get(random.nextInt(ChamberBlueprint.PLAN.cells().size()));
		BlockPos pos = core.offset(cell.offset());
		if (cell.part() == ChamberBlueprint.SOCKET && level.getBlockState(pos).is(ModBlocks.WATER_JACKET)) {
			level.addParticle(ParticleTypes.CLOUD, pos.getX() + 0.3 + random.nextDouble() * 0.4, pos.getY() + 1.05, pos.getZ() + 0.3 + random.nextDouble() * 0.4, 0, 0.09, 0);
		}
	}

	/** Fades quickly. Never drawn when the player does not want any flash. */
	private static void drawFlash(GuiGraphicsExtractor graphics) {
		if (flash > 0) {
			int alpha = Math.clamp(flash * 235 / FLASH_TICKS, 0, 235);
			graphics.fill(0, 0, graphics.guiWidth(), graphics.guiHeight(), alpha << 24 | flashColor);
		}
	}
}
