package fr.vyral.protostar.command;

import com.mojang.brigadier.Command;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.exceptions.SimpleCommandExceptionType;
import fr.vyral.protostar.machine.StarAnchorBlockEntity;
import fr.vyral.protostar.multiblock.Blueprint;
import fr.vyral.protostar.registry.ModBlocks;
import fr.vyral.protostar.star.PylonHeadBlock;
import fr.vyral.protostar.star.RingBlueprint;
import fr.vyral.protostar.star.StarBalance;
import fr.vyral.protostar.star.StarPhase;
import fr.vyral.protostar.star.StarStage;
import fr.vyral.protostar.star.StarState;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.IntegerArgument;
import net.minecraft.commands.arguments.coordinates.BlockPosArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import org.jspecify.annotations.Nullable;

/** /protostar star: builds a ring, lights a star, and turns its three values. */
final class StarCommand {
	private static final SimpleCommandExceptionType NOT_AN_ANCHOR = new SimpleCommandExceptionType(Component.translatable("commands.protostar.not_an_anchor"));
	private static final SimpleCommandExceptionType NO_STAR = new SimpleCommandExceptionType(Component.translatable("commands.protostar.no_star"));

	private interface Value {
		void set(StarState star, int value);
	}

	private StarCommand() {
	}

	static LiteralArgumentBuilder<CommandSourceStack> create() {
		return Commands.literal("star").then(Commands.argument("pos", BlockPosArgument.blockPos())
				.then(Commands.literal("build").executes(StarCommand::build))
				.then(Commands.literal("ignite").executes(StarCommand::ignite))
				.then(Commands.literal("extinguish").executes(StarCommand::extinguish))
				.then(Commands.literal("accident").executes(StarCommand::accident))
				.then(Commands.literal("erupt").executes(StarCommand::erupt))
				.then(stages())
				.then(value("mass", 6, 100, (star, value) -> star.set(value, star.kelvin(), star.stability())))
				.then(value("kelvin", 2_300, 600_000, (star, value) -> star.set(star.mass(), value, star.stability())))
				.then(value("stability", 0, 100, (star, value) -> star.set(star.mass(), star.kelvin(), value / 100.0))));
	}

	private static LiteralArgumentBuilder<CommandSourceStack> value(String name, int least, int most, Value value) {
		return Commands.literal(name).then(Commands.argument("value", IntegerArgument.integer(least, most)).executes(context -> {
			StarAnchorBlockEntity anchor = lit(context);
			value.set(anchor.star(), IntegerArgument.getInteger(context, "value"));
			anchor.setChanged();
			StarState star = anchor.star();
			return done(context, Component.translatable("commands.protostar.star_set", Math.round(star.mass()), Math.round(star.kelvin()), Math.round(star.stability() * 100)));
		}));
	}

	/** Straight to a stage, with values that hold there. */
	private static LiteralArgumentBuilder<CommandSourceStack> stages() {
		LiteralArgumentBuilder<CommandSourceStack> stages = Commands.literal("stage");
		for (StarStage stage : StarStage.values()) {
			stages.then(Commands.literal(stage.id()).executes(context -> {
				StarAnchorBlockEntity anchor = lit(context);
				anchor.star().set(Math.max(anchor.star().mass(), 80), anchor.star().kelvin(), 1);
				anchor.star().become(stage);
				if (stage == StarStage.PROTOSTAR) {
					anchor.star().set(StarBalance.BIRTH_MASS, StarBalance.BIRTH_KELVIN, 1);
				}
				anchor.setChanged();
				return done(context, Component.translatable("commands.protostar.star_stage", Component.translatable(stage.translationKey())));
			}));
		}
		return stages;
	}

	private static int erupt(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
		StarAnchorBlockEntity anchor = lit(context);
		if (!anchor.eruptNow(context.getSource().getLevel())) {
			throw NO_STAR.create();
		}
		return done(context, Component.translatable("commands.protostar.star_erupt"));
	}

	private static int done(CommandContext<CommandSourceStack> context, Component message) {
		context.getSource().sendSuccess(() -> message, true);
		return Command.SINGLE_SUCCESS;
	}

	private static StarAnchorBlockEntity anchor(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
		if (context.getSource().getLevel().getBlockEntity(BlockPosArgument.getLoadedBlockPos(context, "pos")) instanceof StarAnchorBlockEntity anchor) {
			return anchor;
		}
		throw NOT_AN_ANCHOR.create();
	}

	private static StarAnchorBlockEntity lit(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
		StarAnchorBlockEntity anchor = anchor(context);
		if (anchor.star() == null || !anchor.star().phase().alight()) {
			throw NO_STAR.create();
		}
		return anchor;
	}

	private static int build(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
		build(context.getSource().getLevel(), BlockPosArgument.getLoadedBlockPos(context, "pos"), true);
		return done(context, Component.translatable("commands.protostar.star_build"));
	}

	/** The whole ring at once, charged when asked. What stood in its place is replaced. */
	static @Nullable StarAnchorBlockEntity build(ServerLevel level, BlockPos anchor, boolean charged) {
		for (Blueprint.Cell cell : RingBlueprint.PLAN.cells()) {
			BlockPos pos = anchor.offset(cell.offset());
			if (cell.offset().equals(BlockPos.ZERO) && level.getBlockState(pos).is(ModBlocks.STAR_ANCHOR)) {
				continue;
			}
			BlockState state = cell.part().options().getFirst().defaultBlockState();
			level.setBlock(pos, state.trySetValue(PylonHeadBlock.PRIMED, charged), Block.UPDATE_ALL);
		}
		StarAnchorBlockEntity built = level.getBlockEntity(anchor) instanceof StarAnchorBlockEntity found ? found : null;
		if (built != null && charged) {
			built.fillUp();
		}
		return built;
	}

	private static int ignite(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
		Component refusal = anchor(context).light(context.getSource().getLevel());
		if (refusal != null) {
			throw new SimpleCommandExceptionType(refusal).create();
		}
		return done(context, Component.translatable("commands.protostar.star_ignite"));
	}

	private static int extinguish(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
		StarAnchorBlockEntity anchor = anchor(context);
		if (anchor.star() == null) {
			throw NO_STAR.create();
		}
		anchor.extinguish(context.getSource().getLevel());
		return done(context, Component.translatable("commands.protostar.star_extinguish"));
	}

	/** Straight to the alarm, with the whole countdown. */
	private static int accident(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
		StarAnchorBlockEntity anchor = lit(context);
		StarState star = anchor.star();
		star.set(star.mass(), star.kelvin(), 0);
		anchor.setSqueeze(4);
		if (star.phase() != StarPhase.ALARM) {
			anchor.setChanged();
		}
		return done(context, Component.translatable("commands.protostar.star_accident", StarBalance.ALARM_TICKS / 20));
	}
}
