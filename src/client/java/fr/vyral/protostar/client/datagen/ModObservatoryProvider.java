package fr.vyral.protostar.client.datagen;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import fr.vyral.protostar.Protostar;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import net.fabricmc.fabric.api.datagen.v1.FabricPackOutput;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.data.CachedOutput;
import net.minecraft.data.DataProvider;
import net.minecraft.world.item.Item;

/** Writes the map of the Observatory: where each star is, what it shows, and how to craft its item. */
final class ModObservatoryProvider implements DataProvider {
	private final Path folder;

	ModObservatoryProvider(FabricPackOutput output) {
		folder = output.getOutputFolder().resolve("assets/" + Protostar.MOD_ID + "/observatory");
	}

	@Override
	public CompletableFuture<?> run(CachedOutput cache) {
		return CompletableFuture.allOf(Stars.tiers().stream().map(tier -> save(cache, tier)).toArray(CompletableFuture[]::new));
	}

	private CompletableFuture<?> save(CachedOutput cache, List<Stars.Star> tier) {
		JsonArray stars = new JsonArray();
		for (Stars.Star star : tier) {
			JsonObject json = new JsonObject();
			json.addProperty("name", star.name());
			json.addProperty("x", star.x());
			json.addProperty("y", star.y());
			json.addProperty("icon", id(star.icon()));
			json.addProperty("goal", star.goal());
			JsonArray parents = new JsonArray();
			star.parents().forEach(parents::add);
			json.add("parents", parents);
			if (star.recipe() != null) {
				json.add("recipe", Crafting.SHAPED.containsKey(star.recipe()) ? recipe(Crafting.SHAPED.get(star.recipe())) : recipe(Forging.WORKS.get(star.recipe())));
			}
			if (Stars.BLUEPRINTS.containsKey(star.path())) {
				json.addProperty("blueprint", Stars.BLUEPRINTS.get(star.path()));
			}
			stars.add(json);
		}
		JsonObject root = new JsonObject();
		root.add("stars", stars);
		return DataProvider.saveStable(cache, root, folder.resolve(tier.getFirst().tier() + ".json"));
	}

	private static JsonObject recipe(Crafting.Shaped recipe) {
		JsonObject json = new JsonObject();
		json.addProperty("result", id(recipe.result()));
		json.addProperty("count", recipe.count());
		JsonArray rows = new JsonArray();
		for (String row : recipe.pattern()) {
			JsonArray cells = new JsonArray();
			for (char letter : row.toCharArray()) {
				cells.add(letter == ' ' ? "" : id(recipe.keys().get(letter).shown()));
			}
			rows.add(cells);
		}
		json.add("rows", rows);
		return json;
	}

	/** The four claws of a forge, two by two. */
	private static JsonObject recipe(Forging.Work work) {
		JsonObject json = new JsonObject();
		json.addProperty("result", id(work.result()));
		json.addProperty("count", work.count());
		json.addProperty("laps", work.laps());
		JsonArray rows = new JsonArray();
		for (int row = 0; row < 2; row++) {
			JsonArray cells = new JsonArray();
			for (int slot = row * 2; slot < row * 2 + 2; slot++) {
				Forging.Piece piece = slot < work.pieces().size() ? work.pieces().get(slot) : null;
				cells.add(piece == null ? "" : piece.count() > 1 ? id(piece.shown()) + " " + piece.count() : id(piece.shown()));
			}
			rows.add(cells);
		}
		json.add("rows", rows);
		return json;
	}

	private static String id(Item item) {
		return BuiltInRegistries.ITEM.getKey(item).toString();
	}

	@Override
	public String getName() {
		return "Protostar observatory";
	}
}
