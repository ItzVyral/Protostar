package fr.vyral.protostar.client.screen;

import fr.vyral.protostar.client.multiblock.GhostRenderer;
import fr.vyral.protostar.client.multiblock.PartLook;
import fr.vyral.protostar.client.rail.RailParcels;
import fr.vyral.protostar.client.star.ClientStar;
import fr.vyral.protostar.client.star.ClientStars;
import fr.vyral.protostar.config.ProtostarConfig;
import fr.vyral.protostar.machine.MachineBlockEntity;
import fr.vyral.protostar.machine.Signal;
import fr.vyral.protostar.multiblock.CoreIndex;
import fr.vyral.protostar.multiblock.Part;
import fr.vyral.protostar.multiblock.PartBlock;
import fr.vyral.protostar.rail.RailBlock;
import fr.vyral.protostar.rail.RailSide;
import fr.vyral.protostar.star.StarTint;
import fr.vyral.protostar.star.StarView;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Util;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/** Says why the machine under the crosshair runs or not, and what the end of a rail does, without opening anything. */
public final class StatusOverlay {
	private static final int MAX_WIDTH = 210;
	private static final double STAR_READ = 128;

	private record Line(Component text, int color, boolean alarming, @Nullable Component hint) {
	}

	private StatusOverlay() {
	}

	public static void draw(GuiGraphicsExtractor graphics) {
		Minecraft minecraft = Minecraft.getInstance();
		if (ProtostarConfig.get().statusOverlay() && minecraft.level != null && minecraft.player != null && minecraft.gui.screen() == null && (minecraft.hitResult == null || minecraft.hitResult.getType() == HitResult.Type.MISS)) {
			StarView star = starInSight(minecraft.player);
			if (star != null) {
				describe(graphics, minecraft.font, star);
				return;
			}
		}
		if (!ProtostarConfig.get().statusOverlay() || minecraft.level == null || minecraft.gui.screen() != null || !(minecraft.hitResult instanceof BlockHitResult hit) || hit.getType() == HitResult.Type.MISS) {
			return;
		}
		Line line = describe(minecraft.level, hit);
		if (line != null) {
			draw(graphics, minecraft.font, line);
		}
	}

	/** The star under the crosshair, close enough for its values to be worth reading. */
	private static @Nullable StarView starInSight(LocalPlayer player) {
		Vec3 eye = player.getEyePosition();
		Vec3 look = player.getViewVector(1);
		for (ClientStar star : ClientStars.all()) {
			Vec3 towards = star.view().centre().subtract(eye);
			double distance = towards.length();
			double along = towards.dot(look);
			if (star.view().phase().alight() && distance < STAR_READ && along > 0 && Math.sqrt(Math.max(0, distance * distance - along * along)) < star.view().radius() * 1.1) {
				return star.view();
			}
		}
		return null;
	}

	/** Its name, then the same three gauges as in the interface of its anchor. */
	private static void describe(GuiGraphicsExtractor graphics, Font font, StarView star) {
		Component name = StarWords.name(star);
		int width = Math.max(96, font.width(name));
		int x = graphics.guiWidth() / 2 - width / 2;
		int y = graphics.guiHeight() / 2 + 14;
		graphics.fill(x - 5, y - 4, x + width + 5, y + 37, 0xC0141A2E);
		graphics.fill(x - 5, y - 4, x + width + 5, y - 3, 0xFF3B4A66);
		graphics.text(font, name, graphics.guiWidth() / 2 - font.width(name) / 2, y, Theme.TITLE, false);
		int left = graphics.guiWidth() / 2 - 48;
		gauges(graphics, star, left, y + 12);
	}

	static void gauges(GuiGraphicsExtractor graphics, StarView star, int left, int y) {
		gauge(graphics, Theme.MASS_ICON, left, y, star.mass() / 100, place -> 0xFFC9D3E0);
		gauge(graphics, Theme.HEAT_ICON, left, y + 8, star.heat(), place -> StarTint.of(star.tint(), place));
		boolean blink = star.stability() < 0.25F && Util.getMillis() / 300 % 2 == 0;
		gauge(graphics, Theme.STABILITY_ICON, left, y + 16, star.stability(), place -> blink ? 0xFFFF6A3D : Theme.MAGNETISM);
	}

	private interface Paint {
		int at(float place);
	}

	private static void gauge(GuiGraphicsExtractor graphics, Identifier icon, int left, int y, float filled, Paint paint) {
		Theme.draw(graphics, icon, left, y - 1, Theme.ICON, Theme.ICON);
		int x = left + Theme.ICON + 3;
		graphics.fill(x, y, x + 86, y + 5, 0xFF090C18);
		int end = Math.round(84 * Math.clamp(filled, 0F, 1F));
		for (int column = 0; column < end; column += 2) {
			graphics.fill(x + 1 + column, y + 1, x + 1 + Math.min(column + 2, end), y + 4, paint.at(column / 84F));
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
