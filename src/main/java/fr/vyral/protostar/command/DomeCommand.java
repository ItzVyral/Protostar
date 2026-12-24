package fr.vyral.protostar.command;

import com.mojang.brigadier.Command;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.exceptions.SimpleCommandExceptionType;
import fr.vyral.protostar.dome.DomeBlueprint;
import fr.vyral.protostar.dome.DomeCoreBlockEntity;
import fr.vyral.protostar.dome.DomeSocketBlock;
import fr.vyral.protostar.dome.Experiment;
import fr.vyral.protostar.hole.Precession;
import fr.vyral.protostar.machine.StarAnchorBlockEntity;
import fr.vyral.protostar.multiblock.Blueprint;
import fr.vyral.protostar.registry.ModBlocks;
import fr.vyral.protostar.star.StarPhase;
import java.util.Locale;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.coordinates.BlockPosArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import org.jspecify.annotations.Nullable;

/** /protostar dome: raises the whole dome around an anchor, and moves its shutters. */
public final class DomeCommand {
	private static final SimpleCommandExceptionType NOT_AN_ANCHOR = new SimpleCommandExceptionType(Component.translatable("commands.protostar.not_an_anchor"));
	private static final SimpleCommandExceptionType NO_DOME = new SimpleCommandExceptionType(Component.translatable("commands.protostar.no_dome"));

	private static final SimpleCommandExceptionType NO_HOLE = new SimpleCommandExceptionType(Component.translatable("commands.protostar.no_hole"));
	/** How long the command feeds a quasar, in ticks. */
	private static final int SERVED = 12_000;

	private DomeCommand() {
	}

	static LiteralArgumentBuilder<CommandSourceStack> create() {
		return Commands.literal("dome").then(Commands.argument("pos", BlockPosArgument.blockPos())
				.then(Commands.literal("build").executes(DomeCommand::build))
				.then(Commands.literal("close").executes(context -> move(context, true)))
				.then(Commands.literal("open").executes(context -> move(context, false)))
				.then(dare())
				.then(Commands.literal("skip").executes(DomeCommand::skip))
				.then(Commands.literal("jolt").executes(context -> {
					anchor(context).joltNow();
					return done(context, "commands.protostar.dome_jolt");
				}))
				.then(quasar())
				.then(Commands.literal("fill").executes(context -> {
					dome(context).fillUp();
					return done(context, "commands.protostar.dome_fill");
				})));
	}

	private static int done(CommandContext<CommandSourceStack> context, String message) {
		context.getSource().sendSuccess(() -> Component.translatable(message), true);
		return Command.SINGLE_SUCCESS;
	}

	private static DomeCoreBlockEntity dome(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
		BlockPos pos = BlockPosArgument.getLoadedBlockPos(context, "pos");
		ServerLevel level = context.getSource().getLevel();
		for (BlockPos place : new BlockPos[] {pos.above(), pos}) {
			if (level.getBlockEntity(place) instanceof DomeCoreBlockEntity dome) {
				return dome;
			}
		}
		throw NO_DOME.create();
	}

	private static StarAnchorBlockEntity anchor(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
		if (context.getSource().getLevel().getBlockEntity(dome(context).anchor()) instanceof StarAnchorBlockEntity anchor && anchor.star() != null) {
			return anchor;
		}
		throw NO_DOME.create();
	}

	/** The heart falls into the giant above, with its real luck or with a chosen end. */
	private static LiteralArgumentBuilder<CommandSourceStack> dare() {
		LiteralArgumentBuilder<CommandSourceStack> dare = Commands.literal("dare").executes(context -> dare(context, null));
		for (Experiment.Outcome outcome : Experiment.Outcome.values()) {
			dare.then(Commands.literal(outcome.name().toLowerCase(Locale.ROOT)).executes(context -> dare(context, outcome)));
		}
		return dare;
	}

	private static int dare(CommandContext<CommandSourceStack> context, Experiment.@Nullable Outcome outcome) throws CommandSyntaxException {
		StarAnchorBlockEntity anchor = anchor(context);
		if (!anchor.dareNow(context.getSource().getLevel())) {
			throw NO_DOME.create();
		}
		if (outcome != null) {
			anchor.experiment().force(outcome);
		}
		return done(context, "commands.protostar.dome_dare");
	}

	/** Feeds the hole above by itself for a while, straight to the omen. {@code out}: cuts the food. */
	private static LiteralArgumentBuilder<CommandSourceStack> quasar() {
		return Commands.literal("quasar").executes(context -> {
			StarAnchorBlockEntity anchor = anchor(context);
			if (!anchor.gorgeNow(context.getSource().getLevel(), SERVED)) {
				throw NO_HOLE.create();
			}
			if (!anchor.star().quasar().lit()) {
				anchor.star().quasar().hurry();
			}
			return done(context, "commands.protostar.dome_quasar");
		}).then(Commands.literal("lean").executes(context -> {
			Precession axis = anchor(context).star().quasar().axis();
			if (axis == null) {
				throw NO_HOLE.create();
			}
			axis.push(axis.side(), Precession.CUTS + 1);
			return done(context, "commands.protostar.dome_quasar_lean");
		})).then(Commands.literal("out").executes(context -> {
			anchor(context).star().quasar().serve(0);
			return done(context, "commands.protostar.dome_quasar_out");
		}));
	}

	/** To the end of what is going on: the squeeze, or this wave of the fight. */
	private static int skip(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
		StarAnchorBlockEntity anchor = anchor(context);
		if (anchor.star().phase() == StarPhase.SQUEEZING) {
			anchor.star().setAge(Experiment.SQUEEZE - 1);
		} else if (anchor.star().phase() == StarPhase.STRUGGLING && anchor.experiment() != null && anchor.experiment().fight() != null) {
			anchor.experiment().fight().openLock();
		} else {
			throw NO_DOME.create();
		}
		return done(context, "commands.protostar.dome_skip");
	}

	private static int build(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
		BlockPos anchor = BlockPosArgument.getLoadedBlockPos(context, "pos");
		ServerLevel level = context.getSource().getLevel();
		if (!level.getBlockState(anchor).is(ModBlocks.STAR_ANCHOR)) {
			throw NOT_AN_ANCHOR.create();
		}
		build(level, anchor, true, true);
		return done(context, "commands.protostar.dome_build");
	}

	/** The feet and the console at once, then what unfolds by itself. What stood in the place of the feet is replaced. */
	public static DomeCoreBlockEntity build(ServerLevel level, BlockPos anchor, boolean ribs, boolean cannons) {
		BlockPos core = anchor.above();
		for (Blueprint.Cell cell : DomeBlueprint.PLAN.cells()) {
			BlockPos pos = core.offset(cell.offset());
			if (cell.part() == DomeBlueprint.ANCHOR || cell.part() == DomeBlueprint.CORE && level.getBlockState(pos).is(ModBlocks.DOME_CORE)) {
				continue;
			}
			BlockState state = cell.part().options().getFirst().defaultBlockState();
			level.setBlock(pos, state.trySetValue(DomeSocketBlock.RIB, ribs).trySetValue(DomeSocketBlock.CANNON, ribs && cannons), Block.UPDATE_ALL);
		}
		DomeCoreBlockEntity dome = (DomeCoreBlockEntity) level.getBlockEntity(core);
		dome.fillUp();
		return dome;
	}

	private static int move(CommandContext<CommandSourceStack> context, boolean close) throws CommandSyntaxException {
		if (!dome(context).move(context.getSource().getLevel(), close)) {
			throw NO_DOME.create();
		}
		return done(context, close ? "commands.protostar.dome_close" : "commands.protostar.dome_open");
	}
}
