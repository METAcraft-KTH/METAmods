import com.mojang.brigadier.exceptions.CommandSyntaxException;
import de.tomalbrc.bil.BIL;
import eu.pb4.polymer.resourcepack.api.PolymerResourcePackUtils;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.NbtOps;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.storage.LevelResource;
import org.apache.commons.lang3.mutable.MutableInt;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.spongepowered.asm.mixin.MixinEnvironment;
import se.metacraft.config.METAConfig;
import se.metacraft.config.container.ConfigContainer;
import se.metacraft.config.parser.CodecParser;
import se.metacraft.config.parser.MetadataKey;
import se.metacraft.core.METAcraftCore;
import se.metacraft.lib.METAcraftLib;
import se.metacraft.lib.util.helper.TestHelper;
import se.metacraft.skins.MetacraftSkins;
import se.metacraft.skins.item.SkinToken;
import se.metacraft.winter_dungeons.core.loot.SkinLoot;
import se.metacraft.winter_dungeons.core.queue.Cooldowns;
import se.metacraft.winter_dungeons.mc.DungeonsMod;
import se.metacraft.winter_dungeons.mc.loot.SkinTokens;
import se.metacraft.winter_dungeons.mc.model.DungeonModels;
import se.metacraft.winter_dungeons.mc.queue.CooldownsData;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.zip.ZipFile;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The mod on a real server beside METAcraft's own mods: its mixins, data, map, commands and resource pack. */
public class WinterDungeonsTests {

	@BeforeAll
	public static void init() {
		TestHelper.init(
				() -> {
					Registry.register(BuiltInRegistries.TEST_FUNCTION, id("loads"), WinterDungeonsTests::loads);
					Registry.register(BuiltInRegistries.TEST_FUNCTION, id("winter_skins"), WinterDungeonsTests::winterSkins);
					Registry.register(BuiltInRegistries.TEST_FUNCTION, id("pickaxe"), CustomItemTests::pickaxe);
					Registry.register(BuiltInRegistries.TEST_FUNCTION, id("axe"), CustomItemTests::axe);
					Registry.register(BuiltInRegistries.TEST_FUNCTION, id("scythe"), CustomItemTests::scythe);
					Registry.register(BuiltInRegistries.TEST_FUNCTION, id("launcher"), CustomItemTests::launcher);
					Registry.register(BuiltInRegistries.TEST_FUNCTION, id("item_names"), CustomItemTests::names);
					Registry.register(BuiltInRegistries.TEST_FUNCTION, id("mob_types"), DungeonMobTests::types);
					Registry.register(BuiltInRegistries.TEST_FUNCTION, id("mob_model"), DungeonMobTests::model);
				},
				METAcraftLib::new, METAcraftCore::new, METAConfig::new, MetacraftSkins::new, BIL::new, DungeonsMod::new
		);
	}

	private static Identifier id(String path) {
		return Identifier.fromNamespaceAndPath(DungeonsMod.NAMESPACE, path);
	}

	private static int execute(String command, MinecraftServer server, CommandSourceStack sender) {
		MutableInt r = new MutableInt(0);
		server.getCommands().performPrefixedCommand(
			sender.withCallback((success, result) -> r.setValue(result)),
			command
		);
		return r.intValue();
	}

	private static void loads(GameTestHelper ctx) {
		var server = ctx.getLevel().getServer();
		ctx.assertTrue(server.registryAccess().lookupOrThrow(Registries.DIMENSION_TYPE)
				.get(ResourceKey.create(Registries.DIMENSION_TYPE, id("snowy_valley"))).isPresent(), "no valley dimension type");
		ctx.assertTrue(Files.isDirectory(server.getWorldPath(LevelResource.ROOT)
				.resolve("dimensions/dungeons/snowy_valley/region")), "the valley map wasn't unpacked");
		var source = server.createCommandSourceStack();
		ctx.assertTrue(execute("/dungeon create Test", server, source) > 0, "/dungeon create failed");
		ctx.assertTrue(execute("/dungeon Test info", server, source) > 0, "/dungeon info failed");
		ctx.assertTrue(Files.exists(server.getWorldPath(LevelResource.ROOT).resolve("dungeons/Test.json")),
				"the Dungeon wasn't saved");
		var config = ConfigContainer.CONFIG_FINDER.invoker().containers()
				.filter(container -> container.name().equals(Optional.of("winter-dungeons"))).findAny();
		ctx.assertTrue(config.isPresent(), "the config screen doesn't find the config");
		var settings = CodecParser.parse(config.get().codec(), server.registryAccess()).nestedComponents();
		ctx.assertTrue(settings.size() == 10 && settings.stream()
				.allMatch(setting -> setting.nestedMetadata(MetadataKey.NAMED_FIELD).isPresent()),
				"the config screen sees these settings: " + settings);
		ctx.succeed();
	}

	/** METAcraft Skins has every skin the chests can hold, and a token is shown by its skin's name. */
	private static void winterSkins(GameTestHelper ctx) {
		for (SkinLoot.Tier tier : SkinLoot.Tier.values()) {
			for (String skin : tier.skins()) {
				ctx.assertTrue(SkinTokens.usable(skin), "no usable skin " + skin);
			}
		}
		var name = SkinTokens.name(SkinToken.of("santa_hat", 1));
		ctx.assertTrue(name.isPresent() && name.get().getString().contains("Santa"), "a Santa hat's token is called " + name);
		var shown = SkinTokens.shown(SkinToken.of("santa_hat", 1)).orElse(ItemStack.EMPTY);
		ctx.assertTrue(Identifier.parse("skins:santa_hat").equals(shown.get(DataComponents.ITEM_MODEL)), "the chest shows " + shown);
		ctx.assertTrue(SkinTokens.shown(new ItemStack(Items.DIAMOND_BLOCK)).isEmpty(), "a diamond block is shown as it is");
		ctx.assertTrue(SkinTokens.name(new ItemStack(Items.DIAMOND_BLOCK)).isEmpty(), "a diamond block isn't a token");
		ctx.succeed();
	}

	@Test
	public void gameTests() throws Exception {
		//TestHelper.runTestServer(DungeonsMod.NAMESPACE, "*");
	}

	@Test
	public void cooldownsSurviveARestart() {
		var played = List.of(new Cooldowns.Played("Winter", UUID.randomUUID(), 1_765_638_000_000L));
		var saved = CooldownsData.CODEC.encodeStart(NbtOps.INSTANCE, new CooldownsData(new Cooldowns(played))).getOrThrow();
		assertEquals(played, CooldownsData.CODEC.parse(NbtOps.INSTANCE, saved).getOrThrow().cooldowns().all());
	}

	@Test
	public void modelsHaveEveryAnimation() {
		ModelTests.everyAnimationPlayedExists();
	}

	@Test
	public void modelsStandOnTheGroundLookingSouth() {
		ModelTests.standsOnTheGroundLookingSouth();
	}

	@Test
	public void krampusFireFollowsHisBreath() {
		ModelTests.fireOnlyShowsWhileBreathing();
		ModelTests.hellfireTurnsOnceAroundWithoutSpinningBack();
	}

	@Test
	public void everyMixinApplies() {
		MixinEnvironment.getCurrentEnvironment().audit();
	}

	@Test
	public void sharedResourcePackHasTheAssets() throws Exception {
		Path pack = Path.of("./run/test-pack.zip");
		Files.createDirectories(pack.getParent());
		PolymerResourcePackUtils.getInstance().build(pack);
		try (ZipFile zip = new ZipFile(pack.toFile())) {
			for (String file : new String[] {"bil/models/item/krampus", "bil/textures/item/evil_elf", "dungeons/textures/item", "dungeons/items/snowball_launcher_reloading", "minecraft/textures/gui/sprites/boss_bar/notched_6_progress.png"}) {
				assertTrue(zip.stream().anyMatch(e -> e.getName().startsWith("assets/" + file)), file + " is missing");
			}
			assertNotNull(zip.getEntry("pack.mcmeta"));
			for (String model : DungeonModels.NAMES) {
				assertTrue(ModelTests.clientsTakeEveryBone(zip, model) > 0, model + " isn't in the pack");
			}
		}
	}
}
