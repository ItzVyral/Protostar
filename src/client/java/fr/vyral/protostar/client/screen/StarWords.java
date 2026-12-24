package fr.vyral.protostar.client.screen;

import fr.vyral.protostar.star.StarPhase;
import fr.vyral.protostar.star.StarView;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.network.chat.Component;

/** The name of a star and its three values, the same words everywhere. */
final class StarWords {
	private StarWords() {
	}

	static Component name(StarView star) {
		Component stage = Component.translatable(star.stage().translationKey());
		return star.name().isEmpty() ? stage : Component.translatable("overlay.protostar.star_name", star.name(), stage);
	}

	static List<Component> describe(StarView star) {
		List<Component> lines = new ArrayList<>();
		lines.add(name(star).copy().withColor(Theme.TITLE & 0xFFFFFF));
		lines.add(Component.translatable("gui.protostar.mass", String.format(Locale.ROOT, "%.1f", star.mass())).withColor(Theme.TEXT & 0xFFFFFF));
		lines.add(Component.translatable("gui.protostar.kelvin", Theme.number(Math.round(star.kelvin() / 10) * 10L)).withColor(0xFFA04A));
		lines.add(Component.translatable("gui.protostar.stability", Math.round(star.stability() * 100)).withColor(star.phase() == StarPhase.ALARM ? 0xFF6A3D : Theme.MAGNETISM & 0xFFFFFF));
		if (star.quasar().best().ticks() > 0) {
			int seconds = star.quasar().best().ticks() / 20;
			lines.add(Component.translatable("gui.protostar.quasar.best", seconds / 60, String.format(Locale.ROOT, "%02d", seconds % 60), Theme.number(star.quasar().best().energy())).withColor(0x8FC7FF));
		}
		return lines;
	}
}
