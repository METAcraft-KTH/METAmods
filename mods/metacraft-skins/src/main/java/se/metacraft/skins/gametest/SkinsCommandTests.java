package se.metacraft.skins.gametest;

import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.suggestion.Suggestion;
import com.mojang.brigadier.suggestion.Suggestions;
import com.mojang.brigadier.suggestion.SuggestionsBuilder;
import com.mojang.datafixers.util.Pair;
import com.mojang.util.UndashedUuid;
import eu.pb4.polymer.core.api.entity.PolymerEntityUtils;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import net.minecraft.commands.ParseContext;
import net.minecraft.commands.suggestions.SuggestionContext;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.Registry;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.permissions.PermissionSet;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.flag.FeatureFlagSet;
import net.minecraft.world.level.Level;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import se.metacraft.skins.BoxSummary;
import se.metacraft.skins.ItemLocation;
import se.metacraft.skins.MetacraftSkins;
import se.metacraft.skins.MobHats;
import se.metacraft.skins.SkinMarker;
import se.metacraft.skins.item.SkinBox;
import se.metacraft.skins.item.SkinToken;
import se.metacraft.skins.Skins;
import se.metacraft.skins.SkinsPack;
import se.metacraft.skins.SkinsSettings;
import se.metacraft.skins.compat.resource_packs.ResourcePacksCompat;
import se.metacraft.skins.pack.PackDelivery;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.fabricmc.fabric.api.networking.v1.context.PacketContext;
import net.minecraft.commands.CommandSource;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundAddEntityPacket;
import net.minecraft.network.protocol.game.ClientboundContainerSetContentPacket;
import net.minecraft.network.protocol.game.ClientboundContainerSetSlotPacket;
import net.minecraft.network.protocol.game.ClientboundOpenScreenPacket;
import net.minecraft.network.protocol.game.ClientboundRemoveEntitiesPacket;
import net.minecraft.network.protocol.game.ClientboundSetEquipmentPacket;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.network.protocol.game.ClientboundSwingAnimationPacket;
import net.minecraft.network.protocol.game.GameProtocols;
import net.minecraft.network.protocol.game.ServerboundChunkBatchReceivedPacket;
import net.minecraft.network.protocol.game.ServerboundContainerClosePacket;
import net.minecraft.network.protocol.game.ServerboundUseItemOnPacket;
import net.minecraft.network.protocol.game.ServerboundUseItemPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.permissions.LevelBasedPermissionSet;
import net.minecraft.server.players.NameAndId;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.animal.pig.Pig;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.function.Predicate;
import java.util.stream.Stream;

import static se.metacraft.skins.gametest.SkinFixtures.assertThat;

/**
 * Wiring only, against the server's own Skins pointed at a temporary root for the test:
 * {@code /itemskins list} and {@code /itemskins reload} run through the server's command dispatcher and
 * are refused below their default permission levels (admins, both), and a player has no {@code extract}, and the pack reload built downloads from
 * metacraft-resource-packs' pack server at the address players are pushed; {@code /itemskins grant},
 * {@code revoke} and {@code info} work on online and offline players, tell an online one, and
 * tab-complete skin ids; {@code /itemskins} opens the Skin Menu; a Skinned Item, a vanilla diamond
 * sword, reaches players through real packet encoders wearing its Look while it's with its Owner; and
 * {@code /itemskins give} hands out Skin Tokens, which a real right-click claims; a reload that takes a
 * Look away re-sends players' items, and only such a reload does; and the server keeps
 * a worn Perk up on its own, ending it soon after the item comes off; and a real melee hit, kill,
 * block break and hurt fire their event Perks; and {@code /itemskins spawnchance} shows and sets the Mob Hat chance. One test, because it swaps
 * the server's Skins. The rules behind it are SkinDefinitionTests', SkinsPackTests',
 * OwnershipTests', ApplyTests', ViewTests', TokenTests' and PerkTests'.
 */
public final class SkinsCommandTests {

	// The downloads take real time, but a lagging test server runs ticks back to back to catch
	// up, so 200 ticks can pass before the first HTTP request is answered.
	@GameTest(maxTicks = 2000)
	public void commandsAndThePackServerAreWired(GameTestHelper helper) {
		MinecraftServer server = helper.getLevel().getServer();
		SkinFixtures fx = SkinFixtures.create().lookOnly("candy_cane_test", "sword").lookOnly("hat", "hat");
		Skins previous = MetacraftSkins.use(fx.skins);
		List<CompletableFuture<HttpResponse<byte[]>>> downloads = new ArrayList<>();
		SkinsPack pack;
		Redrawn redrawn;
		WornPerk worn;
		try {
			List<String> reload = run(server, LevelBasedPermissionSet.ADMIN, "itemskins reload");
			assertThat(reload.stream().anyMatch(l -> l.contains("1 skin loaded")), "reload did not report the loaded skin: " + reload);
			assertThat(reload.stream().anyMatch(l -> l.contains("hat") && l.contains("unknown kind")), "reload did not report the rejection: " + reload);
			pack = fx.skins.pack().orElseThrow(() -> SkinFixtures.fail("reload built no pack"));

			List<String> list = run(server, LevelBasedPermissionSet.ADMIN, "itemskins list");
			assertThat(list.stream().anyMatch(l -> l.contains("candy_cane_test") && l.contains("sword")), "list lacks candy_cane_test: " + list);
			assertThat(list.stream().anyMatch(l -> l.contains("hat") && l.contains("Dormant") && l.contains("unknown kind")), "list lacks the Dormant hat: " + list);
			// A limited skin's Materials follow its Kind, in vanilla order whatever skin.json5's order; an unlimited one is unchanged.
			fx.limited("cap_list_test", "helmet", "[\"turtle\", \"leather\"]");
			fx.dyeableHat("dyed_cap_list_test", "[\"leather\"]").dyeableHat("dyed_hat_list_test");
			run(server, LevelBasedPermissionSet.ADMIN, "itemskins reload");
			List<String> limited = run(server, LevelBasedPermissionSet.ADMIN, "itemskins list");
			assertThat(limited.contains("cap_list_test (helmet: leather, turtle)") && limited.contains("candy_cane_test (sword)"), "the list with Materials: " + limited);
			// A Dyeable Hat says so, after its Materials if it has any. (One reload for all three, and back: only the last few builds stay downloadable.)
			assertThat(limited.contains("dyed_cap_list_test (helmet: leather, dyeable)") && limited.contains("dyed_hat_list_test (helmet, dyeable)"),
					"the list with Dyeable Hats: " + limited);
			fx.delete("cap_list_test");
			fx.delete("dyed_cap_list_test");
			fx.delete("dyed_hat_list_test");
			run(server, LevelBasedPermissionSet.ADMIN, "itemskins reload");
			ownershipCommands(helper, fx);
			skinMenuAndSkinnedItemsReachPlayers(helper, fx);
			tokensAndClaims(helper, fx);
			extractAndListAreNotPlayerCommands(helper);
			boxReloadAndList(server, fx);
			boxesInPlay(helper, fx);
			spawnChance(server, fx);

			// Below the defaults: a gamemaster can't reload or list. An admin player running list gets All Skins.
			fx.lookOnly("poop_hat_test", "helmet");
			run(server, LevelBasedPermissionSet.GAMEMASTER, "itemskins reload");
			assertThat(fx.skins.allSkins().size() == 2, "a gamemaster reloaded the skins");
			List<String> gamemaster = run(server, LevelBasedPermissionSet.GAMEMASTER, "itemskins list");
			assertThat(gamemaster.stream().noneMatch(l -> l.contains("candy_cane_test")), "a gamemaster listed the skins: " + gamemaster);
			SkinFixtures.Listening lister = SkinFixtures.join(helper);
			try {
				server.getCommands().performPrefixedCommand(lister.createCommandSourceStack().withPermission(LevelBasedPermissionSet.ADMIN), "itemskins list");
				assertThat(SkinMenuTests.title(lister).equals("All Skins"), "an admin's /itemskins list opened " + SkinMenuTests.title(lister));
			} finally {
				server.getPlayerList().remove(lister);
			}
			redrawn = new Redrawn(helper, fx);
			worn = new WornPerk(helper, fx);
			realEventsFireTheirPerks(helper, fx);

			assertThat(PackDelivery.SEPARATE_PACK, "metacraft-resource-packs is not in the test runtime");
			String url = ResourcePacksCompat.push(pack).url();
			downloads.add(get(url));
			downloads.add(get(url.substring(0, url.lastIndexOf('/')) + "/" + "0".repeat(40) + ".zip"));
		} catch (RuntimeException | Error e) {
			MetacraftSkins.use(previous);
			throw e;
		}
		SkinsPack built = pack;
		Redrawn reloads = redrawn;
		WornPerk boots = worn;
		helper.startSequence()
				.thenWaitUntil(() -> assertThat(downloads.stream().allMatch(CompletableFuture::isDone), "still downloading"))
				.thenExecute(() -> {
					HttpResponse<byte[]> response = downloads.getFirst().join();
					assertThat(response.statusCode() == 200, "the pack server answered " + response.statusCode());
					assertThat(Arrays.equals(response.body(), built.zip()), "the download is not the pack that was built");
					assertThat(downloads.getLast().join().statusCode() != 200, "the pack server served a pack that was never built");
				})
				// Only once the downloads are served: each reload here builds a pack, and only the last few stay downloadable.
				.thenExecute(reloads::join)
				.thenWaitUntil(reloads::viewerSeesTheOwner)
				.thenExecute(reloads::reloadsResendOnlyWhenALookIsTakenAway)
				.thenExecute(reloads::leave)
				.thenWaitUntil(boots::fast)
				.thenExecute(boots::takeOff)
				.thenExecuteAfter(20, boots::slowAgain)
				.thenExecute(() -> MetacraftSkins.use(previous))
				.thenSucceed();
	}

	/**
	 * A reload that takes a Look away (here a skin going Dormant) re-sends every online player's own
	 * items, and their equipment to whoever sees them, tagged with the wearer so it's drawn as being
	 * with them; a reload that takes none away (the skin fixed again) re-sends neither.
	 */
	private static final class Redrawn {
		private final GameTestHelper helper;
		private final SkinFixtures fx;
		private SkinFixtures.Listening owner;
		private SkinFixtures.Listening viewer;
		/** Does the viewer's client have the Owner now? They pair at the join spawn, and part as each arrives elsewhere. */
		private boolean seen;

		Redrawn(GameTestHelper helper, SkinFixtures fx) {
			this.helper = helper;
			this.fx = fx;
		}

		/** The Owner, wearing a skinned helmet, and the viewer join and stand side by side. */
		void join() {
			fx.lookOnly("redraw_cap_test", "helmet");
			fx.skins.reload();
			owner = SkinFixtures.join(helper);
			viewer = SkinFixtures.join(helper);
			Vec3 at = helper.absoluteVec(new Vec3(2.5, 1, 2.5));
			owner.arrive(at);
			viewer.arrive(at.add(1, 0, 1));
			owner.getInventory().clearContent();
			owner.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.IRON_HELMET));
			fx.skins.grant(owner.nameAndId(), "redraw_cap_test");
			assertThat(fx.skins.apply(owner, "redraw_cap_test", ItemLocation.worn(EquipmentSlot.HEAD)).applied(), "the cap wasn't applied");
		}

		/** As clients do: report where they are, and take the chunks they're sent, until the viewer sees the Owner. */
		void viewerSeesTheOwner() {
			for (ServerPlayer player : List.of(owner, viewer)) {
				helper.getLevel().getChunkSource().move(player);
				player.connection.handleChunkBatchReceived(new ServerboundChunkBatchReceivedPacket(64));
			}
			for (Object packet : viewer.sent(Object.class)) {
				if (packet instanceof ClientboundAddEntityPacket add && add.getId() == owner.getId()) seen = true;
				if (packet instanceof ClientboundRemoveEntitiesPacket remove && remove.entityIds().contains(owner.getId())) seen = false;
			}
			assertThat(seen, "the viewer doesn't see the Owner yet");
		}

		void reloadsResendOnlyWhenALookIsTakenAway() {
			MinecraftServer server = helper.getLevel().getServer();
			owner.sent(Object.class);
			viewer.sent(Object.class);
			fx.file("redraw_cap_test", "redraw_cap_test.json", "{ broken");
			run(server, LevelBasedPermissionSet.ADMIN, "itemskins reload");
			assertThat(owner.sent(ClientboundContainerSetContentPacket.class).stream().anyMatch(p -> p.containerId() == 0),
					"a reload that made the cap Dormant didn't re-send the Owner's inventory");
			List<ClientboundSetEquipmentPacket> worn = viewer.sent(ClientboundSetEquipmentPacket.class).stream().filter(p -> p.getEntity() == owner.getId()).toList();
			assertThat(worn.size() == 1 && PolymerEntityUtils.getEntityContext(worn.getFirst()) == owner
					&& worn.getFirst().getSlots().stream().anyMatch(s -> s.getFirst() == EquipmentSlot.HEAD && s.getSecond().is(Items.IRON_HELMET)),
					"a reload that made the cap Dormant re-sent the Owner's equipment as " + worn);

			fx.lookOnly("redraw_cap_test", "helmet");
			run(server, LevelBasedPermissionSet.ADMIN, "itemskins reload");
			assertThat(fx.skins.liveSkin(owner.getItemBySlot(EquipmentSlot.HEAD)).isPresent(), "the fixed cap isn't live");
			assertThat(owner.sent(ClientboundContainerSetContentPacket.class).isEmpty() && viewer.sent(ClientboundSetEquipmentPacket.class).isEmpty(),
					"a reload that took no Look away re-sent items");
		}

		void leave() {
			helper.getLevel().getServer().getPlayerList().remove(owner);
			helper.getLevel().getServer().getPlayerList().remove(viewer);
		}
	}

	/**
	 * The server keeps a worn Perk up by itself: skinned boots on a player give Speed, with no
	 * swirls, and taking them off ends it within a second.
	 */
	private static final class WornPerk {
		private final GameTestHelper helper;
		private final ServerPlayer player;

		WornPerk(GameTestHelper helper, SkinFixtures fx) {
			this.helper = helper;
			fx.perky("smoke_boots", "boots", "[ { trigger: \"worn\", effects: [ { type: \"potion\", effect: \"minecraft:speed\" } ] } ]");
			fx.skins.reload();
			player = helper.makeMockServerPlayerInLevel();
			player.getInventory().clearContent();
			player.setItemSlot(EquipmentSlot.FEET, new ItemStack(Items.IRON_BOOTS));
			fx.skins.grant(player.nameAndId(), "smoke_boots");
			assertThat(fx.skins.apply(player, "smoke_boots", ItemLocation.worn(EquipmentSlot.FEET)).applied(), "the boots weren't skinned");
		}

		void fast() {
			var speed = player.getEffect(MobEffects.SPEED);
			assertThat(speed != null && speed.getAmplifier() == 0 && !speed.isVisible(), "the worn boots give " + speed);
		}

		void takeOff() {
			player.setItemSlot(EquipmentSlot.FEET, ItemStack.EMPTY);
		}

		void slowAgain() {
			helper.getLevel().getServer().getPlayerList().remove(player);
			assertThat(!player.hasEffect(MobEffects.SPEED), "a second after taking the boots off: " + player.getEffect(MobEffects.SPEED));
		}
	}

	/**
	 * Event Perks fire from the game's own events: a real swing at a pig, a real killing blow, a
	 * real block break and real damage to a wearer each reach the server's Skins.
	 */
	private static void realEventsFireTheirPerks(GameTestHelper helper, SkinFixtures fx) {
		fx.perky("smoke_blade", "sword", """
				[ { trigger: "hit", effects: [ { type: "potion", target: "other", effect: "minecraft:slowness", duration: 3 } ] },
				{ trigger: "kill", effects: [ { type: "heal", amount: 4 } ] } ]""")
				.perky("smoke_pick", "pickaxe", "[ { trigger: \"block_break\", effects: [ { type: \"potion\", effect: \"minecraft:haste\", duration: 4 } ] } ]")
				.perky("smoke_cap", "helmet", "[ { trigger: \"hurt\", effects: [ { type: \"fire\", duration: 2 } ] } ]");
		fx.skins.reload();
		SkinFixtures.Listening player = SkinFixtures.join(helper);
		try {
			player.arrive(helper.absoluteVec(new Vec3(1.5, 1, 1.5)));
			player.setGameMode(GameType.SURVIVAL);
			player.getInventory().clearContent();
			player.getInventory().setItem(0, new ItemStack(Items.IRON_SWORD));
			player.getInventory().setItem(1, new ItemStack(Items.IRON_PICKAXE));
			player.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.IRON_HELMET));
			for (String skin : List.of("smoke_blade", "smoke_pick", "smoke_cap")) fx.skins.grant(player.nameAndId(), skin);
			fx.skins.apply(player, "smoke_blade", ItemLocation.hotbar(0));
			fx.skins.apply(player, "smoke_pick", ItemLocation.hotbar(1));
			fx.skins.apply(player, "smoke_cap", ItemLocation.worn(EquipmentSlot.HEAD));

			Pig pig = helper.spawnWithNoFreeWill(EntityTypes.PIG, new BlockPos(3, 1, 1));
			player.attack(pig);
			assertThat(pig.hasEffect(MobEffects.SLOWNESS), "a real hit with the skinned sword didn't fire its hit Perk");
			Pig doomed = helper.spawnWithNoFreeWill(EntityTypes.PIG, new BlockPos(1, 1, 3));
			// A player who never ticks swings uncharged and without the sword's attack damage (equipment modifiers apply on tick): 0.2 damage.
			doomed.setHealth(0.1f);
			player.setHealth(10);
			player.attack(doomed);
			assertThat(doomed.isDeadOrDying() && player.getHealth() == 14, "a real killing blow healed the player to " + player.getHealth() + ", not 14 (the pig: " + doomed.getHealth() + " health, dead " + doomed.isDeadOrDying() + ")");

			player.hurtServer(helper.getLevel(), helper.getLevel().damageSources().mobAttack(pig), 2);
			assertThat(pig.getRemainingFireTicks() > 0, "real damage from a pig didn't set it alight through the worn cap");

			BlockPos stone = new BlockPos(4, 1, 4);
			helper.setBlock(stone, Blocks.STONE);
			player.getInventory().setSelectedSlot(1);
			assertThat(player.gameMode.destroyBlock(helper.absolutePos(stone)), "the player couldn't break the stone");
			assertThat(player.hasEffect(MobEffects.HASTE), "a real block break with the skinned pick didn't fire its Perk");
		} finally {
			helper.getLevel().getServer().getPlayerList().remove(player);
		}
	}

	/** grant, revoke and info through the dispatcher, for an offline player known to the user cache and an online one. */
	private static void ownershipCommands(GameTestHelper helper, SkinFixtures fx) {
		MinecraftServer server = helper.getLevel().getServer();
		String offline = "skins" + (int) (Math.random() * 1_000_000);
		UUID offlineId = UUID.randomUUID();
		server.services().nameToIdCache().add(new NameAndId(offlineId, offline));

		List<String> granted = run(server, LevelBasedPermissionSet.ADMIN, "itemskins grant " + offline + " candy_cane_test");
		assertThat(fx.skins.ownedSkins(offlineId).owns("candy_cane_test"), "grant didn't grant an offline player: " + granted);
		List<String> info = run(server, LevelBasedPermissionSet.GAMEMASTER, "itemskins info " + offline);
		assertThat(info.stream().anyMatch(l -> l.contains("candy_cane_test") && l.contains("Unapplied") && l.contains(LocalDate.now(ZoneOffset.UTC).toString())),
				"info lacks the skin, its state or its claim date: " + info);
		List<String> refused = run(server, LevelBasedPermissionSet.ADMIN, "itemskins grant " + offline + " hat");
		assertThat(refused.stream().anyMatch(l -> l.contains("Dormant")) && !fx.skins.ownedSkins(offlineId).owns("hat"), "granted a Dormant skin: " + refused);
		run(server, LevelBasedPermissionSet.GAMEMASTER, "itemskins revoke " + offline + " candy_cane_test");
		assertThat(fx.skins.ownedSkins(offlineId).owns("candy_cane_test"), "a gamemaster revoked a skin");
		run(server, LevelBasedPermissionSet.ADMIN, "itemskins revoke " + offline + " candy_cane_test");
		assertThat(!fx.skins.ownedSkins(offlineId).owns("candy_cane_test"), "revoke didn't revoke from an offline player");

		SkinFixtures.Listening online = SkinFixtures.join(helper);
		try {
			String name = online.getGameProfile().name();
			run(server, LevelBasedPermissionSet.ADMIN, "itemskins grant " + name + " candy_cane_test");
			assertThat(fx.skins.ownedSkins(online.getUUID()).owns("candy_cane_test"), "grant didn't grant an online player");
			assertThat(online.heard.stream().anyMatch(l -> l.contains("You now own candy_cane_test skin")), "the online player wasn't told of the grant: " + online.heard);
			online.getInventory().clearContent();
			online.getInventory().setItem(0, new ItemStack(Items.DIAMOND_SWORD));
			fx.skins.apply(online, "candy_cane_test", ItemLocation.hotbar(0));
			run(server, LevelBasedPermissionSet.ADMIN, "itemskins revoke " + name + " candy_cane_test");
			assertThat(!fx.skins.ownedSkins(online.getUUID()).owns("candy_cane_test"), "revoke didn't revoke from an online player");
			assertThat(!online.getInventory().getItem(0).has(SkinMarker.TYPE), "revoking from an online player didn't tidy their sword");
			assertThat(online.heard.stream().anyMatch(l -> l.contains("candy_cane_test skin was removed from your skins by an admin")),
					"the online player wasn't told of the revoke: " + online.heard);
		} finally {
			server.getPlayerList().remove(online);
		}

		List<String> grantable = suggestions(server, "itemskins grant " + offline + " ");
		assertThat(grantable.contains("candy_cane_test"), "grant suggests " + grantable);
		// revoke suggests only what the player owns: nothing, now.
		List<String> revocable = suggestions(server, "itemskins revoke " + offline + " c");
		assertThat(revocable.isEmpty(), "revoke suggests " + revocable + " for a player who owns nothing");
	}

	/**
	 * {@code grantall} grants every skin that loaded and the player doesn't own, Dormant ones left out;
	 * {@code revokeall} takes every skin away; both say so when there's nothing to do. {@code revoke}
	 * suggests only the skins the named player owns, and nothing for a name it doesn't know. An admin's
	 * {@code /itemskins <player>} opens that player's Skin Menu to look at; anyone else's opens nothing.
	 */
	@GameTest
	public void grantAllRevokeAllAndAnotherPlayersMenu(GameTestHelper helper) {
		MinecraftServer server = helper.getLevel().getServer();
		SkinFixtures fx = SkinFixtures.create().lookOnly("candy_cane_test", "sword").skin("crown_test", "helmet").lookOnly("hat", "hat");
		fx.reload();
		Skins previous = MetacraftSkins.use(fx.skins);
		String offline = "skins" + (int) (Math.random() * 1_000_000);
		UUID offlineId = UUID.randomUUID();
		server.services().nameToIdCache().add(new NameAndId(offlineId, offline));
		SkinFixtures.Listening admin = SkinFixtures.join(helper);
		try {
			List<String> granted = run(server, LevelBasedPermissionSet.ADMIN, "itemskins grantall " + offline);
			assertThat(fx.skins.ownedSkins(offlineId).owns("candy_cane_test") && fx.skins.ownedSkins(offlineId).owns("crown_test")
					&& !fx.skins.ownedSkins(offlineId).owns("hat"), "grantall granted " + fx.skins.ownedSkins(offlineId).skins());
			assertThat(granted.stream().anyMatch(l -> l.contains("Granted 2 skins")), "grantall said " + granted);
			List<String> again = run(server, LevelBasedPermissionSet.ADMIN, "itemskins grantall " + offline);
			assertThat(again.stream().anyMatch(l -> l.contains("already owns every skin")), "grantall again said " + again);
			run(server, LevelBasedPermissionSet.GAMEMASTER, "itemskins revokeall " + offline);
			assertThat(fx.skins.ownedSkins(offlineId).skins().size() == 2, "a gamemaster revoked every skin");

			List<String> revocable = suggestions(server, "itemskins revoke " + offline + " ");
			assertThat(Set.copyOf(revocable).equals(Set.of("candy_cane_test", "crown_test")), "revoke suggests " + revocable);
			List<String> unknown = suggestions(server, "itemskins revoke nobody_by_that_name ");
			assertThat(unknown.isEmpty(), "revoke suggests " + unknown + " for a name it doesn't know");

			// Another player's menu: theirs to look at, one owned skin and one greyed out.
			fx.skins.revoke(new NameAndId(offlineId, offline), "candy_cane_test");
			server.getCommands().performPrefixedCommand(admin.createCommandSourceStack(), "itemskins " + offline);
			assertThat(!SkinMenuTests.title(admin).startsWith(offline), "a player without the view permission opened " + SkinMenuTests.title(admin));
			server.getCommands().performPrefixedCommand(admin.createCommandSourceStack().withPermission(LevelBasedPermissionSet.ADMIN), "itemskins " + offline);
			assertThat(SkinMenuTests.title(admin).equals(offline + "'s Skins"), "the admin's view opened " + SkinMenuTests.title(admin));
			List<String> shown = List.of(admin.containerMenu.getSlot(0).getItem().getHoverName().getString(),
					admin.containerMenu.getSlot(1).getItem().getHoverName().getString());
			List<String> models = List.of(String.valueOf(admin.containerMenu.getSlot(0).getItem().get(DataComponents.ITEM_MODEL)),
					String.valueOf(admin.containerMenu.getSlot(1).getItem().get(DataComponents.ITEM_MODEL)));
			assertThat(models.contains("skins:locked/candy_cane_test") && shown.contains("crown_test skin"), "the view shows " + shown + " " + models);
			SkinMenuTests.click(admin, 0);
			SkinMenuTests.click(admin, 1);
			assertThat(SkinMenuTests.title(admin).equals(offline + "'s Skins"), "clicking a skin in the view opened " + SkinMenuTests.title(admin));

			List<String> revoked = run(server, LevelBasedPermissionSet.ADMIN, "itemskins revokeall " + offline);
			assertThat(fx.skins.ownedSkins(offlineId).skins().isEmpty() && revoked.stream().anyMatch(l -> l.contains("Revoked " + offline + "'s only skin")),
					"revokeall left " + fx.skins.ownedSkins(offlineId).skins() + " and said " + revoked);
			List<String> nothing = run(server, LevelBasedPermissionSet.ADMIN, "itemskins revokeall " + offline);
			assertThat(nothing.stream().anyMatch(l -> l.contains("owns no skins")), "revokeall again said " + nothing);
		} finally {
			MetacraftSkins.use(previous);
			server.getPlayerList().remove(admin);
		}
		helper.succeed();
	}

	/**
	 * {@code /itemskins} opens "Your Skins". And does a Skinned Item reach players right, through the
	 * real network path? Packets go through each player's own packet encoder, so the mod's packet
	 * mixin, Polymer's per-viewer client stack and the drawing check all run, and are decoded as a
	 * vanilla client would. The Owner's inventory slot arrives as a diamond sword wearing the Look and
	 * tooltip block, as does their held sword to another player who sees them, without the marker
	 * component. The same sword in someone else's inventory arrives Away.
	 */
	private static void skinMenuAndSkinnedItemsReachPlayers(GameTestHelper helper, SkinFixtures fx) {
		MinecraftServer server = helper.getLevel().getServer();
		SkinFixtures.Listening owner = SkinFixtures.join(helper);
		SkinFixtures.Listening viewer = SkinFixtures.join(helper);
		try {
			owner.getInventory().clearContent();
			owner.getInventory().setItem(0, new ItemStack(Items.DIAMOND_SWORD));
			fx.skins.grant(owner.nameAndId(), "candy_cane_test");

			server.getCommands().performPrefixedCommand(owner.createCommandSourceStack(), "itemskins");
			assertThat(SkinMenuTests.title(owner).equals("Your Skins"), "/itemskins opened " + SkinMenuTests.title(owner));
			SkinMenuTests.click(owner, 0);
			SkinMenuTests.click(owner, SkinMenuTests.FIRST_ITEM);
			assertThat(fx.skins.liveSkin(owner.getInventory().getItem(0)).isPresent(), "applying from /itemskins didn't skin the sword");

			ItemStack sword = owner.getInventory().getItem(0);
			owner.encodeForReal();
			viewer.encodeForReal();
			owner.inventoryMenu.sendAllDataToRemote();
			ItemStack inTheirInventory = owner.received(ClientboundContainerSetContentPacket.class).stream().filter(p -> p.containerId() == 0)
					.map(p -> p.items().get(36)).findFirst().orElseThrow(() -> SkinFixtures.fail("the Owner wasn't sent their inventory"));
			viewer.connection.send(PolymerEntityUtils.setEntityContext(new ClientboundSetEquipmentPacket(owner.getId(),
					List.of(Pair.of(EquipmentSlot.MAINHAND, sword))), owner));
			ItemStack inTheirHand = viewer.received(ClientboundSetEquipmentPacket.class).stream().map(p -> p.getSlots().getFirst().getSecond())
					.findFirst().orElseThrow(() -> SkinFixtures.fail("the viewer wasn't sent the Owner's equipment"));
			for (ItemStack received : List.of(inTheirInventory, inTheirHand)) {
				assertThat(received.is(Items.DIAMOND_SWORD), "the sword reached a player as " + received);
				assertThat(Identifier.parse("skins:candy_cane_test").equals(received.get(DataComponents.ITEM_MODEL)), "the sword reached a player with the Look "
						+ received.get(DataComponents.ITEM_MODEL));
				List<String> lore = lore(received);
				assertThat(lore.contains("Obtainable") && lore.getLast().equals("Owned by " + owner.getGameProfile().name()),
						"the sword reached a player with the lore " + lore);
				assertThat(received.getHoverName().getString().equals("candy_cane_test skin"), "the sword reached a player named " + received.getHoverName().getString());
				assertThat(!received.has(SkinMarker.TYPE), "the hidden marker reached a client as a component");
			}
			viewer.connection.send(new ClientboundContainerSetSlotPacket(0, 0, 36, sword));
			ItemStack lent = viewer.received(ClientboundContainerSetSlotPacket.class).getFirst().getItem();
			assertThat(lent.get(DataComponents.ITEM_MODEL).equals(Identifier.parse("minecraft:diamond_sword"))
					&& lore(lent).getLast().equals("candy_cane_test skin skin, only works for " + owner.getGameProfile().name()),
					"the sword in someone else's inventory reached them as " + lent.get(DataComponents.ITEM_MODEL) + ", " + lore(lent));
		} finally {
			server.getPlayerList().remove(owner);
			server.getPlayerList().remove(viewer);
		}
	}

	private static List<String> lore(ItemStack stack) {
		return stack.getOrDefault(DataComponents.LORE, ItemLore.EMPTY).lines().stream().map(Component::getString).toList();
	}

	/**
	 * {@code /itemskins give} through the dispatcher; a token reaching its holder as paper with their
	 * own text; and real right-clicks, as packets through the player's connection: the main hand on
	 * air opens the claim menu once however many packets the click arrives as, and the offhand item
	 * isn't used with it; the offhand opens nothing; a block clicked with a token opens the claim
	 * menu, with a swing and a page turn. A grant re-sends the player's inventory.
	 */
	private static void tokensAndClaims(GameTestHelper helper, SkinFixtures fx) {
		MinecraftServer server = helper.getLevel().getServer();
		SkinFixtures.Listening air = SkinFixtures.join(helper);
		SkinFixtures.Listening offhand = SkinFixtures.join(helper);
		SkinFixtures.Listening blocks = SkinFixtures.join(helper);
		try {
			for (SkinFixtures.Listening player : List.of(air, offhand, blocks)) {
				player.getInventory().clearContent();
				player.setGameMode(GameType.SURVIVAL);
				player.arrive(helper.absoluteVec(new Vec3(2.5, 1, 2.5)));
			}
			String name = air.getGameProfile().name();
			List<String> gave = run(server, LevelBasedPermissionSet.GAMEMASTER, "itemskins give " + name + " candy_cane_test 3");
			assertThat(SkinToken.skinOf(air.getMainHandItem()).equals(Optional.of("candy_cane_test")) && air.getMainHandItem().getCount() == 3,
					"give gave " + air.getMainHandItem() + ": " + gave);
			assertThat(gave.contains("Gave 3 Skin Tokens: candy_cane_test skin to " + name + "."), "give confirmed " + gave);
			List<String> refused = run(server, LevelBasedPermissionSet.GAMEMASTER, "itemskins give " + name + " hat");
			assertThat(refused.stream().anyMatch(l -> l.contains("Dormant")) && air.getInventory().getItem(1).isEmpty(), "gave a Dormant skin's token: " + refused);
			run(server, LevelBasedPermissionSet.MODERATOR, "itemskins give " + name + " candy_cane_test");
			assertThat(air.getMainHandItem().getCount() == 3, "a moderator gave tokens");

			ItemStack paper = sentTo(air, air.getMainHandItem(), server);
			assertThat(paper.is(Items.PAPER) && paper.getHoverName().getString().equals("Skin Token: candy_cane_test skin"), "the token reached its holder as " + paper
					+ " named " + paper.getHoverName().getString());

			// Air: one click arrives as a main hand use and then an offhand one, and a held button repeats.
			air.setItemSlot(EquipmentSlot.OFFHAND, new ItemStack(Items.ENDER_PEARL));
			air.sent(Object.class);
			air.tickEnd();
			air.connection.handleUseItem(new ServerboundUseItemPacket(InteractionHand.MAIN_HAND, 1, 0, 0));
			assertThat(SkinMenuTests.title(air).equals("Claim candy_cane_test skin?"), "a right-click on air opened " + SkinMenuTests.title(air));
			var menu = air.containerMenu;
			air.connection.handleUseItem(new ServerboundUseItemPacket(InteractionHand.OFF_HAND, 2, 0, 0));
			air.tickEnd();
			air.connection.handleUseItem(new ServerboundUseItemPacket(InteractionHand.OFF_HAND, 3, 0, 0));
			air.connection.handleUseItem(new ServerboundUseItemPacket(InteractionHand.MAIN_HAND, 4, 0, 0));
			assertThat(air.containerMenu == menu && air.sent(ClientboundOpenScreenPacket.class).size() == 1, "one click didn't open the claim menu exactly once");
			assertThat(air.getOffhandItem().is(Items.ENDER_PEARL), "the offhand pearl was thrown with the token in the main hand");
			air.connection.handleContainerClose(new ServerboundContainerClosePacket(menu.containerId));
			air.tickEnd();
			air.connection.handleUseItem(new ServerboundUseItemPacket(InteractionHand.MAIN_HAND, 5, 0, 0));
			assertThat(air.containerMenu == air.inventoryMenu, "a held button reopened the claim menu at once");

			offhand.setItemSlot(EquipmentSlot.OFFHAND, SkinToken.of("candy_cane_test", 1));
			offhand.tickEnd();
			offhand.connection.handleUseItem(new ServerboundUseItemPacket(InteractionHand.OFF_HAND, 1, 0, 0));
			assertThat(offhand.containerMenu == offhand.inventoryMenu, "a token in the offhand opened " + SkinMenuTests.title(offhand));

			// A block clicked with a token: the claim menu, with a swing and a page turn.
			BlockPos stone = helper.absolutePos(new BlockPos(3, 1, 3));
			helper.getLevel().setBlockAndUpdate(stone, Blocks.STONE.defaultBlockState());
			blocks.getInventory().setItem(0, SkinToken.of("candy_cane_test", 1));
			blocks.sent(Object.class);
			blocks.tickEnd();
			blocks.connection.handleUseItemOn(new ServerboundUseItemOnPacket(InteractionHand.MAIN_HAND,
					new BlockHitResult(Vec3.atCenterOf(stone).add(0, 0.5, 0), Direction.UP, stone, false), 1));
			assertThat(SkinMenuTests.title(blocks).equals("Claim candy_cane_test skin?"), "a block clicked with a token opened " + blocks.containerMenu);
			List<Object> sent = blocks.sent(Object.class);
			assertThat(sent.stream().anyMatch(p -> p instanceof ClientboundSwingAnimationPacket a && a.entityId() == blocks.getId() && a.hand() == InteractionHand.MAIN_HAND), "the arm didn't swing: " + sent);
			assertThat(sent.stream().anyMatch(p -> p instanceof ClientboundSoundPacket s && s.getSound().value().equals(SoundEvents.BOOK_PAGE_TURN)),
					"no page turned: " + sent);
			blocks.connection.handleContainerClose(new ServerboundContainerClosePacket(blocks.containerMenu.containerId));

			// A grant re-sends the inventory, so tokens for the skin say it's owned.
			blocks.sent(Object.class);
			run(server, LevelBasedPermissionSet.ADMIN, "itemskins grant " + blocks.getGameProfile().name() + " candy_cane_test");
			assertThat(blocks.sent(ClientboundContainerSetContentPacket.class).stream().anyMatch(p -> p.containerId() == 0), "a grant didn't re-send the inventory");
		} finally {
			for (ServerPlayer player : List.of(air, offhand, blocks)) server.getPlayerList().remove(player);
		}
	}

	/**
	 * {@code /itemskins spawnchance} shows a table of each box mobs wear hats from and its chance (and
	 * any other box as one no mob wears), to the admin alone. With a box and a percent it sets that box's
	 * chance at once, leaving the other box's, saves it, and shows the table again; it's for admins only,
	 * and a percent outside 0 to 100 or a box no mob wears is refused. Set back to its default after.
	 */
	private static void spawnChance(MinecraftServer server, SkinFixtures fx) {
		String footer = "99% less for 1 to 6 hours around where a mob spawned wearing a hat, unless it despawns."
				+ " Click a box, or /itemskins spawnchance <box> <percent>.";
		List<String> shown = run(server, LevelBasedPermissionSet.ADMIN, "itemskins spawnchance");
		List<String> table = shown.size() == 1 ? List.of(shown.getFirst().split("\n")) : List.of();
		assertThat(table.size() >= 4 && table.getFirst().equals("Mob Hat chances") && table.get(1).startsWith("  ") && table.get(1).contains("  5%")
				&& table.get(2).contains("  0%") && table.getLast().equals(footer), "spawnchance showed " + shown);
		List<String> set = run(server, LevelBasedPermissionSet.ADMIN, "itemskins spawnchance winter 1.5");
		String winter = fx.skins.box(MobHats.WINTER).map(BoxSummary::displayName).orElse(MobHats.WINTER);
		assertThat(set.size() == 2 && set.getFirst().equals(winter + " Mob Hat chance set to 1.5% (was 0%) for mobs spawning from now on."
				+ " Saved in metacraft-skins.json5.") && set.get(1).contains("  1.5%") && set.get(1).contains("  5%")
				&& fx.skins.settings().mobHatChance(MobHats.WINTER) == 1.5 && fx.skins.settings().mobHatChance(MobHats.CLASSIC) == 5,
				"spawnchance winter 1.5 answered " + set + ", the setting " + fx.skins.settings());
		run(server, LevelBasedPermissionSet.ADMIN, "itemskins spawnchance winter 101");
		run(server, LevelBasedPermissionSet.ADMIN, "itemskins spawnchance winter -1");
		run(server, LevelBasedPermissionSet.ADMIN, "itemskins spawnchance treats 50");
		run(server, LevelBasedPermissionSet.GAMEMASTER, "itemskins spawnchance winter 50");
		assertThat(fx.skins.settings().mobHatChance(MobHats.WINTER) == 1.5 && fx.skins.settings().mobHatChances().keySet().equals(Set.copyOf(MobHats.BOXES)),
				"a refused spawnchance changed the chances to " + fx.skins.settings().mobHatChances());
		fx.skins.setMobHatChance(MobHats.WINTER, SkinsSettings.DEFAULTS.mobHatChance(MobHats.WINTER));
	}

	/**
	 * Skin Boxes in {@code /itemskins reload}'s reply (a line of counts, each rejection, each warning)
	 * and in the console's {@code /itemskins list}, after the skins. The boxes are deleted again after.
	 */
	private static void boxReloadAndList(MinecraftServer server, SkinFixtures fx) {
		fx.box("treats.json5", "{ name: \"Treats\", skins: [ { skin: \"candy_cane_test\", weight: 3 }, { skin: \"hat\", weight: 1 } ] }")
				.box("broken.json5", "{ name: \"Broken\" }")
				.box("notes.txt", "a list of ideas");
		List<String> reload = run(server, LevelBasedPermissionSet.ADMIN, "itemskins reload");
		assertThat(reload.contains("Skin Boxes: 1 loaded, 1 Dormant.") && reload.contains("broken is Dormant: missing field \"skins\" (broken.json5)")
				&& reload.contains("treats: hat is Dormant, left out") && reload.contains("boxes/notes.txt isn't a .json5 file, ignored"),
				"the reload reply: " + reload);
		List<String> list = run(server, LevelBasedPermissionSet.ADMIN, "itemskins list");
		int header = list.indexOf("2 Skin Boxes (1 Dormant) in " + fx.skins.boxesFolder());
		assertThat(header > 0 && list.subList(header + 1, list.size()).equals(List.of("broken Dormant: missing field \"skins\"", "treats (2 skins, 1 left out)")),
				"the list: " + list);
		try {
			for (String file : List.of("treats.json5", "broken.json5", "notes.txt")) Files.delete(fx.skins.boxesFolder().resolve(file));
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
		run(server, LevelBasedPermissionSet.ADMIN, "itemskins reload");
		List<String> none = run(server, LevelBasedPermissionSet.ADMIN, "itemskins list");
		assertThat(none.getLast().equals("0 Skin Boxes (0 Dormant) in " + fx.skins.boxesFolder()), "the list with no boxes: " + none);
	}

	/**
	 * {@code /itemskins givebox} through the dispatcher, and real right-clicks with a box, as packets:
	 * a box in the main hand on air or a block opens its Roll menu with a swing, and no vault is
	 * placed; the offhand and a spectator do nothing; a Dormant box is refused once per click. The boxes are deleted again after.
	 */
	private static void boxesInPlay(GameTestHelper helper, SkinFixtures fx) {
		MinecraftServer server = helper.getLevel().getServer();
		fx.box("treats.json5", "{ name: \"Treats\", skins: [ { skin: \"candy_cane_test\", weight: 1 } ] }").box("broken.json5", "{ name: \"Broken\" }");
		run(server, LevelBasedPermissionSet.ADMIN, "itemskins reload");
		SkinFixtures.Listening player = SkinFixtures.join(helper);
		try {
			player.getInventory().clearContent();
			player.setGameMode(GameType.SURVIVAL);
			player.arrive(helper.absoluteVec(new Vec3(2.5, 1, 2.5)));
			String name = player.getGameProfile().name();
			List<String> gave = run(server, LevelBasedPermissionSet.GAMEMASTER, "itemskins givebox " + name + " treats 3");
			for (int slot = 0; slot < 3; slot++) {
				assertThat(SkinBox.boxOf(player.getInventory().getItem(slot)).equals(Optional.of("treats")) && player.getInventory().getItem(slot).getCount() == 1,
						"givebox gave " + player.getInventory().getItem(slot) + " in slot " + slot + ": " + gave);
			}
			assertThat(gave.contains("Gave 3 Skin Boxes: Treats to " + name + "."), "givebox confirmed " + gave);
			List<String> dormant = run(server, LevelBasedPermissionSet.GAMEMASTER, "itemskins givebox " + name + " broken");
			assertThat(dormant.contains("broken is Dormant, so it can't be given: missing field \"skins\"."), "giving a Dormant box: " + dormant);
			List<String> unknown = run(server, LevelBasedPermissionSet.GAMEMASTER, "itemskins givebox " + name + " nowhere");
			assertThat(unknown.contains("There's no Skin Box nowhere. /itemskins list shows them all."), "giving an unknown box: " + unknown);
			run(server, LevelBasedPermissionSet.MODERATOR, "itemskins givebox " + name + " treats");
			assertThat(player.getInventory().getItem(3).isEmpty(), "a refused givebox gave " + player.getInventory().getItem(3));
			List<String> suggested = suggestions(server, "itemskins givebox " + name + " ");
			assertThat(suggested.equals(List.of("treats")), "givebox suggests " + suggested);

		} finally {
			server.getPlayerList().remove(player);
		}

		// One player per click: the quiet time after a click counts server ticks, which don't pass here.
		SkinFixtures.Listening air = boxHolder(helper, "treats");
		SkinFixtures.Listening blocks = boxHolder(helper, "treats");
		SkinFixtures.Listening dormant = boxHolder(helper, "broken");
		SkinFixtures.Listening offhand = boxHolder(helper, null);
		SkinFixtures.Listening spectator = boxHolder(helper, "broken");
		try {
			// Air: one click arrives as a main hand use and then an offhand one, and a held button repeats; the Roll menu opens once.
			air.sent(Object.class);
			air.tickEnd();
			air.connection.handleUseItem(new ServerboundUseItemPacket(InteractionHand.MAIN_HAND, 1, 0, 0));
			air.connection.handleUseItem(new ServerboundUseItemPacket(InteractionHand.OFF_HAND, 2, 0, 0));
			air.tickEnd();
			air.connection.handleUseItem(new ServerboundUseItemPacket(InteractionHand.MAIN_HAND, 3, 0, 0));
			assertThat(SkinMenuTests.title(air).equals("Treats") && air.sent(ClientboundOpenScreenPacket.class).size() == 1,
					"a right-click on air opened " + SkinMenuTests.title(air));

			// A block clicked with a box: the Roll menu; no vault is placed on it, and the arm swings.
			BlockPos stone = helper.absolutePos(new BlockPos(3, 1, 3));
			helper.getLevel().setBlockAndUpdate(stone, Blocks.STONE.defaultBlockState());
			blocks.sent(Object.class);
			blocks.tickEnd();
			blocks.connection.handleUseItemOn(new ServerboundUseItemOnPacket(InteractionHand.MAIN_HAND,
					new BlockHitResult(Vec3.atCenterOf(stone).add(0, 0.5, 0), Direction.UP, stone, false), 1));
			assertThat(SkinMenuTests.title(blocks).equals("Treats"), "a block clicked with a box opened " + blocks.containerMenu);
			assertThat(helper.getLevel().getBlockState(stone.above()).isAir() && blocks.getMainHandItem().getCount() == 1, "a box was placed on the block");
			List<Object> sent = blocks.sent(Object.class);
			assertThat(sent.stream().anyMatch(p -> p instanceof ClientboundSwingAnimationPacket a && a.entityId() == blocks.getId()), "the arm didn't swing: " + sent);

			// A Dormant box: one click (a main hand use, then an offhand one, then a held button's repeat) is refused once.
			dormant.tickEnd();
			dormant.connection.handleUseItem(new ServerboundUseItemPacket(InteractionHand.MAIN_HAND, 1, 0, 0));
			dormant.connection.handleUseItem(new ServerboundUseItemPacket(InteractionHand.OFF_HAND, 2, 0, 0));
			dormant.tickEnd();
			dormant.connection.handleUseItem(new ServerboundUseItemPacket(InteractionHand.MAIN_HAND, 3, 0, 0));
			assertThat(dormant.actionBar.equals(List.of("This Skin Box can't be opened right now.")), "a Dormant box: " + dormant.actionBar);

			// A box in the offhand does nothing, and nor does a spectator's.
			offhand.setItemSlot(EquipmentSlot.OFFHAND, SkinBox.of("broken"));
			offhand.tickEnd();
			offhand.connection.handleUseItem(new ServerboundUseItemPacket(InteractionHand.OFF_HAND, 1, 0, 0));
			assertThat(offhand.actionBar.isEmpty(), "a box in the offhand: " + offhand.actionBar);
			spectator.setGameMode(GameType.SPECTATOR);
			spectator.tickEnd();
			spectator.connection.handleUseItem(new ServerboundUseItemPacket(InteractionHand.MAIN_HAND, 1, 0, 0));
			assertThat(spectator.actionBar.isEmpty(), "a spectator's box: " + spectator.actionBar);
		} finally {
			for (ServerPlayer p : List.of(air, blocks, dormant, offhand, spectator)) server.getPlayerList().remove(p);
		}
		try {
			for (String file : List.of("treats.json5", "broken.json5")) Files.delete(fx.skins.boxesFolder().resolve(file));
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
		run(server, LevelBasedPermissionSet.ADMIN, "itemskins reload");
	}

	/** A player who has joined and arrived, in survival, holding one box ({@code boxId}, or nothing) in the main hand. */
	private static SkinFixtures.Listening boxHolder(GameTestHelper helper, String boxId) {
		SkinFixtures.Listening player = SkinFixtures.join(helper);
		player.getInventory().clearContent();
		player.setGameMode(GameType.SURVIVAL);
		player.arrive(helper.absoluteVec(new Vec3(2.5, 1, 2.5)));
		if (boxId != null) player.getInventory().setItem(0, SkinBox.of(boxId));
		player.heard.clear();
		player.actionBar.clear();
		return player;
	}

	private static boolean checkCommand(String command, MinecraftServer server, CommandSourceStack source) {
		try {
			server.getCommands().parseBox().parse(command, ParseContext.of(source)).unpack();
			return true;
		} catch (CommandSyntaxException e) {
			return false;
		}
	}

	/**
	 * There's no {@code extract} for anyone (the Skin Menu's Extract button replaced it), and
	 * {@code list} is for admins only. Read off the command tree, since tab-completion doesn't
	 * check permissions and test players are operators.
	 */
	private static void extractAndListAreNotPlayerCommands(GameTestHelper helper) {
		MinecraftServer server = helper.getLevel().getServer();
		assertThat(!checkCommand("/itemskins extract", server, server.createCommandSourceStack()), "/itemskins extract is still a command");
		var list = "/itemskins list";
		assertThat(!checkCommand(list, server, server.createCommandSourceStack().withPermission(LevelBasedPermissionSet.ALL))
				&& !checkCommand(list, server, server.createCommandSourceStack().withPermission(LevelBasedPermissionSet.GAMEMASTER))
				&& checkCommand(list, server, server.createCommandSourceStack().withPermission(LevelBasedPermissionSet.ADMIN)), "/itemskins list isn't for admins only");
	}

	/**
	 * The stack as a vanilla client decodes it from an inventory slot packet sent to {@code viewer}:
	 * the packet encoded by the game protocol's codec in the viewer's packet context, as their encoder would.
	 */
	private static ItemStack sentTo(ServerPlayer viewer, ItemStack stack, MinecraftServer server) {
		var codec = GameProtocols.CLIENTBOUND_TEMPLATE.bind(RegistryFriendlyByteBuf.decorator(server.registryAccess())).codec();
		ByteBuf buf = Unpooled.buffer();
		PacketContext.runWithContext(viewer.connection, () -> codec.encode(buf, new ClientboundContainerSetSlotPacket(0, 0, 36, stack)));
		return ((ClientboundContainerSetSlotPacket) codec.decode(buf)).getItem();
	}

	private static List<String> suggestions(MinecraftServer server, String command) {
		return suggestions(server.createCommandSourceStack().withPermission(LevelBasedPermissionSet.ADMIN), command);
	}

	private static List<String> suggestions(CommandSourceStack source, String command) {
		var suggestions = source.getServer().getCommands().suggestionBox().parse(command, new SuggestionContext() {
			@Override
			public @NonNull Collection<String> onlinePlayerNames() {
				return List.of();
			}

			@Override
			public @NonNull Collection<String> allTeams() {
				return List.of();
			}

			@Override
			public @NonNull Stream<Identifier> availableSounds() {
				return Stream.empty();
			}

			@Override
			public @NonNull Stream<Identifier> availablePostEffects() {
				return Stream.empty();
			}

			@Override
			public @NonNull MinecraftServer server() {
				return source.getServer();
			}

			@Override
			public @NonNull Level level() {
				return source.getLevel();
			}

			@Override
			public @NonNull Set<ResourceKey<Level>> levels() {
				return source.getServer().levelKeys();
			}

			@Override
			public @Nullable Entity entity() {
				return source.getEntity();
			}

			@Override
			public @NonNull Vec3 position() {
				return source.getPosition();
			}

			@Override
			public HolderLookup.@NonNull Provider holderLookups() {
				return source.getServer().registryAccess();
			}

			@Override
			public @NonNull CompletableFuture<Suggestions> suggestObjectiveNames(@NonNull CommandContext<?> context, @NonNull SuggestionsBuilder builder) {
				return SuggestionContext.suggest(server().getScoreboard().getObjectiveNames(), builder);
			}

			@Override
			public @NonNull CompletableFuture<Suggestions> customSuggestion(@NonNull CommandContext<?> context) {
				return Suggestions.empty();
			}

			@Override
			public <E> @NonNull CompletableFuture<Suggestions> suggestRegistryElements(
				@NonNull CommandContext<?> context, @NonNull ResourceKey<? extends Registry<? extends E>> key,
				@NonNull ElementSuggestionType elements, @NonNull SuggestionsBuilder builder, @NonNull Predicate<E> filter
			) {
				return this.holderLookups().lookup(key).map(registry -> {
					this.suggestRegistryElements(registry, elements, builder, filter);
					return builder.buildFuture();
				}).orElseGet(Suggestions::empty);
			}

			@Override
			public @NonNull FeatureFlagSet enabledFeatures() {
				return source.enabledFeatures();
			}

			@Override
			public @NonNull PermissionSet permissions() {
				return source.permissions();
			}
		});
		return suggestions.computeSuggestions().join().getList().stream().map(Suggestion::getText).toList();
	}

	/** Runs a command as the console with these permissions; returns every line it answered with. */
	private static List<String> run(MinecraftServer server, LevelBasedPermissionSet permissions, String command) {
		List<String> lines = new ArrayList<>();
		CommandSource capture = new CommandSource() {
			@Override
			public void sendSystemMessage(Component message) {
				lines.add(message.getString());
			}

			@Override
			public boolean acceptsSuccess() {
				return true;
			}

			@Override
			public boolean acceptsFailure() {
				return true;
			}

			@Override
			public boolean shouldInformAdmins() {
				return false;
			}
		};
		CommandSourceStack source = server.createCommandSourceStack().withSource(capture).withPermission(permissions);
		server.getCommands().performPrefixedCommand(source, command);
		return lines;
	}

	/** A GET the way a client sends it; the pack server refuses anything else. */
	private static CompletableFuture<HttpResponse<byte[]>> get(String url) {
		HttpRequest request = HttpRequest.newBuilder(URI.create(url))
				.header("User-Agent", "Minecraft Java/26.3")
				.header("X-Minecraft-Username", "Tester")
				.header("X-Minecraft-UUID", UndashedUuid.toString(UUID.randomUUID()))
				.build();
		return HttpClient.newHttpClient().sendAsync(request, HttpResponse.BodyHandlers.ofByteArray());
	}
}
