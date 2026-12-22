package fr.vyral.protostar.client.screen;

import fr.vyral.protostar.client.multiblock.GhostRenderer;
import fr.vyral.protostar.client.multiblock.PartLook;
import fr.vyral.protostar.client.rail.RailParcels;
import fr.vyral.protostar.config.ProtostarConfig;
import fr.vyral.protostar.machine.MachineBlockEntity;
import fr.vyral.protostar.machine.Signal;
import fr.vyral.protostar.multiblock.CoreIndex;
import fr.vyral.protostar.multiblock.Part;
import fr.vyral.protostar.multiblock.PartBlock;
import fr.vyral.protostar.rail.RailBlock;
import fr.vyral.protostar.rail.RailSide;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import org.jspecify.annotations.Nullable;

/** Says why the machine under the crosshair runs or not, and what the end of a rail does, without opening anything. */
public final class StatusOverlay {
	private static final int MAX_WIDTH = 210;

	private record Line(Component text, int color, boolean alarming, @Nullable Component hint) {
	}

	private StatusOverlay() {
	}

	public static void draw(GuiGraphicsExtractor graphics) {
		Minecraft minecraft = Minecraft.getInstance();
		if (!ProtostarConfig.get().statusOverlay() || minecraft.level == null || minecraft.gui.screen() != null || !(minecraft.hitResult instanceof BlockHitResult hit) || hit.getType() == HitResult.Type.MISS) {
			return;
		}
		Line line = describe(minecraft.level, hit);
		if (line != null) {
			draw(graphics, minecraft.font, line);
		}
	}

	/** A wall speaks for its machine, even with holes in it: that is when the player most needs to know. */
	private static @Nullable MachineBlockEntity machineAt(ClientLevel level, BlockPos pos) {
		if (level.getBlockEntity(pos) instanceof MachineBlockEntity machine) {
			return machine;
		}
		return level.getBlockState(pos).getBlock() instanceof PartBlock && CoreIndex.at(level, pos) instanceof MachineBlockEntity machine ? machine : null;
	}

	private static @Nullable Line describe(ClientLevel level, BlockHitResult hit) {
		Part wanted = GhostRenderer.wantedInstead(hit.getBlockPos());
		if (wanted != null) {
			Component hint = wanted.empty() ? Component.translatable("overlay.protostar.obstacle.empty") : Component.translatable("overlay.protostar.obstacle.hint", PartLook.name(wanted));
			return new Line(Component.translatable("overlay.protostar.obstacle"), Signal.BLOCKED.color(), true, hint);
		}
		MachineBlockEntity machine = machineAt(level, hit.getBlockPos());
		if (machine != null) {
			var status = machine.visual().status();
			int value = machine.visual().statusValue();
			boolean blocked = status.signal() == Signal.BLOCKED;
			return new Line(status.text(value), status.signal().color(), blocked, blocked ? status.hint(value) : null);
		}
		BlockState state = level.getBlockState(hit.getBlockPos());
		if (!(state.getBlock() instanceof RailBlock)) {
			return null;
		}
		if (RailParcels.waitingAt(hit.getBlockPos())) {
			return new Line(Component.translatable("overlay.protostar.rail_waiting"), Signal.BLOCKED.color(), true, Component.translatable("overlay.protostar.rail_waiting.hint"));
		}
		Direction side = RailBlock.pointedSide(state, hit.getBlockPos(), hit.getLocation(), hit.getDirection());
		RailSide mode = state.getValue(RailBlock.SIDES.get(side));
		if (mode != RailSide.DELIVER && mode != RailSide.TAKE) {
			return null;
		}
		Component neighbour = level.getBlockState(hit.getBlockPos().relative(side)).getBlock().getName();
		return new Line(Component.translatable("overlay.protostar.rail_" + mode.getSerializedName(), neighbour), mode.asFaceMode().color(), false, null);
	}

	private static void draw(GuiGraphicsExtractor graphics, Font font, Line line) {
		List<FormattedCharSequence> hint = line.hint == null ? List.of() : font.split(line.hint, MAX_WIDTH);
		int width = font.width(line.text) + 10;
		for (FormattedCharSequence part : hint) {
			width = Math.max(width, font.width(part));
		}
		int x = graphics.guiWidth() / 2 - width / 2;
		int y = graphics.guiHeight() / 2 + 14;
		int height = 11 + hint.size() * 10;
		graphics.fill(x - 5, y - 4, x + width + 5, y + height, 0xC0141A2E);
		graphics.fill(x - 5, y - 4, x + width + 5, y - 3, 0xFF3B4A66);
		int start = graphics.guiWidth() / 2 - (font.width(line.text) + 10) / 2;
		graphics.fill(start, y + 1, start + 6, y + 7, line.color);
		graphics.text(font, line.text, start + 10, y, line.alarming ? 0xFFFFA04A : Theme.TEXT, false);
		for (int index = 0; index < hint.size(); index++) {
			graphics.text(font, hint.get(index), graphics.guiWidth() / 2 - font.width(hint.get(index)) / 2, y + 11 + index * 10, Theme.DIM, false);
		}
	}
}
