package se.metacraft.winter_dungeons.mc.model;

import de.tomalbrc.bil.core.model.Model;
import de.tomalbrc.bil.file.bbmodel.BbElement;
import de.tomalbrc.bil.file.bbmodel.BbModel;
import de.tomalbrc.bil.file.bbmodel.BbOutliner;
import de.tomalbrc.bil.file.extra.BbModelUtils;
import de.tomalbrc.bil.file.importer.BbModelImporter;
import de.tomalbrc.bil.file.loader.BbModelLoader;
import net.minecraft.resources.Identifier;
import org.joml.Vector3f;
import se.metacraft.winter_dungeons.mc.DungeonsMod;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * The Blockbench models of the mobs and what they throw ({@code model/dungeons/<name>.bbmodel}, made by
 * {@code tools/krampus/convert.py}). Loading one also puts its textures in the shared resource pack, so all are loaded
 * at mod init; BIL doesn't keep them.
 */
public final class DungeonModels {
	public static final List<String> NAMES = List.of("krampus", "evil_elf", "evil_snowman", "toy_soldier", "cursed_reindeer",
			"cursed_caroler", "frost_golem", "gingerbread_arbalist", "gingerbread_bolt", "ghost_reindeer", "ice_patch",
			"present_bomb", "snowball_projectile");
	private static final Map<String, Model> MODELS = NAMES.stream().collect(Collectors.toUnmodifiableMap(Function.identity(),
			name -> new Loader().loadResource(Identifier.fromNamespaceAndPath(DungeonsMod.NAMESPACE, name))));

	private DungeonModels() {
	}

	/**
	 * BIL shrinks a bone that is too big for an item model until it just fits, but rounding can leave it a hair outside.
	 * Clients then refuse the whole bone (Krampus' fire breath had no texture), so it is put back inside.
	 */
	private static final class Loader extends BbModelLoader {
		private static final float LOWEST = -16;
		private static final float HIGHEST = 32;

		@Override
		public Model load(InputStream input, String name) {
			BbModel model = GSON.fromJson(new InputStreamReader(input, StandardCharsets.UTF_8), BbModel.class);
			model.modelIdentifier = name;
			return new BbModelImporter(model) {
				@Override
				protected Identifier generateModel(BbOutliner bone) {
					for (BbElement cube : BbModelUtils.elementsForOutliner(model, bone, BbElement.ElementType.CUBE_MODEL)) {
						cube.from.max(new Vector3f(LOWEST)).min(new Vector3f(HIGHEST));
						cube.to.max(new Vector3f(LOWEST)).min(new Vector3f(HIGHEST));
					}
					return super.generateModel(bone);
				}
			}.importModel();
		}
	}

	/** Loads them all by loading this class. */
	public static void init() {
	}

	public static Model get(String name) {
		Model model = MODELS.get(name);
		if (model == null) {
			throw new IllegalArgumentException("no model " + name);
		}
		return model;
	}
}
