package fr.vyral.protostar.test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.function.BooleanSupplier;
import net.minecraft.gametest.framework.GameTestHelper;

/**
 * Far away chunks wake up when they can: the tests that need them wait for what they need, and not for a number of ticks.
 * One step may also prepare the next ones, which the game itself does not like. The first call must come from the test,
 * and not from a step.
 */
public final class Wait {
	private record Step(long at, Runnable action) {
	}

	private static final Map<GameTestHelper, Wait> WAITING = new WeakHashMap<>();

	private final List<Step> steps = new ArrayList<>();
	private long now;

	private Wait() {
	}

	private static Wait of(GameTestHelper helper) {
		Wait known = WAITING.get(helper);
		if (known == null) {
			known = new Wait();
			WAITING.put(helper, known);
			Wait own = known;
			helper.onEachTick(own::tick);
		}
		return known;
	}

	private void tick() {
		now++;
		for (Step step : List.copyOf(steps)) {
			if (step.at <= now && steps.remove(step)) {
				step.action.run();
			}
		}
	}

	public static void after(GameTestHelper helper, int ticks, Runnable then) {
		Wait wait = of(helper);
		wait.steps.add(new Step(wait.now + Math.max(1, ticks), then));
	}

	public static void until(GameTestHelper helper, String what, int most, BooleanSupplier ready, Runnable then) {
		after(helper, 1, () -> {
			if (ready.getAsBoolean()) {
				then.run();
				return;
			}
			helper.assertTrue(most > 0, what + " never came");
			until(helper, what, most - 1, ready, then);
		});
	}
}
