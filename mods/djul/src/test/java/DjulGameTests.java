import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.storage.LevelResource;
import org.apache.commons.lang3.mutable.MutableInt;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import se.metacraft.djul.Djul;
import se.metacraft.djul.DjulClaims;
import se.metacraft.djul.FlagHasher;
import se.metacraft.djul.InventoryHelper;
import se.metacraft.lib.METAcraftLib;
import se.metacraft.lib.util.helper.TestHelper;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/** End-to-end game tests running on a real test server for {@code /djul}, {@code /djul-reload}, claims, and inventory checks. */
public class DjulGameTests {

	private static boolean initialised = false;

	@BeforeAll
	public static synchronized void init() {
		if (initialised) {
			return;
		}
		initialised = true;
		TestHelper.init(
				() -> {
					Registry.register(BuiltInRegistries.TEST_FUNCTION, Djul.id("redeem_and_reload"), DjulGameTests::redeemAndReload);
					Registry.register(BuiltInRegistries.TEST_FUNCTION, Djul.id("inventory_helper"), DjulGameTests::inventoryHelper);
				},
				METAcraftLib::new, Djul::new
		);
	}

	private static int execute(MinecraftServer server, net.minecraft.commands.CommandSourceStack source, String command) {
		MutableInt returnCode = new MutableInt(-1);
		server.getCommands().performPrefixedCommand(
			source.withCallback(
				(success, result) -> returnCode.setValue(result)
			),
			"/" + command
		);
		return returnCode.intValue();
	}

	private static int countItem(ServerPlayer player, Item item) {
		int total = 0;
		for (int i = 0; i < Inventory.INVENTORY_SIZE; i++) {
			ItemStack stack = player.getInventory().getItem(i);
			if (stack.is(item)) {
				total += stack.getCount();
			}
		}
		return total;
	}

	private static void redeemAndReload(GameTestHelper ctx) {
		MinecraftServer server = ctx.getLevel().getServer();
		Path configPath = Djul.configPath();
		Path claimsPath = server.getWorldPath(LevelResource.ROOT).resolve(DjulClaims.FILE_NAME);

		String hash1 = FlagHasher.sha256Hex("djul{day_one_flag}");
		String hash2 = FlagHasher.sha256Hex("djul{day two with spaces}");
		String validYaml = String.join("\n",
				"days:",
				"  1:",
				"    hash: \"" + hash1 + "\"",
				"    rewards:",
				"      - item: \"minecraft:diamond\"",
				"        count: 100",
				"      - item: \"minecraft:golden_apple\"",
				"  2:",
				"    hash: \"" + hash2 + "\"",
				"    rewards:",
				"      - item: \"minecraft:netherite_sword\"",
				"        count: 1",
				"        components:",
				"          minecraft:custom_name: \"Julsvärd\"",
				"          minecraft:enchantments:",
				"            minecraft:sharpness: 5"
		);

		try {
			Files.createDirectories(configPath.getParent());
			Files.writeString(configPath, validYaml, StandardCharsets.UTF_8);
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}

		// OP / server source can run /djul-reload.
		ctx.assertTrue(execute(server, server.createCommandSourceStack(), "djul-reload") == 1, "expected /djul-reload to succeed");
		ctx.assertTrue(Djul.getConfig().days().size() == 2, "expected 2 days loaded");

		ServerPlayer player = TestHelper.addMockPlayer(ctx, "djul-player", UUID.fromString("00000000-0000-0000-0000-00000000d101"));

		// Non-OP player cannot run /djul-reload.
		ctx.assertTrue(execute(server, player.createCommandSourceStack(), "djul-reload") < 0, "non-OP should not be allowed to run /djul-reload");

		// Wrong flag and unknown day fail without granting items or marking claimed.
		ctx.assertTrue(execute(server, player.createCommandSourceStack(), "djul 1 wrong-flag") == 0, "wrong flag should fail");
		ctx.assertTrue(execute(server, player.createCommandSourceStack(), "djul 99 djul{day_one_flag}") == 0, "unknown day should fail");
		ctx.assertTrue(countItem(player, Items.DIAMOND) == 0, "no diamonds should be given on failed claim");

		// Fill all 36 main slots: full inventory blocks redemption and does not consume the claim.
		for (int i = 0; i < Inventory.INVENTORY_SIZE; i++) {
			player.getInventory().setItem(i, new ItemStack(Items.COBBLESTONE, 64));
		}
		ctx.assertTrue(execute(server, player.createCommandSourceStack(), "djul 1 djul{day_one_flag}") == 0, "full inventory should block redemption");
		ctx.assertTrue(!Djul.getClaims().hasClaimed(player.getUUID(), 1), "full inventory must not mark day claimed");

		// Free only 2 slots (needs 3 slots for 64 + 36 diamonds + 1 golden apple): still blocked atomically.
		player.getInventory().setItem(0, ItemStack.EMPTY);
		player.getInventory().setItem(1, ItemStack.EMPTY);
		ctx.assertTrue(execute(server, player.createCommandSourceStack(), "djul 1 djul{day_one_flag}") == 0, "partially full inventory should block redemption");
		ctx.assertTrue(countItem(player, Items.DIAMOND) == 0, "no partial rewards should be granted when blocked");
		ctx.assertTrue(!Djul.getClaims().hasClaimed(player.getUUID(), 1), "blocked claim must not be persisted");

		// Free a 3rd slot: claim succeeds!
		player.getInventory().setItem(2, ItemStack.EMPTY);
		ctx.assertTrue(execute(server, player.createCommandSourceStack(), "djul 1 djul{day_one_flag}") == 1, "valid claim with space should succeed");
		ctx.assertTrue(countItem(player, Items.DIAMOND) == 100, "expected 100 diamonds, got " + countItem(player, Items.DIAMOND));
		ctx.assertTrue(countItem(player, Items.GOLDEN_APPLE) == 1, "expected 1 golden apple");
		ctx.assertTrue(Files.exists(claimsPath), "expected world claims file to exist at " + claimsPath);

		// Re-claiming the same day is blocked.
		ctx.assertTrue(execute(server, player.createCommandSourceStack(), "djul 1 djul{day_one_flag}") == 0, "re-claiming day 1 should fail");
		ctx.assertTrue(countItem(player, Items.DIAMOND) == 100, "re-claim must not grant extra items");

		// Claim day 2 (flag with spaces + custom name + Sharpness V enchantment).
		player.getInventory().setItem(3, ItemStack.EMPTY);
		ctx.assertTrue(execute(server, player.createCommandSourceStack(), "djul 2 djul{day two with spaces}") == 1, "day 2 claim should succeed");
		ItemStack sword = player.getInventory().getItem(3);
		ctx.assertTrue(sword.is(Items.NETHERITE_SWORD), "expected netherite sword in slot 3");
		ctx.assertTrue(Component.literal("Julsvärd").equals(sword.get(DataComponents.CUSTOM_NAME)), "expected custom name Julsvärd");
		var sharpness = server.registryAccess().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(Enchantments.SHARPNESS);
		var enchantments = sword.get(DataComponents.ENCHANTMENTS);
		ctx.assertTrue(enchantments != null && enchantments.getLevel(sharpness) == 5, "expected Sharpness 5 on reward sword");

		// Verify world claims file on disk actually holds both days for this player.
		try {
			DjulClaims fromDisk = DjulClaims.load(claimsPath);
			ctx.assertTrue(Set.of(1, 2).equals(fromDisk.getClaimedDays(player.getUUID())), "claims file should store days 1 and 2");

			// Broken YAML on /djul-reload fails cleanly and keeps the existing working config.
			Files.writeString(configPath, "days:\n  1:\n    hash: \"bad\"\n    rewards: []\n", StandardCharsets.UTF_8);
			ctx.assertTrue(execute(server, server.createCommandSourceStack(), "djul-reload") == 0, "invalid config reload should fail");
			ctx.assertTrue(Djul.getConfig().days().size() == 2, "previous working config must remain active after failed reload");
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}

		ctx.succeed();
	}

	private static void inventoryHelper(GameTestHelper ctx) {
		List<ItemStack> slots = new ArrayList<>(Inventory.INVENTORY_SIZE);
		for (int i = 0; i < Inventory.INVENTORY_SIZE; i++) {
			slots.add(new ItemStack(Items.COBBLESTONE, 64));
		}

		// Merges into partial stack even with 0 empty slots.
		slots.set(0, new ItemStack(Items.DIAMOND, 60));
		ctx.assertTrue(InventoryHelper.canFitAll(slots, 64, List.of(new ItemStack(Items.DIAMOND, 4))), "should fit 4 diamonds into stack of 60");
		ctx.assertTrue(!InventoryHelper.canFitAll(slots, 64, List.of(new ItemStack(Items.DIAMOND, 5))), "should not fit 5 diamonds into stack of 60 with no free slots");
		ctx.assertTrue(slots.get(0).getCount() == 60, "simulation must not mutate input slots");

		// Does not merge items with different components.
		ItemStack named = new ItemStack(Items.DIAMOND, 10);
		named.set(DataComponents.CUSTOM_NAME, Component.literal("Special"));
		slots.set(0, named);
		ctx.assertTrue(!InventoryHelper.canFitAll(slots, 64, List.of(new ItemStack(Items.DIAMOND, 1))), "must not merge plain diamond into named diamond stack");

		// Checks multi-reward stacks atomically.
		slots.set(0, ItemStack.EMPTY);
		ctx.assertTrue(InventoryHelper.canFitAll(slots, 64, List.of(new ItemStack(Items.DIAMOND_SWORD, 1))), "one sword should fit in one empty slot");
		ctx.assertTrue(!InventoryHelper.canFitAll(slots, 64, List.of(
				new ItemStack(Items.DIAMOND_SWORD, 1),
				new ItemStack(Items.DIAMOND_SWORD, 1)
		)), "two unstackable swords should not fit in one empty slot");

		ctx.succeed();
	}

	@Test
	public void gameTests() throws Exception {
		TestHelper.runTestServer("djul", "*");
	}
}
