package fr.vyral.protostar.client.datagen;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import fr.vyral.protostar.Protostar;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import net.fabricmc.fabric.api.datagen.v1.FabricPackOutput;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.data.CachedOutput;
import net.minecraft.data.DataProvider;
import net.minecraft.world.item.Item;

/** Writes the map of the Observatory: where each star is, what it shows, and how to craft its item. */
final class ModObservatoryProvider implements DataProvider {
	private final Path file;

	ModObservatoryProvider(FabricPackOutput output) {
		file = output.getOutputFolder().resolve("assets/" + Protostar.MOD_ID + "/observatory/spark.json");
	}

	@Override
	public CompletableFuture<?> run(CachedOutput cache) {
		JsonArray stars = new JsonArray();
		List<Stars.Star> all = new ArrayList<>();
		all.add(Stars.ROOT);
		all.addAll(Stars.SPARK);
		for (Stars.Star star : all) {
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
				json.add("recipe", recipe(Crafting.SHAPED.get(star.recipe())));
			}
			stars.add(json);
		}
		JsonObject root = new JsonObject();
		root.add("stars", stars);
		return DataProvider.saveStable(cache, root, file);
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

	private static String id(Item item) {
		return BuiltInRegistries.ITEM.getKey(item).toString();
	}

	@Override
	public String getName() {
		return "Protostar observatory";
	}
}
