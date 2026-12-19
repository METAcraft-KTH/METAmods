import eu.pb4.polymer.core.api.entity.PolymerEntity;
import eu.pb4.polymer.core.api.entity.PolymerEntityUtils;
import eu.pb4.polymer.virtualentity.impl.HolderHolder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.network.protocol.game.ServerboundAttackPacket;
import net.minecraft.network.protocol.game.ServerboundPlayerLoadedPacket;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;
import se.metacraft.lib.util.helper.TestHelper;
import se.metacraft.winter_dungeons.core.boss.BossScaling;
import se.metacraft.winter_dungeons.core.boss.MinionKind;
import se.metacraft.winter_dungeons.core.boss.MobScaling;
import se.metacraft.winter_dungeons.core.geometry.Point;
import se.metacraft.winter_dungeons.mc.boss.KrampusBoss;
import se.metacraft.winter_dungeons.mc.boss.KrampusProps;
import se.metacraft.winter_dungeons.mc.minion.KrampusMinion;
import se.metacraft.winter_dungeons.mc.minion.KrampusMinions;
import se.metacraft.winter_dungeons.mc.minion.MinionHost;
import se.metacraft.winter_dungeons.mc.mob.DungeonMobs;
import se.metacraft.winter_dungeons.mc.mob.HitStandIn;
import se.metacraft.winter_dungeons.mc.run.RunMobs;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/** The mod's mobs have entity types of their own (SPEC.md section 15); clients get displays and a stand-in to hit. */
final class DungeonMobTests {
	private DungeonMobTests() {
	}

	static void types(GameTestHelper ctx) {
		var level = ctx.getLevel();
		Set<String> spawnable = RunMobs.mobTypeIds(level.getServer());
		for (EntityType<?> type : List.of(DungeonMobs.KRAMPUS, DungeonMobs.KRAMPUS_HITBOX, DungeonMobs.BRIDGE_SNOWMAN,
				DungeonMobs.GINGERBREAD_ARBALIST, DungeonMobs.FROST_GOLEM)) {
			String id = BuiltInRegistries.ENTITY_TYPE.getKey(type).toString();
			ctx.assertTrue(PolymerEntityUtils.isPolymerEntityType(type), id + " would be sent to vanilla clients");
			ctx.assertTrue(type.create(level, EntitySpawnReason.COMMAND) == null, id + " can be made without a Run");
			ctx.assertTrue(!spawnable.contains(id), id + " is offered for spawn points");
		}

		level.getServer().setDifficulty(Difficulty.NORMAL, true);
		var player = TestHelper.addMockPlayer(ctx);
		var scaling = new MobScaling(1, 1, 1, 1);
		var run = UUID.randomUUID();
		Vec3 at = ctx.absoluteVec(Vec3.ZERO);
		var point = new Point("minecraft:overworld", at.x, at.y, at.z, 0, 0);
		var krampus = new KrampusBoss(level, run, new BossScaling(1, 1, 1), scaling);
		ctx.assertTrue(RunMobs.spawn(level, krampus, point, run, 1, 1).isPresent(), "no Krampus");
		check(ctx, krampus, "dungeons:krampus", player);
		// His fire is aimed along a bone that is shrunk to nothing until it burns.
		krampus.appear(level);
		Vec3 fire = krampus.getHolder().direction("fx_fire1");
		Vec3 head = krampus.getHolder().direction("h_head");
		ctx.assertTrue(fire.distanceTo(head) < 0.05 && Math.abs(fire.length() - 1) < 1e-3, "the fire points " + fire + ", his head " + head);
		for (MinionKind kind : MinionKind.values()) {
			var minion = KrampusMinions.summon(level, krampus, kind, false, point, run, scaling);
			ctx.assertTrue(minion.isPresent(), "no " + kind);
			check(ctx, minion.get(), kind.id(), player);
			minion.get().discard();
		}
		krampus.discard();
		level.getServer().getPlayerList().remove(player);
		ctx.succeed();
	}

	/** Who the test's minion belongs to. */
	private record Host(KrampusProps props, LivingEntity boss) implements MinionHost {
		@Override
		public boolean isGone() {
			return false;
		}

		@Override
		public List<ServerPlayer> foesOf(KrampusMinion minion, ServerLevel level) {
			return List.of();
		}

		@Override
		public Collection<KrampusMinion> minions() {
			return List.of();
		}

		@Override
		public Optional<Vec3> home() {
			return Optional.empty();
		}

		@Override
		public LivingEntity blamedFor(KrampusMinion minion) {
			return boss;
		}
	}

	/** The model is played by BIL on displays that only players have, and the server knows where its bones are. */
	static void model(GameTestHelper ctx) {
		var level = ctx.getLevel();
		level.getServer().setDifficulty(Difficulty.NORMAL, true);
		var player = TestHelper.addMockPlayer(ctx);
		Vec3 at = ctx.absoluteVec(new Vec3(0.5, 0, 0.5));
		player.snapTo(at.x, at.y, at.z);
		var props = new KrampusProps();
		var minion = KrampusMinions.summon(level, new Host(props, player), MinionKind.SNOWMAN, false,
				new Point("minecraft:overworld", at.x, at.y, at.z, 0, 0), UUID.randomUUID(), new MobScaling(1, 1, 1, 1)).orElseThrow();
		minion.setNoGravity(true);
		var model = minion.getHolder();
		props.bolt(level, minion, at.add(0, 3, 0), at.add(0, 20, 0), 0.01, 100, 1, 1, 0);
		ctx.runAfterDelay(8, () -> {
			ctx.assertTrue(model.current().equals("spawn") && model.elapsed() >= 7, "played " + model.elapsed() + " of " + model.current());
			ctx.assertTrue(model.getAnimator().isPlaying("spawn"), "BIL doesn't play the spawn animation");
			ctx.assertTrue(!model.getWatchingPlayers().isEmpty(), "nobody sees the model");
			ctx.assertTrue(hittable(player, model.getCritParticleId()), "the player has nothing to hit");
			player.setGameMode(GameType.SPECTATOR);
			var around = minion.getBoundingBox().inflate(6);
			ctx.assertTrue(level.getEntitiesOfClass(Display.class, around, d -> d.getType() != DungeonMobs.PROP).isEmpty(),
					"the model's displays are in the world");
			var carriers = level.getEntitiesOfClass(Display.class, around, d -> d.getType() == DungeonMobs.PROP);
			ctx.assertTrue(carriers.size() == 1, carriers.size() + " props");
			model.start("hurt"); // short: it can be hurt once its first animation is over
		});
		ctx.runAfterDelay(20, () -> {
			ctx.assertTrue(!hittable(player, model.getCritParticleId()), "a spectator sees the stand-in");
			ctx.assertTrue(!model.getWatchingPlayers().isEmpty(), "a spectator doesn't see the model");
			player.setGameMode(GameType.SURVIVAL);
			Vec3 head = model.bone("h_head");
			ctx.assertTrue(head.y > minion.getY() + 0.8 && head.distanceTo(minion.position()) < 3, "the head is at " + head);
			props.clear();
		});
		ctx.runAfterDelay(50, () -> {
			// Through the packet a client sends, at the id it has.
			float health = minion.getHealth();
			player.snapTo(at.x + 1.5, at.y, at.z);
			player.connection.handleAcceptPlayerLoad(new ServerboundPlayerLoadedPacket()); // or the server ignores it
			ctx.assertTrue(model.getCritParticleId() != minion.getId(), "there is no stand-in to hit");
			player.connection.handleAttack(new ServerboundAttackPacket(model.getCritParticleId()));
			if (minion.getHealth() >= health) {
				player.attack(minion);
				ctx.fail("a blow on the stand-in doesn't hurt the mob; one on the mob itself "
						+ (minion.getHealth() < health ? "does" : "doesn't either"));
			}
			minion.discard();
			level.getServer().getPlayerList().remove(player);
			ctx.succeed();
		});
	}

	private static boolean hittable(ServerPlayer player, int id) {
		return ((HolderHolder) player.connection).polymer$getHolders().stream()
				.anyMatch(holder -> holder instanceof HitStandIn && holder.isPartOf(id));
	}

	private static void check(GameTestHelper ctx, Entity mob, String id, ServerPlayer player) {
		String type = BuiltInRegistries.ENTITY_TYPE.getKey(mob.getType()).toString();
		ctx.assertTrue(type.equals(id), id + " is a " + type + " on the server");
		ctx.assertTrue(mob instanceof PolymerEntity shown
				&& shown.getPolymerEntityType(player.connection.getPacketContext()) == EntityTypes.BLOCK_DISPLAY,
				id + " is something else on clients");
	}
}
