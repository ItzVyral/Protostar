package fr.vyral.protostar.client.multiblock;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.QuadInstance;
import com.mojang.blaze3d.vertex.VertexConsumer;
import fr.vyral.protostar.config.ProtostarConfig;
import fr.vyral.protostar.machine.MachineStatus;
import fr.vyral.protostar.machine.StarAnchorBlockEntity;
import fr.vyral.protostar.multiblock.Blueprint;
import fr.vyral.protostar.multiblock.CoreIndex;
import fr.vyral.protostar.multiblock.MultiblockCore;
import fr.vyral.protostar.multiblock.MultiblockItem;
import fr.vyral.protostar.multiblock.Part;
import fr.vyral.protostar.star.RingBlueprint;
import fr.vyral.protostar.star.StarView;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientBlockEntityEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelSubmitContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.core.BlockPos;
import net.minecraft.util.ARGB;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.Shapes;
import org.jspecify.annotations.Nullable;

/**
 * Shows what a multiblock still needs, right where it goes. The client finds it out by itself, from the plan and from
 * the world it already knows: nothing is sent for it.
 */
public final class GhostRenderer {
	private static final int INTERVAL = 5;
	/** From the edge of the plan. */
	private static final double RANGE = 24;
	private static final int MOST_MODELS = 64;
	private static final int MOST_IN_THE_SKY = 120;
	private static final Blueprint.Cell SKY = new Blueprint.Cell(BlockPos.ZERO, Part.EMPTY);
	/** How long each choice of a socket is shown. */
	private static final int CHOICE_TICKS = 30;
	/** A ghost closer than this would hide everything else. */
	private static final double IN_THE_FACE = 1.6;
	private static final int GHOST = 0xE2F3FF;
	private static final int OUTLINE = 0x9D86FF;
	private static final int WRONG = 0xFF4B3A;

	private record Ghost(BlockPos pos, Blueprint plan, Blueprint.Cell cell) {
	}

	/** Drawn as translucent blocks, then as simple outlines, and what is in the way. */
	private static final List<Ghost> MODELS = new ArrayList<>();
	private static final List<Ghost> LATER = new ArrayList<>();
	private static final List<Ghost> OBSTACLES = new ArrayList<>();
	private static int clock;
	private static @Nullable ClientLevel knownLevel;

	private GhostRenderer() {
	}

	public static void initialize() {
		ClientBlockEntityEvents.BLOCK_ENTITY_LOAD.register(CoreIndex::appeared);
		ClientBlockEntityEvents.BLOCK_ENTITY_UNLOAD.register(CoreIndex::left);
		ClientTickEvents.END_CLIENT_TICK.register(client -> {
			clock++;
			if (client.level != knownLevel) {
				knownLevel = client.level;
				CoreIndex.keepOnly(knownLevel);
			}
			if (client.level == null || client.player == null) {
				clear();
			} else if (clock % INTERVAL == 0) {
				look(client.level, client.player, client.hitResult);
			}
		});
		LevelRenderEvents.COLLECT_SUBMITS.register(GhostRenderer::submit);
	}

	private static void clear() {
		MODELS.clear();
		LATER.clear();
		OBSTACLES.clear();
	}

	private static void look(ClientLevel level, LocalPlayer player, HitResult aim) {
		clear();
		for (MultiblockCore core : CoreIndex.in(level)) {
			if (player.position().closerThan(Vec3.atCenterOf(core.getBlockPos()), core.blueprint().reach() + RANGE)) {
				compare(level, core.blueprint(), core.getBlockPos());
				if (core instanceof StarAnchorBlockEntity anchor && anchor.visual().status() == MachineStatus.SKY_BLOCKED) {
					findInTheSky(level, anchor.getBlockPos());
				}
			}
		}
		if (!(aim instanceof BlockHitResult hit) || hit.getType() == HitResult.Type.MISS) {
			return;
		}
		for (InteractionHand hand : InteractionHand.values()) {
			ItemStack stack = player.getItemInHand(hand);
			if (stack.getItem() instanceof MultiblockItem item) {
				BlockPlaceContext context = new BlockPlaceContext(player, hand, stack, hit);
				if (context.canPlace()) {
					compare(level, item.plan(), item.target(context));
				}
				return;
			}
		}
	}

	/** The lowest layer with something missing is shown as blocks, the ones above as outlines: more would hide the place itself. */
	private static void compare(ClientLevel level, Blueprint plan, BlockPos core) {
		int lowest = Integer.MAX_VALUE;
		List<Ghost> missing = new ArrayList<>();
		for (Blueprint.Cell cell : plan.cells()) {
			BlockPos pos = core.offset(cell.offset());
			BlockState state = level.getBlockState(pos);
			if (cell.part().accepts(state)) {
				continue;
			}
			if (cell.part().empty() || !state.canBeReplaced()) {
				OBSTACLES.add(new Ghost(pos, plan, cell));
			} else {
				missing.add(new Ghost(pos, plan, cell));
				lowest = Math.min(lowest, cell.offset().getY());
			}
		}
		for (Ghost ghost : missing) {
			(MODELS.size() < MOST_MODELS && ghost.cell.offset().getY() == lowest ? MODELS : LATER).add(ghost);
		}
	}

	/** The blocks that stand where the star will be. */
	private static void findInTheSky(ClientLevel level, BlockPos anchor) {
		BlockPos middle = anchor.above(StarView.HEIGHT);
		for (BlockPos pos : StarAnchorBlockEntity.sky(anchor)) {
			if (OBSTACLES.size() < MOST_IN_THE_SKY && StarAnchorBlockEntity.inTheWay(middle, pos) && !level.getBlockState(pos).isAir()) {
				OBSTACLES.add(new Ghost(pos.immutable(), RingBlueprint.PLAN, SKY));
			}
		}
	}

	/** What the plan wants where this block stands in the way, or null when it bothers nobody. */
	public static @Nullable Part wantedInstead(BlockPos pos) {
		for (Ghost obstacle : OBSTACLES) {
			if (obstacle.pos.equals(pos)) {
				return obstacle.cell.part();
			}
		}
		return null;
	}

	private static void submit(LevelSubmitContext context) {
		if (MODELS.isEmpty() && OBSTACLES.isEmpty() && LATER.isEmpty()) {
			return;
		}
		Vec3 camera = context.levelState().cameraRenderState.pos;
		PoseStack pose = context.poseStack();
		SubmitNodeCollector collector = context.submitNodeCollector();
		float breath = ProtostarConfig.get().animations() ? 0.5F + 0.5F * Mth.sin((clock + Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(false)) * 0.12F) : 0.5F;
		if (!MODELS.isEmpty()) {
			int color = ARGB.color(0.42F + 0.16F * breath, GHOST);
			List<Ghost> models = List.copyOf(MODELS);
			collector.submitCustomGeometry(pose, RenderTypes.entityTranslucentCull(TextureAtlas.LOCATION_BLOCKS), (matrix, buffer) -> {
				for (Ghost ghost : models) {
					if (camera.closerThan(Vec3.atCenterOf(ghost.pos), IN_THE_FACE)) {
						continue;
					}
					PoseStack.Pose place = matrix.copy();
					place.translate((float) (ghost.pos.getX() - camera.x), (float) (ghost.pos.getY() - camera.y), (float) (ghost.pos.getZ() - camera.z));
					model(place, buffer, PartLook.of(ghost.plan, ghost.cell, clock / CHOICE_TICKS), color);
				}
			});
		}
		for (Ghost ghost : LATER) {
			outline(pose, collector, camera, ghost.pos, ARGB.color(0.3F + 0.15F * breath, OUTLINE), 1.5F);
		}
		for (Ghost obstacle : OBSTACLES) {
			outline(pose, collector, camera, obstacle.pos, ARGB.color(0.65F + 0.35F * breath, WRONG), 4);
		}
	}

	private static void model(PoseStack.Pose pose, VertexConsumer buffer, BlockState state, int color) {
		QuadInstance instance = new QuadInstance();
		instance.setColor(color);
		PartLook.quads(state).forEach(quad -> buffer.putBakedQuad(pose, quad, instance));
	}

	/** The other translucent lines of the game stop it when its improved transparency is on. */
	private static void outline(PoseStack pose, SubmitNodeCollector collector, Vec3 camera, BlockPos pos, int color, float width) {
		pose.pushPose();
		pose.translate(pos.getX() - camera.x, pos.getY() - camera.y, pos.getZ() - camera.z);
		collector.submitShapeOutline(pose, Shapes.block(), RenderTypes.linesTranslucentNoDepthWrite(), color, width, true);
		pose.popPose();
	}
}
