package fr.vyral.protostar.gate;

import fr.vyral.protostar.Protostar;
import fr.vyral.protostar.command.GateCommand;
import fr.vyral.protostar.gadget.GloveBridge;
import fr.vyral.protostar.gadget.LiftedBlockEntity;
import fr.vyral.protostar.machine.MachineStatus;
import fr.vyral.protostar.network.Cluster;
import fr.vyral.protostar.registry.ModBlocks;
import fr.vyral.protostar.registry.ModComponents;
import fr.vyral.protostar.registry.ModItems;
import fr.vyral.protostar.test.Wait;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.SectionPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.animal.wolf.Wolf;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** The gates: what crosses them, what they refuse, and that nothing is ever lost or doubled on the way. */
public class GateGameTest {
	private static final AtomicInteger NEXT = new AtomicInteger();
	private static final int RADIUS = 3;

	/** Two gates, tied and full, each on its own piece of floor. */
	private record Pair(ServerLevel level, ServerLevel there, GateCoreBlockEntity one, GateCoreBlockEntity other) {
		long energy() {
			return one.energy().amount() + other.energy().amount();
		}

		void close() {
			for (GateCoreBlockEntity gate : new GateCoreBlockEntity[] {one, other}) {
				ServerLevel level = (ServerLevel) gate.getLevel();
				clear(level, gate.getBlockPos());
				level.getChunkSource().removeTicketWithRadius(TicketType.DRAGON, ChunkPos.containing(gate.getBlockPos()), RADIUS);
			}
		}
	}

	private static void sweep(ServerLevel level, BlockPos core) {
		level.getEntitiesOfClass(Entity.class, new AABB(core).inflate(24)).stream().filter(entity -> !(entity instanceof ServerPlayer)).forEach(Entity::discard);
	}

	private static void clear(ServerLevel level, BlockPos core) {
		sweep(level, core);
		for (BlockPos pos : BlockPos.betweenClosed(core.offset(-8, -1, -8), core.offset(8, 6, 8))) {
			level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SUPPRESS_DROPS);
		}
	}

	private static GateCoreBlockEntity gate(ServerLevel level, BlockPos core) {
		level.getChunkSource().addTicketWithRadius(TicketType.DRAGON, ChunkPos.containing(core), RADIUS);
		for (int x = -RADIUS; x <= RADIUS; x++) {
			for (int z = -RADIUS; z <= RADIUS; z++) {
				level.getChunk(SectionPos.blockToSectionCoord(core.getX()) + x, SectionPos.blockToSectionCoord(core.getZ()) + z);
			}
		}
		clear(level, core);
		for (BlockPos pos : BlockPos.betweenClosed(core.offset(-8, 0, -8), core.offset(8, 0, 8))) {
			level.setBlock(pos, Blocks.SMOOTH_STONE.defaultBlockState(), Block.UPDATE_CLIENTS);
		}
		return GateCommand.build(level, core);
	}

	private static BlockPos place() {
		return new BlockPos(9_000 + NEXT.getAndIncrement() * 112, 100, 9_000);
	}

	private static void pair(GameTestHelper helper, ServerLevel there, java.util.function.Consumer<Pair> then) {
		ServerLevel level = helper.getLevel();
		GateCoreBlockEntity one = gate(level, place());
		GateCoreBlockEntity other = gate(there, place());
		// The Nether falls asleep when nobody is in it, and here nobody ever is.
		for (int tick = 1; tick < 650; tick++) {
			Wait.after(helper, tick, there::resetEmptyTime);
		}
		Wait.until(helper, "two gates without a thread", 400, () -> one.status() == MachineStatus.GATE_ALONE && other.status() == MachineStatus.GATE_ALONE, () -> {
			helper.assertTrue(GateIndex.of(level.getServer()).tie(one.id(), other.id()), "two free gates can be tied");
			Wait.until(helper, "an open gate", 30, () -> one.isOpen() && other.isOpen(), () -> {
				// What an older run may have left there wakes up a little after its chunk.
				sweep(level, one.getBlockPos());
				sweep(there, other.getBlockPos());
				then.accept(new Pair(level, there, one, other));
			});
		});
	}

	/** Thrown at the middle from the west, at the height of a chest. */
	private static <T extends Entity> T launch(Pair pair, T entity, double speed) {
		Vec3 from = pair.one.middle().add(-3, -1.2, 0);
		entity.snapTo(from.x, from.y, from.z, -90, 0);
		entity.setDeltaMovement(speed, 0.1, 0);
		pair.level.addFreshEntity(entity);
		return entity;
	}

	private static <T extends Entity> List<T> around(ServerLevel level, GateCoreBlockEntity gate, Class<T> type) {
		return level.getEntitiesOfClass(type, new AABB(gate.getBlockPos()).inflate(14, 8, 14), Entity::isAlive);
	}

	private static ServerPlayer player(GameTestHelper helper, Pair pair) {
		ServerPlayer player = helper.makeMockServerPlayerInLevel();
		player.setGameMode(GameType.SURVIVAL);
		Vec3 from = pair.one.middle().add(-3, -1.5, 0);
		player.snapTo(from.x, from.y, from.z, -90, 10);
		return player;
	}

	// ---- What crosses

	@GameTest(maxTicks = 700)
	public void itemsAndCreaturesCrossOnce(GameTestHelper helper) {
		pair(helper, helper.getLevel(), pair -> {
			ItemEntity item = launch(pair, new ItemEntity(pair.level, 0, 0, 0, new ItemStack(Items.DIAMOND, 7)), 0.22);
			item.setNoGravity(true);
			Mob cow = EntityTypes.COW.create(pair.level, EntitySpawnReason.COMMAND);
			cow.setCustomName(net.minecraft.network.chat.Component.literal("Marguerite"));
			Wait.after(helper, 20, () -> launch(pair, cow, 1.4));
			long before = pair.energy();
			Wait.after(helper, 60, () -> {
				helper.assertValueEqual(7, around(pair.there, pair.other, ItemEntity.class).stream().mapToInt(found -> found.getItem().getCount()).sum(), "diamonds on the other side");
				helper.assertTrue(around(pair.level, pair.one, ItemEntity.class).isEmpty(), "none may be left here");
				helper.assertTrue(around(pair.there, pair.other, LivingEntity.class).stream().anyMatch(found -> found.hasCustomName()), "the cow should be there with its name");
				long spent = before - pair.energy();
				helper.assertTrue(spent >= 5_500 && spent < 5_500 + 65 * 2 * GateCoreBlockEntity.UPKEEP + 2_000, "one creature and one item should be paid for, it cost " + spent);
				pair.close();
				helper.succeed();
			});
		});
	}

	/** To the Nether and back, with what it holds. */
	@GameTest(maxTicks = 700)
	public void aThrownChestCrossesWorldsWithItsContent(GameTestHelper helper) {
		ServerLevel nether = helper.getLevel().getServer().getLevel(Level.NETHER);
		if (nether == null) {
			helper.succeed();
			return;
		}
		pair(helper, nether, pair -> {
			CompoundTag content = new CompoundTag();
			BlockPos spot = pair.one.getBlockPos().offset(-6, 1, 5);
			pair.level.setBlock(spot, Blocks.CHEST.defaultBlockState(), Block.UPDATE_ALL);
			ChestBlockEntity chest = (ChestBlockEntity) pair.level.getBlockEntity(spot);
			chest.setItem(3, new ItemStack(Items.EMERALD, 11));
			content.merge(chest.saveWithFullMetadata(pair.level.registryAccess()));
			ServerPlayer owner = player(helper, pair);
			owner.snapTo(spot.getX() - 3, spot.getY(), spot.getZ());
			LiftedBlockEntity lifted = LiftedBlockEntity.create(pair.level, spot, pair.level.getBlockState(spot), content, owner);
			chest.clearContent();
			pair.level.removeBlock(spot, false);
			GloveBridge.letGo(lifted);
			launch(pair, lifted, 0.6);
			lifted.snapTo(lifted.getX() + 1.4, lifted.getY() + 0.6, lifted.getZ());
			lifted.setDeltaMovement(0.6, 0.1, 0);
			StringBuilder trace = new StringBuilder();
			for (int tick = 1; tick < 30; tick++) {
				Wait.after(helper, tick, () -> {
					for (GateCoreBlockEntity side : new GateCoreBlockEntity[] {pair.one, pair.other}) {
						for (LiftedBlockEntity block : around((ServerLevel) side.getLevel(), side, LiftedBlockEntity.class)) {
							Vec3 at = block.position().subtract(side.middle());
							trace.append(side == pair.one ? " here " : " there ").append(String.format(java.util.Locale.ROOT, "%.1f %.1f %.1f", at.x, at.y, at.z));
						}
					}
				});
			}
			Wait.after(helper, 90, () -> {
				int found = 0;
				for (BlockPos pos : BlockPos.betweenClosed(pair.other.getBlockPos().offset(-8, 0, -8), pair.other.getBlockPos().offset(8, 6, 8))) {
					if (nether.getBlockEntity(pos) instanceof ChestBlockEntity landed) {
						found += landed.countItem(Items.EMERALD);
					}
				}
				for (BlockPos pos : BlockPos.betweenClosed(pair.one.getBlockPos().offset(-8, 0, -8), pair.one.getBlockPos().offset(8, 6, 8))) {
					helper.assertFalse(pair.level.getBlockEntity(pos) instanceof ChestBlockEntity, "no chest may be left on this side");
				}
				helper.assertTrue(found == 11, "the chest should land in the Nether with its 11 emeralds, not " + found + ". Its way:" + trace);
				helper.assertTrue(around(pair.level, pair.one, LiftedBlockEntity.class).isEmpty() && around(pair.level, pair.one, ItemEntity.class).isEmpty(), "nothing may be left on this side");
				pair.close();
				helper.succeed();
			});
		});
	}

	/** So fast that no tick ever sees it inside the ball. */
	@GameTest(maxTicks = 700)
	public void aSailNeverMissesTheGate(GameTestHelper helper) {
		pair(helper, helper.getLevel(), pair -> {
			ServerPlayer player = player(helper, pair);
			Wait.after(helper, 2, () -> player.snapTo(player.getX() + 6, player.getY(), player.getZ(), -90, 10));
			Wait.after(helper, 5, () -> {
				helper.assertTrue(player.position().closerThan(pair.other.middle(), 4), "the player should be at the other gate, and is at " + player.position().subtract(pair.other.middle()));
				helper.assertTrue(player.getX() > pair.other.middle().x + 1, "and come out on the far side of it");
				pair.close();
				helper.succeed();
			});
		});
	}

	@GameTest(maxTicks = 700)
	public void petsAndLedAnimalsFollowTheirPlayer(GameTestHelper helper) {
		pair(helper, helper.getLevel(), pair -> {
			ServerPlayer player = player(helper, pair);
			Wolf wolf = EntityTypes.WOLF.create(pair.level, EntitySpawnReason.COMMAND);
			wolf.tame(player);
			wolf.setOrderedToSit(false);
			wolf.setNoAi(true);
			Wolf sitting = EntityTypes.WOLF.create(pair.level, EntitySpawnReason.COMMAND);
			sitting.tame(player);
			sitting.setOrderedToSit(true);
			sitting.setNoAi(true);
			Mob horse = EntityTypes.HORSE.create(pair.level, EntitySpawnReason.COMMAND);
			horse.setNoAi(true);
			Vec3 here = pair.one.middle().add(-4, -1.5, 0);
			wolf.snapTo(here.x, here.y, here.z + 2);
			sitting.snapTo(here.x, here.y, here.z - 3);
			horse.snapTo(here.x - 2, here.y, here.z);
			List.of(wolf, sitting, horse).forEach(pair.level::addFreshEntity);
			horse.setLeashedTo(player, true);
			Wait.after(helper, 3, () -> {
				// Enough for the player, not for the three of them: then nobody goes.
				pair.one.energy().setAmount(6_000);
				pair.other.energy().setAmount(6_000);
				player.snapTo(player.getX() + 3, player.getY(), player.getZ(), -90, 10);
			});
			Wait.after(helper, 6, () -> {
				helper.assertTrue(player.position().closerThan(pair.one.middle(), 5) && wolf.position().closerThan(pair.one.middle(), 8), "nobody leaves when the gate cannot take them all");
				helper.assertTrue(horse.getLeashHolder() == player, "and the lead holds");
				helper.assertTrue(pair.one.energy().amount() > 5_000, "for free: " + pair.one.energy().amount());
				pair.one.energy().setAmount(pair.one.energy().capacity());
				player.setPortalCooldown(0);
				player.snapTo(here.x + 1, here.y, here.z, -90, 10);
			});
			Wait.after(helper, 9, () -> player.snapTo(player.getX() + 3, player.getY(), player.getZ(), -90, 10));
			Wait.after(helper, 14, () -> {
				helper.assertTrue(player.position().closerThan(pair.other.middle(), 5), "with enough, the player goes");
				helper.assertTrue(wolf.position().closerThan(pair.other.middle(), 5), "the wolf should have followed");
				helper.assertTrue(sitting.position().closerThan(pair.one.middle(), 8), "the one that sits stays");
				helper.assertTrue(horse.position().closerThan(pair.other.middle(), 5) && horse.getLeashHolder() == player, "the horse should have followed, still on its lead");
				helper.assertTrue(around(pair.level, pair.one, ItemEntity.class).isEmpty(), "and no lead is left behind");
				pair.close();
				helper.succeed();
			});
		});
	}

	/** On a horse: the animals of the rider come along all the same. */
	@GameTest(maxTicks = 700)
	public void theAnimalsOfARiderFollowToo(GameTestHelper helper) {
		pair(helper, helper.getLevel(), pair -> {
			ServerPlayer player = player(helper, pair);
			Mob horse = EntityTypes.HORSE.create(pair.level, EntitySpawnReason.COMMAND);
			horse.setNoAi(true);
			Wolf wolf = EntityTypes.WOLF.create(pair.level, EntitySpawnReason.COMMAND);
			wolf.tame(player);
			wolf.setOrderedToSit(false);
			wolf.setNoAi(true);
			Vec3 here = pair.one.middle().add(-3, -1.5, 0);
			horse.snapTo(here.x, here.y, here.z, -90, 0);
			wolf.snapTo(here.x - 1, here.y, here.z + 2);
			pair.level.addFreshEntity(horse);
			pair.level.addFreshEntity(wolf);
			helper.assertTrue(player.startRiding(horse), "the player mounts");
			Wait.after(helper, 3, () -> horse.snapTo(here.x + 3, here.y, here.z, -90, 0));
			Wait.after(helper, 8, () -> {
				helper.assertTrue(horse.position().closerThan(pair.other.middle(), 5) && player.getVehicle() == horse, "the rider and its horse cross together");
				helper.assertTrue(wolf.position().closerThan(pair.other.middle(), 6), "and the wolf follows them, it is at " + wolf.position().subtract(pair.other.middle()));
				pair.close();
				helper.succeed();
			});
		});
	}

	/** A led animal in a boat that leaves without its holder: the lead falls here, it never stretches through. */
	@GameTest(maxTicks = 700)
	public void aLedPassengerLeavesItsLeadBehind(GameTestHelper helper) {
		pair(helper, helper.getLevel(), pair -> {
			ServerPlayer holder = player(helper, pair);
			Vec3 here = pair.one.middle().add(-3, -1.5, 0);
			holder.snapTo(here.x, here.y, here.z + 3);
			Entity boat = EntityTypes.OAK_BOAT.create(pair.level, EntitySpawnReason.COMMAND);
			boat.setNoGravity(true);
			boat.snapTo(here.x, here.y, here.z, -90, 0);
			Mob pig = EntityTypes.PIG.create(pair.level, EntitySpawnReason.COMMAND);
			pig.setNoAi(true);
			pig.snapTo(here.x, here.y, here.z);
			pair.level.addFreshEntity(boat);
			pair.level.addFreshEntity(pig);
			helper.assertTrue(pig.startRiding(boat, true, true), "the pig boards");
			pig.setLeashedTo(holder, true);
			Wait.after(helper, 3, () -> boat.snapTo(here.x + 3, here.y, here.z, -90, 0));
			Wait.after(helper, 8, () -> {
				helper.assertTrue(boat.position().closerThan(pair.other.middle(), 5), "the boat crosses");
				helper.assertFalse(pig.isLeashed(), "without a lead that stretches between two gates");
				helper.assertTrue(around(pair.level, pair.one, ItemEntity.class).stream().anyMatch(found -> found.getItem().is(Items.LEAD)), "the lead is on this side");
				pair.close();
				helper.succeed();
			});
		});
	}

	@GameTest(maxTicks = 700)
	public void parcelsAndEnergyKeepTheirCount(GameTestHelper helper) {
		pair(helper, helper.getLevel(), pair -> {
			pair.one.setItem(0, new ItemStack(Items.IRON_INGOT, 64));
			pair.one.setItem(1, new ItemStack(Items.IRON_INGOT, 64));
			pair.one.setItem(2, new ItemStack(Items.GOLD_INGOT, 5));
			pair.other.setItem(3, new ItemStack(Items.IRON_INGOT, 60));
			pair.other.setItem(4, new ItemStack(Items.DIRT, 64));
			pair.other.energy().setAmount(10_000);
			long before = pair.energy();
			for (int tick = 1; tick < 80; tick++) {
				Wait.after(helper, tick, () -> helper.assertValueEqual(188, pair.one.countItem(Items.IRON_INGOT) + pair.other.countItem(Items.IRON_INGOT), "iron on both sides, at any moment"));
			}
			Wait.after(helper, 80, () -> {
				helper.assertValueEqual(128, pair.other.countItem(Items.IRON_INGOT), "iron that has arrived in what room there was");
				helper.assertValueEqual(60, pair.one.countItem(Items.IRON_INGOT), "iron that waits");
				helper.assertValueEqual(5, pair.one.countItem(Items.GOLD_INGOT) + pair.other.countItem(Items.GOLD_INGOT), "gold");
				helper.assertTrue(pair.other.energy().amount() > 100_000, "the full one must feed the empty one, it has " + pair.other.energy().amount());
				helper.assertTrue(pair.energy() < before && pair.energy() > before * 0.9, "a little is lost on the way, nothing is made");
				pair.close();
				helper.succeed();
			});
		});
	}

	// ---- What is refused, for free

	@GameTest(maxTicks = 700)
	public void aRefusalCostsNothing(GameTestHelper helper) {
		pair(helper, helper.getLevel(), pair -> {
			// A wall just behind the other ball, and nothing of the kind on this side.
			for (BlockPos pos : BlockPos.betweenClosed(pair.other.getBlockPos().offset(1, 1, -1), pair.other.getBlockPos().offset(2, 3, 1))) {
				pair.there.setBlock(pos, Blocks.OBSIDIAN.defaultBlockState(), Block.UPDATE_ALL);
			}
			Wait.after(helper, 4, () -> {
				helper.assertFalse(pair.one.isOpen(), "with something in its middle, a gate is not whole");
				for (BlockPos pos : BlockPos.betweenClosed(pair.other.getBlockPos().offset(1, 1, -1), pair.other.getBlockPos().offset(1, 3, 1))) {
					pair.there.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
				}
			});
			Wait.after(helper, 6, () -> Wait.until(helper, "a gate that opens again", 80, pair.one::isOpen, () -> {
				ServerPlayer player = player(helper, pair);
				long before = pair.energy();
				Wait.after(helper, 2, () -> player.snapTo(player.getX() + 3, player.getY(), player.getZ(), -90, 10));
				Wait.after(helper, 4, () -> {
					// One block of air is left between the ball and the wall: enough for a player, not for a horse.
					helper.assertTrue(player.position().closerThan(pair.other.middle(), 4), "a player still fits");
					player.setPortalCooldown(0);
				});
				Mob ghast = EntityTypes.RAVAGER.create(pair.level, EntitySpawnReason.COMMAND);
				ghast.setNoAi(true);
				Wait.after(helper, 10, () -> {
					long paid = pair.energy();
					Vec3 from = pair.one.middle().add(-3, -1.5, 0);
					ghast.snapTo(from.x, from.y, from.z, -90, 0);
					pair.level.addFreshEntity(ghast);
					Wait.after(helper, 2, () -> ghast.snapTo(from.x + 3, from.y, from.z, -90, 0));
					Wait.after(helper, 6, () -> {
						helper.assertTrue(ghast.position().closerThan(pair.one.middle(), 6), "too big for the exit, it stays, and not at " + ghast.position().subtract(pair.one.middle()) + " or " + ghast.position().subtract(pair.other.middle()) + ", removed " + ghast.getRemovalReason());
						helper.assertTrue(paid - pair.energy() < 6 * 2 * GateCoreBlockEntity.UPKEEP + 200, "and pays nothing: " + (paid - pair.energy()));
						helper.assertTrue(before - paid >= 5_000, "the player did pay");
						pair.close();
						helper.succeed();
					});
				});
			}));
		});
	}

	@GameTest(maxTicks = 700)
	public void bothEndsMustBeReady(GameTestHelper helper) {
		pair(helper, helper.getLevel(), pair -> {
			BlockPos lever = pair.other.getBlockPos().offset(3, 0, 0);
			pair.there.setBlock(lever, Blocks.REDSTONE_BLOCK.defaultBlockState(), Block.UPDATE_ALL);
			Wait.after(helper, 25, () -> {
				helper.assertTrue(pair.one.status() == MachineStatus.GATE_CLOSED && pair.other.status() == MachineStatus.GATE_CLOSED, "a signal on one side closes both");
				pair.there.setBlock(lever, Blocks.SMOOTH_STONE.defaultBlockState(), Block.UPDATE_ALL);
			});
			Wait.after(helper, 50, () -> {
				helper.assertTrue(pair.one.isOpen(), "and opens again without it");
				pair.there.destroyBlock(pair.other.getBlockPos().offset(2, 3, 2), false);
			});
			Wait.after(helper, 60, () -> {
				helper.assertValueEqual(MachineStatus.GATE_BROKEN, pair.one.status(), "status when the other one lost a claw");
				pair.there.setBlock(pair.other.getBlockPos().offset(2, 3, 2), ModBlocks.GATE_CLAW.defaultBlockState(), Block.UPDATE_ALL);
				pair.one.energy().setAmount(0);
				pair.other.energy().setAmount(0);
			});
			Wait.after(helper, 80, () -> {
				helper.assertValueEqual(MachineStatus.GATE_HUNGRY, pair.one.status(), "status without energy");
				helper.assertTrue(pair.one.cut(pair.level), "a thread can be cut");
				helper.assertFalse(pair.other.cut(pair.there), "but only once");
			});
			Wait.after(helper, 90, () -> {
				helper.assertTrue(pair.one.status() == MachineStatus.GATE_ALONE && pair.other.status() == MachineStatus.GATE_ALONE, "then both are alone");
				pair.close();
				helper.succeed();
			});
		});
	}

	// ---- Who is who

	/** Taken away and put down somewhere else, it is still the same gate. A copy is not. */
	@GameTest(maxTicks = 700)
	public void aMovedGateKeepsItsThreadAndACopyDoesNot(GameTestHelper helper) {
		pair(helper, helper.getLevel(), pair -> {
			BlockPos pos = pair.other.getBlockPos();
			UUID name = pair.other.id();
			List<ItemStack> drops = Block.getDrops(pair.there.getBlockState(pos), pair.there, pos, pair.other, null, ItemStack.EMPTY);
			helper.assertTrue(drops.size() == 1 && name.equals(drops.getFirst().get(ModComponents.GATE)), "the core in the bag must remember which gate it is");
			CompoundTag copied = pair.other.saveWithFullMetadata(pair.there.registryAccess());
			BlockPos beside = pos.offset(0, 0, 7);
			pair.there.setBlock(beside, ModBlocks.GATE_CORE.defaultBlockState(), Block.UPDATE_ALL);
			pair.there.removeBlockEntity(beside);
			pair.there.setBlockEntity(BlockEntity.loadStatic(beside, pair.there.getBlockState(beside), copied, pair.there.registryAccess()));
			Wait.after(helper, 5, () -> {
				GateCoreBlockEntity copy = (GateCoreBlockEntity) pair.there.getBlockEntity(beside);
				helper.assertFalse(name.equals(copy.id()), "a copy must get a name of its own");
				helper.assertTrue(pair.one.isOpen(), "and the real one keeps its thread");
				pair.there.removeBlock(pos, false);
			});
			Wait.after(helper, 10, () -> {
				GateIndex index = GateIndex.of(pair.level.getServer());
				helper.assertTrue(pair.one.status() == MachineStatus.GATE_CARRIED, "with the other one in a bag, it says " + pair.one.status() + ", the list says " + index.get(pair.one.id()) + " and " + index.get(name));
				pair.there.setBlock(pos, ModBlocks.GATE_CORE.defaultBlockState(), Block.UPDATE_ALL);
				pair.there.getBlockEntity(pos).applyComponentsFromItemStack(drops.getFirst());
			});
			Wait.after(helper, 30, () -> {
				helper.assertTrue(pair.one.isOpen(), "put down again, it is found again: " + pair.one.status());
				pair.close();
				clear(pair.there, pos);
				helper.succeed();
			});
		});
	}

	/** The glove takes the block without breaking it: the list of the gates must hear of it all the same. */
	@GameTest(maxTicks = 900)
	public void aGateCarriedByTheGloveKeepsItsNameWhereverItLands(GameTestHelper helper) {
		pair(helper, helper.getLevel(), pair -> {
			BlockPos from = pair.other.getBlockPos();
			UUID name = pair.other.id();
			ServerPlayer player = player(helper, pair);
			LiftedBlockEntity lifted = GloveBridge.lift(player, from);
			helper.assertTrue(lifted != null, "the glove takes a core");
			lifted.discard();
			// Nobody may keep the old place awake.
			pair.level.getServer().getPlayerList().remove(player);
			pair.there.getChunkSource().removeTicketWithRadius(TicketType.DRAGON, ChunkPos.containing(from), RADIUS);
			Wait.until(helper, "the old place asleep", 700, () -> !Cluster.isPresent(pair.there, from), () -> {
				GateIndex index = GateIndex.of(pair.level.getServer());
				UUID settled = index.settle(pair.level.getServer(), name, GlobalPos.of(pair.there.dimension(), from.above(20)));
				helper.assertValueEqual(name, settled, "name of the gate where it lands");
				helper.assertTrue(index.partner(name) != null && index.partner(name).id().equals(pair.one.id()), "and the same partner");
				pair.close();
				helper.succeed();
			});
		});
	}

	/** The thread itself: two clicks, and it comes back when it is cut. */
	@GameTest(maxTicks = 700)
	public void aThreadTiesOnlyFreeGates(GameTestHelper helper) {
		pair(helper, helper.getLevel(), pair -> {
			GateIndex index = GateIndex.of(pair.level.getServer());
			UUID stranger = UUID.randomUUID();
			helper.assertFalse(index.tie(pair.one.id(), pair.other.id()), "already tied");
			helper.assertFalse(index.tie(pair.one.id(), stranger), "nobody knows this one");
			helper.assertTrue(new ItemStack(ModItems.SPACE_THREAD).getMaxStackSize() == 16, "threads can be kept together");
			pair.close();
			helper.succeed();
		});
	}

	// ---- What it costs

	@GameTest(maxTicks = 700)
	public void eightGatesCostAlmostNothing(GameTestHelper helper) {
		java.util.List<Pair> pairs = new java.util.ArrayList<>();
		for (int count = 0; count < 4; count++) {
			pair(helper, helper.getLevel(), pairs::add);
		}
		Wait.until(helper, "four pairs of gates", 450, () -> pairs.size() == 4, () -> {
			ServerPlayer watcher = player(helper, pairs.getFirst());
			double best = Double.MAX_VALUE;
			for (int round = 0; round < 5; round++) {
				long start = System.nanoTime();
				for (int tick = 0; tick < 200; tick++) {
					for (Pair pair : pairs) {
						pair.one.serverTick(pair.level);
						pair.other.serverTick(pair.there);
					}
				}
				best = Math.min(best, (System.nanoTime() - start) / 200 / 1.0E6);
			}
			Protostar.LOGGER.info("Benchmark: eight open gates, one of them watched and drawn, {} ms for each tick", String.format(java.util.Locale.ROOT, "%.3f", best));
			helper.assertTrue(best < 0.5, "eight gates should stay under half a millisecond, not " + best);
			helper.assertTrue(pairs.getFirst().one.window().picture().length == GatePayloads.WIDTH * GatePayloads.HEIGHT, "the other side should have been drawn for " + watcher.getName().getString());
			pairs.forEach(Pair::close);
			helper.succeed();
		});
	}

	static {
		// Only for the reader: north is where the first claw stands.
		if (GateClawBlock.corner(new BlockPos(-2, 3, -2)) != Direction.NORTH) {
			throw new AssertionError("the claws are turned the wrong way");
		}
	}
}
