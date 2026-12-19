import eu.pb4.polymer.core.api.item.PolymerItemUtils;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import se.metacraft.lib.util.helper.TestHelper;
import se.metacraft.winter_dungeons.core.loot.MythicLoot;
import se.metacraft.winter_dungeons.mc.item.DungeonItems;

import java.util.Map;

/** The custom items (SPEC.md section 23) in a player's hand on a real server. */
final class CustomItemTests {
	private CustomItemTests() {
	}

	private static ServerPlayer holding(GameTestHelper ctx, Item item) {
		ServerPlayer player = TestHelper.addMockPlayer(ctx);
		player.setGameMode(GameType.SURVIVAL);
		player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(item));
		player.setOnGround(true);
		return player;
	}

	private static InteractionResult use(ServerPlayer player) {
		return player.gameMode.useItem(player, player.level(), player.getMainHandItem(), InteractionHand.MAIN_HAND);
	}

	private static ItemStack seenByClient(ServerPlayer player) {
		return PolymerItemUtils.getPolymerItemStack(player.getMainHandItem(), player.connection.getPacketContext(),
				player.registryAccess());
	}

	/** Everywhere a name shows: tooltips, the loot ceremony, and what the launcher says when it switches modes. */
	static void names(GameTestHelper ctx) {
		Map.of(DungeonItems.ELF_SCYTHE, "Evil Elf Scythe", DungeonItems.SANTAS_ELF_PICKAXE, "Santa's Elf's Pickaxe",
				DungeonItems.SANTAS_ELF_AXE, "Santa's Elf's Axe", DungeonItems.SNOWBALL_LAUNCHER, "Snowball Launcher")
				.forEach((item, name) -> {
					ServerPlayer player = holding(ctx, item);
					String server = player.getMainHandItem().getItemName().getString();
					String client = seenByClient(player).getItemName().getString();
					ctx.assertTrue(server.equals(name) && client.equals(name), name + " is called " + server + ", on clients " + client);
					leave(player);
				});
		ctx.succeed();
	}

	private static void leave(ServerPlayer player) {
		player.level().getServer().getPlayerList().remove(player);
	}

	static void pickaxe(GameTestHelper ctx) {
		ServerPlayer player = holding(ctx, DungeonItems.SANTAS_ELF_PICKAXE);
		ItemStack pickaxe = player.getMainHandItem();
		var enchantments = ctx.getLevel().registryAccess().lookupOrThrow(Registries.ENCHANTMENT);
		ctx.assertTrue(pickaxe.getEnchantments().getLevel(enchantments.getOrThrow(Enchantments.EFFICIENCY)) == 5, "no Efficiency V");
		ctx.assertTrue(pickaxe.getEnchantments().getLevel(enchantments.getOrThrow(Enchantments.UNBREAKING)) == 3, "no Unbreaking III");
		// Attributes of enchantments follow on the player's next tick.
		ctx.runAfterDelay(3, () -> {
			player.setOnGround(true);
			player.doTick();
			player.setOnGround(true);
			ctx.assertTrue(progress(ctx, player, Blocks.DEEPSLATE) < 1, "deepslate is instant without the power");
			ctx.assertTrue(progress(ctx, player, Blocks.STONE) < 1, "stone is instant without the power");

			ctx.assertTrue(use(player).consumesAction(), "the power didn't start");
			pickaxe.inventoryTick(ctx.getLevel(), player, EquipmentSlot.MAINHAND);
			for (Block block : new Block[] {Blocks.DEEPSLATE, Blocks.COBBLED_DEEPSLATE, Blocks.STONE, Blocks.NETHERRACK}) {
				ctx.assertTrue(progress(ctx, player, block) >= 1, block + " isn't instant: " + progress(ctx, player, block));
			}
			ctx.assertTrue(progress(ctx, player, Blocks.OBSIDIAN) < 1, "obsidian is instant");
			ctx.assertTrue(progress(ctx, player, Blocks.IRON_ORE) < 1, "iron ore is instant");
			ctx.assertTrue(!use(player).consumesAction(), "the power started twice");

			ItemStack client = seenByClient(player);
			ctx.assertTrue(client.is(Items.NETHERITE_PICKAXE), "clients see " + client);
			ctx.assertTrue(client.getDestroySpeed(Blocks.DEEPSLATE.defaultBlockState()) > 64, "clients don't know the speed");
			ctx.assertTrue(id("santas_elf_pickaxe").equals(client.get(DataComponents.ITEM_MODEL)), "wrong model");

			// Given away or put in a chest, it is an ordinary pickaxe again in the next inventory.
			ServerPlayer other = holding(ctx, DungeonItems.ELF_SCYTHE);
			pickaxe.inventoryTick(ctx.getLevel(), other, null);
			ctx.assertTrue(pickaxe.getDestroySpeed(Blocks.DEEPSLATE.defaultBlockState()) == 9, "others have the power too");
			leave(other);
			leave(player);
			ctx.succeed();
		});
	}

	private static float progress(GameTestHelper ctx, ServerPlayer player, Block block) {
		return block.defaultBlockState().getDestroyProgress(player, ctx.getLevel(), ctx.absolutePos(BlockPos.ZERO));
	}

	static void axe(GameTestHelper ctx) {
		ServerPlayer player = holding(ctx, DungeonItems.SANTAS_ELF_AXE);
		BlockPos base = ctx.absolutePos(BlockPos.ZERO).above(20);
		int height = 6;

		build(ctx, base, height, false);
		player.gameMode.destroyBlock(base);
		ctx.assertTrue(logs(ctx, base, height) == height - 1, "the tree fell without the power");

		ctx.assertTrue(use(player).consumesAction(), "the power didn't start");
		build(ctx, base, height, true);
		player.gameMode.destroyBlock(base);
		ctx.assertTrue(logs(ctx, base, height) == height - 1, "a pillar with placed leaves fell");

		build(ctx, base, height, false);
		int worn = player.getMainHandItem().getDamageValue();
		player.gameMode.destroyBlock(base.above(2));
		ctx.assertTrue(logs(ctx, base, height) == 0, logs(ctx, base, height) + " logs are left");
		ctx.assertTrue(player.getMainHandItem().getDamageValue() == worn + height, "the axe isn't worn by every log");
		ctx.getLevel().setBlockAndUpdate(base.above(height), Blocks.AIR.defaultBlockState());
		leave(player);
		ctx.succeed();
	}

	private static void build(GameTestHelper ctx, BlockPos base, int height, boolean placed) {
		for (int y = 0; y < height; y++) {
			ctx.getLevel().setBlockAndUpdate(base.above(y), Blocks.SPRUCE_LOG.defaultBlockState());
		}
		ctx.getLevel().setBlockAndUpdate(base.above(height), Blocks.SPRUCE_LEAVES.defaultBlockState()
				.setValue(LeavesBlock.PERSISTENT, placed));
	}

	private static int logs(GameTestHelper ctx, BlockPos base, int height) {
		int logs = 0;
		for (int y = 0; y < height; y++) {
			if (ctx.getLevel().getBlockState(base.above(y)).is(Blocks.SPRUCE_LOG)) {
				logs++;
			}
		}
		return logs;
	}

	static void scythe(GameTestHelper ctx) {
		for (String item : MythicLoot.ITEMS) {
			ctx.assertTrue(!DungeonItems.stack(item).isEmpty(), "the loot ceremony has no " + item);
		}
		ServerPlayer player = holding(ctx, DungeonItems.ELF_SCYTHE);
		ctx.assertTrue(use(player).consumesAction(), "the power didn't start");
		var strength = player.getEffect(MobEffects.STRENGTH);
		ctx.assertTrue(strength != null && strength.getAmplifier() == 1 && strength.getDuration() == 200, "strength: " + strength);
		ctx.assertTrue(player.hasEffect(MobEffects.INVISIBILITY), "not invisible");
		ctx.assertTrue(!use(player).consumesAction(), "the power started twice");
		ctx.assertTrue(seenByClient(player).is(Items.NETHERITE_SWORD), "clients see " + seenByClient(player));
		leave(player);
		ctx.succeed();
	}

	static void launcher(GameTestHelper ctx) {
		ServerPlayer player = holding(ctx, DungeonItems.SNOWBALL_LAUNCHER);
		BlockPos origin = ctx.absolutePos(BlockPos.ZERO).above(40);
		// Tests run anywhere, and only their own chunk is sure to tick: in the next one the snowball stops in mid-air.
		BlockPos at = new BlockPos(origin.getX(), origin.getY(), origin.getZ() & ~15);
		var target = EntityTypes.COW.create(ctx.getLevel(), net.minecraft.world.entity.EntitySpawnReason.COMMAND);
		target.setNoAi(true);
		target.setNoGravity(true);
		target.getAttribute(Attributes.KNOCKBACK_RESISTANCE).setBaseValue(1); // stays in the line of fire
		target.snapTo(at.getX() + 0.5, at.getY() + 0.8, at.getZ() + 3.5, 0, 0);
		ctx.getLevel().addFreshEntity(target);
		player.snapTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 0, 0);

		use(player);
		ItemStack client = seenByClient(player);
		ctx.assertTrue(client.getMaxDamage() == 16 && client.getDamageValue() == 1, "the ammo bar shows " + client.getDamageValue());
		ctx.assertTrue(id("snowball_launcher").equals(client.get(DataComponents.ITEM_MODEL)), "wrong model");
		ctx.assertTrue(player.getCooldowns().isOnCooldown(player.getMainHandItem()), "no cooldown, so no animation");
		use(player);
		ctx.assertTrue(seenByClient(player).getDamageValue() == 1, "it fired twice at once");
		// Clicked just before the cooldown ends, it fires once more by itself.
		ctx.runAfterDelay(10, () -> use(player));
		long[] fired = {0};
		// One after the other: it refills while a snowball that never hits is waited for.
		ctx.startSequence()
				.thenWaitUntil(() -> ctx.assertTrue(target.isFullyFrozen(), "the target isn't frozen: " + target.getTicksFrozen()))
				.thenWaitUntil(() -> {
					// Nobody ticks a mock player.
					player.getMainHandItem().inventoryTick(ctx.getLevel(), player, EquipmentSlot.MAINHAND);
					ctx.assertTrue(seenByClient(player).getDamageValue() == 2, "the second click was lost");
				})
				.thenIdle(20)
				.thenExecute(() -> {
					// A burst: each of its four snowballs takes 1.5 hearts, though they hit right after each other.
					target.getAttribute(Attributes.MAX_HEALTH).setBaseValue(100);
					target.setHealth(100);
					player.getCooldowns().removeCooldown(id("snowball_launcher")); // a mock player's never runs out
					player.setShiftKeyDown(true);
					use(player);
					player.setShiftKeyDown(false);
				})
				.thenIdle(10) // it doesn't fire right after switching
				.thenExecute(() -> {
					use(player);
					fired[0] = ctx.getLevel().getGameTime();
				})
				.thenWaitUntil(() -> {
					player.getMainHandItem().inventoryTick(ctx.getLevel(), player, EquipmentSlot.MAINHAND);
					// In time, or the frost has done the rest.
					ctx.assertTrue(target.getHealth() <= 88 && ctx.getLevel().getGameTime() < fired[0] + 40, "the burst left " + target.getHealth() + " of 100, at "
							+ target.position().subtract(player.position()) + ", ammo used: " + seenByClient(player).getDamageValue());
				})
				.thenExecute(() -> {
					target.discard();
					leave(player);
				})
				.thenSucceed();
	}

	private static Identifier id(String path) {
		return Identifier.fromNamespaceAndPath("dungeons", path);
	}
}
