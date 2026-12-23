package fr.vyral.protostar.client.screen;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import fr.vyral.protostar.Protostar;
import fr.vyral.protostar.multiblock.Blueprint;
import fr.vyral.protostar.multiblock.Blueprints;
import java.io.IOException;
import java.io.Reader;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

/** The stars of one tier, read from assets/protostar/observatory. */
public record Constellation(String name, List<Star> stars) {
	public record Star(String constellation, String name, int x, int y, ItemStack icon, boolean goal, List<String> parents, @Nullable Recipe recipe, @Nullable Blueprint blueprint) {
		Identifier advancement() {
			return Protostar.id(constellation + "/" + name);
		}

		Component title() {
			return Component.translatable("star.protostar." + constellation + "." + name);
		}

		Component description() {
			return Component.translatable("star.protostar." + constellation + "." + name + ".description");
		}
	}

	/** @param laps the turns around a star, for what comes out of a stellar forge. 0 for the crafting table */
	public record Recipe(List<List<ItemStack>> rows, ItemStack result, int laps) {
	}

	public static Constellation load(String name) {
		List<Star> stars = new ArrayList<>();
		Identifier file = Protostar.id("observatory/" + name + ".json");
		try (Reader reader = Minecraft.getInstance().getResourceManager().openAsReader(file)) {
			for (JsonElement element : JsonParser.parseReader(reader).getAsJsonObject().getAsJsonArray("stars")) {
				JsonObject json = element.getAsJsonObject();
				List<String> parents = new ArrayList<>();
				json.getAsJsonArray("parents").forEach(parent -> parents.add(parent.getAsString()));
				stars.add(new Star(name, json.get("name").getAsString(), json.get("x").getAsInt(), json.get("y").getAsInt(), stack(json.get("icon").getAsString(), 1),
						json.get("goal").getAsBoolean(), parents, json.has("recipe") ? recipe(json.getAsJsonObject("recipe")) : null,
						json.has("blueprint") ? Blueprints.byId(json.get("blueprint").getAsString()) : null));
			}
		} catch (IOException | JsonParseException | IllegalStateException exception) {
			Protostar.LOGGER.error("Cannot read the constellation {}", file, exception);
		}
		return new Constellation(name, List.copyOf(stars));
	}

	private static Recipe recipe(JsonObject json) {
		List<List<ItemStack>> rows = new ArrayList<>();
		for (JsonElement row : json.getAsJsonArray("rows")) {
			List<ItemStack> cells = new ArrayList<>();
			((JsonArray) row).forEach(cell -> cells.add(cell(cell.getAsString())));
			rows.add(cells);
		}
		return new Recipe(rows, stack(json.get("result").getAsString(), json.get("count").getAsInt()), json.has("laps") ? json.get("laps").getAsInt() : 0);
	}

	/** An item, with its number after a space when there are several. */
	private static ItemStack cell(String text) {
		String[] parts = text.split(" ");
		return stack(parts[0], parts.length > 1 ? Integer.parseInt(parts[1]) : 1);
	}

	private static ItemStack stack(String id, int count) {
		return id.isEmpty() ? ItemStack.EMPTY : new ItemStack(BuiltInRegistries.ITEM.getValue(Identifier.parse(id)), count);
	}
}
