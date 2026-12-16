package se.metacraft.winter_dungeons.core.boss;

import org.junit.jupiter.api.Test;
import se.metacraft.winter_dungeons.core.config.DungeonsConfig;
import se.metacraft.winter_dungeons.core.dungeon.Difficulty;

import java.util.EnumSet;
import java.util.List;
import java.util.Optional;
import java.util.Random;
import java.util.Set;
import java.util.function.IntUnaryOperator;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Phases, attack choice, hit shapes and scaling of the Krampus fight (SPEC.md section 15). */
class KrampusTest {
	private static KrampusBrain brain() {
		Random random = new Random(7);
		return new KrampusBrain(random::nextInt);
	}

	private static KrampusBrain.Situation at(KrampusPhase phase, double distance) {
		return new KrampusBrain.Situation(phase, distance, true, 0);
	}

	/** Everything he ever uses in a phase, over many choices at all distances. */
	private static Set<KrampusAttack> used(KrampusPhase phase) {
		KrampusBrain brain = brain();
		Set<KrampusAttack> used = EnumSet.noneOf(KrampusAttack.class);
		for (int i = 0; i < 2000; i++) {
			brain.choose(at(phase, i % 25), i * 400L).ifPresent(used::add);
		}
		return used;
	}

	// ---- phases ----

	@Test
	void phasesChangeAtHalfAndAQuarter() {
		assertEquals(KrampusPhase.HUNT, KrampusPhase.HUNT.at(0.51));
		assertEquals(KrampusPhase.BELLS, KrampusPhase.HUNT.at(0.5));
		assertEquals(KrampusPhase.BELLS, KrampusPhase.BELLS.at(0.26));
		assertEquals(KrampusPhase.KRAMPUSNACHT, KrampusPhase.BELLS.at(0.25));
	}

	@Test
	void oneHugeHitSkipsAPhase() {
		assertEquals(KrampusPhase.KRAMPUSNACHT, KrampusPhase.HUNT.at(0.2));
	}

	@Test
	void healingNeverBringsAPhaseBack() {
		assertEquals(KrampusPhase.KRAMPUSNACHT, KrampusPhase.KRAMPUSNACHT.at(1));
		assertEquals(KrampusPhase.BELLS, KrampusPhase.BELLS.at(0.9));
	}

	@Test
	void krampusnachtIsFasterAndMoreAggressive() {
		assertTrue(KrampusPhase.KRAMPUSNACHT.speed() > KrampusPhase.BELLS.speed());
		assertTrue(KrampusPhase.KRAMPUSNACHT.pauseTicks() < KrampusPhase.BELLS.pauseTicks());
	}

	// ---- attack choice ----

	@Test
	void firstPhaseUsesWhipBreathAndCharge() {
		assertEquals(EnumSet.of(KrampusAttack.CHAIN_WHIP, KrampusAttack.HELLFIRE_BREATH, KrampusAttack.CHARGE),
				used(KrampusPhase.HUNT));
	}

	@Test
	void secondPhaseAddsBellAndSack() {
		assertEquals(EnumSet.complementOf(EnumSet.of(KrampusAttack.FIRE_WHIP, KrampusAttack.BASIC)), used(KrampusPhase.BELLS));
	}

	@Test
	void krampusnachtWhipsBurn() {
		assertEquals(EnumSet.complementOf(EnumSet.of(KrampusAttack.CHAIN_WHIP, KrampusAttack.BASIC)), used(KrampusPhase.KRAMPUSNACHT));
	}

	@Test
	void clawsAreQuickAndOnlyForCloseTargets() {
		KrampusBrain brain = brain();
		assertFalse(brain.claws(6, 0));
		assertTrue(brain.claws(3, 0));
		assertFalse(brain.claws(3, 10));
		assertTrue(brain.claws(3, 18));
	}

	@Test
	void whipsOnlyReachCloseTargets() {
		for (int i = 0; i < 200; i++) {
			Optional<KrampusAttack> far = brain().choose(at(KrampusPhase.HUNT, 8), i * 400L);
			assertFalse(far.filter(a -> a == KrampusAttack.CHAIN_WHIP).isPresent());
		}
		assertTrue(used(KrampusPhase.HUNT).contains(KrampusAttack.CHAIN_WHIP));
	}

	@Test
	void breathAndChargeNeedToSeeTheTarget() {
		assertEquals(Optional.empty(),
				brain().choose(new KrampusBrain.Situation(KrampusPhase.HUNT, 12, false, 0), 0));
	}

	@Test
	void anAttackWaitsForItsCooldown() {
		KrampusBrain brain = brain();
		// Close, out of sight: only the whip fits.
		KrampusBrain.Situation hidden = new KrampusBrain.Situation(KrampusPhase.HUNT, 1, false, 0);
		assertEquals(Optional.of(KrampusAttack.CHAIN_WHIP), brain.choose(hidden, 100));
		assertEquals(Optional.empty(), brain.choose(hidden, 159));
		assertEquals(Optional.of(KrampusAttack.CHAIN_WHIP), brain.choose(hidden, 160));
	}

	@Test
	void specialAttacksNeverComeTwiceInARow() {
		KrampusBrain brain = brain();
		KrampusAttack last = null;
		for (int i = 0; i < 500; i++) {
			KrampusAttack now = brain.choose(at(KrampusPhase.BELLS, 5), i * 1000L).orElseThrow();
			assertFalse(now == last && now != KrampusAttack.CHAIN_WHIP, now + " twice in a row");
			last = now;
		}
	}

	@Test
	void onlyTheBellWhileMinionsLiveAndOnlyAfterItsCooldown() {
		for (KrampusPhase phase : List.of(KrampusPhase.BELLS, KrampusPhase.KRAMPUSNACHT)) {
			KrampusBrain brain = brain();
			KrampusBrain.Situation guarded = new KrampusBrain.Situation(phase, 5, true, 1);
			int cooldown = KrampusAttack.BELL_OF_TERROR.cooldownTicks();
			for (int i = 0; i < 20; i++) {
				long tick = (long) i * cooldown;
				assertEquals(Optional.of(KrampusAttack.BELL_OF_TERROR), brain.choose(guarded, tick));
				assertEquals(Optional.empty(), brain.choose(guarded, tick + cooldown - 1));
			}
		}
	}

	// ---- minions ----

	@Test
	void theSackSummonsThreeToFive() {
		IntUnaryOperator low = n -> 0;
		IntUnaryOperator high = n -> n - 1;
		assertEquals(3, KrampusBrain.minions(KrampusPhase.BELLS, 3, 1, low));
		assertEquals(4, KrampusBrain.minions(KrampusPhase.BELLS, 3, 1, high));
		assertEquals(4, KrampusBrain.minions(KrampusPhase.KRAMPUSNACHT, 3, 1, low));
		assertEquals(5, KrampusBrain.minions(KrampusPhase.KRAMPUSNACHT, 3, 1, high));
	}

	@Test
	void morePlayersFaceMoreMinions() {
		IntUnaryOperator low = n -> 0;
		IntUnaryOperator high = n -> n - 1;
		int[][] wanted = {{3, 4}, {4, 5}, {6, 7}, {8, 9}, {10, 11}, {11, 12}};
		for (int players = 1; players <= 6; players++) {
			int fewest = BossScaling.of(DungeonsConfig.defaults(), Difficulty.EASY, players).minions();
			assertEquals(wanted[players - 1][0], KrampusBrain.minions(KrampusPhase.BELLS, fewest, 1, low));
			assertEquals(wanted[players - 1][1], KrampusBrain.minions(KrampusPhase.BELLS, fewest, 1, high));
		}
		assertEquals(KrampusBrain.MAX_MINIONS, KrampusBrain.minions(KrampusPhase.KRAMPUSNACHT, 10, 1.25, high));
	}

	@Test
	void aBigSquadHasFewSnowmen() {
		Random random = new Random(11);
		for (int i = 0; i < 200; i++) {
			List<MinionKind> squad = MinionKind.squad(KrampusBrain.MAX_MINIONS, List.of(), random::nextInt);
			assertEquals(KrampusBrain.MAX_MINIONS, squad.size());
			assertTrue(squad.stream().filter(k -> k == MinionKind.SNOWMAN).count() <= 3);
		}
	}

	@Test
	void harderBringsAFewMoreMinions() {
		MobScaling normal = MobScaling.of(DungeonsConfig.defaults(), Difficulty.EASY, 1);
		assertEquals(1, normal.minionCount(), 1e-9);
		MobScaling hard = MobScaling.of(DungeonsConfig.defaults(), Difficulty.HARD, 5);
		assertEquals(1.25, hard.minionCount(), 1e-9);
	}

	@Test
	void theSackCoolsDownFromTheLastMinionsDeath() {
		KrampusBrain brain = brain();
		// Far away and out of sight: only the sack fits.
		KrampusBrain.Situation alone = new KrampusBrain.Situation(KrampusPhase.BELLS, 35, false, 0);
		assertEquals(Optional.of(KrampusAttack.NAUGHTY_SACK), brain.choose(alone, 100));
		brain.choose(new KrampusBrain.Situation(KrampusPhase.BELLS, 5, true, 2), 2000); // a whip in between
		brain.minionsDied(5000);
		assertEquals(Optional.empty(), brain.choose(alone, 5000 + KrampusAttack.NAUGHTY_SACK.cooldownTicks() - 1));
		assertEquals(Optional.of(KrampusAttack.NAUGHTY_SACK),
				brain.choose(alone, 5000 + KrampusAttack.NAUGHTY_SACK.cooldownTicks()));
	}

	@Test
	void onlyKrampusnachtMinionsAreStrong() {
		assertFalse(KrampusBrain.strongMinions(KrampusPhase.BELLS));
		assertTrue(KrampusBrain.strongMinions(KrampusPhase.KRAMPUSNACHT));
	}

	// ---- shapes ----

	@Test
	void coneFollowsMinecraftYaw() {
		assertTrue(KrampusShapes.inCone(0, 5, 0, 6, 30, 0.3), "south is yaw 0");
		assertTrue(KrampusShapes.inCone(-5, 0, 90, 6, 30, 0.3), "west is yaw 90");
		assertFalse(KrampusShapes.inCone(0, -5, 0, 6, 30, 0.3), "behind");
		assertFalse(KrampusShapes.inCone(0, 7, 0, 6, 30, 0.3), "too far");
		assertTrue(KrampusShapes.inCone(0, 6.2, 0, 6, 30, 0.3), "its edge is in reach");
		assertTrue(KrampusShapes.inCone(0, -0.3, 0, 6, 30, 0.3), "inside him");
	}

	@Test
	void turnsTheShortWay() {
		assertEquals(20, KrampusShapes.turn(350, 10), 1e-4);
		assertEquals(-20, KrampusShapes.turn(-170, 170), 1e-4);
		assertEquals(355, KrampusShapes.turnTowards(350, 30, 5), 1e-4);
		assertEquals(30, KrampusShapes.turnTowards(27, 30, 5), 1e-4);
	}

	@Test
	void aWaveTouchesOnlyTheBandItCovers() {
		KrampusWave wave = new KrampusWave(18);
		for (int i = 0; i < 10; i++) {
			wave.tick();
		}
		assertEquals(9, wave.front(), 1e-9);
		assertTrue(wave.touches(9.2, 0.3));
		assertTrue(wave.touches(4.1, 0.3));
		assertFalse(wave.touches(9.5, 0.3));
		assertFalse(wave.touches(3.8, 0.3));
	}

	@Test
	void aWaveEndsAtItsReach() {
		KrampusWave wave = new KrampusWave(18);
		for (int i = 0; i < 100 && !wave.over(); i++) {
			wave.tick();
			assertFalse(wave.touches(18.5, 0.3));
		}
		assertTrue(wave.over());
	}

	/** Height of the feet in each tick of a vanilla jump; the next jump starts after the last. */
	private static final double[] JUMP = {0, 0.42, 0.753, 1.001, 1.166, 1.249, 1.252, 1.177, 1.024, 0.797, 0.495, 0.121};

	/** Whether a wave starting at {@code start} hits a player this far away. */
	private static boolean hit(double distance, int start, java.util.function.IntToDoubleFunction height) {
		KrampusWave wave = new KrampusWave(18);
		for (int tick = start; !wave.over(); tick++) {
			wave.tick();
			double above = height.applyAsDouble(tick);
			if (wave.touches(distance, 0.3) && !KrampusShapes.jumpsOver(above == 0, above)) {
				return true;
			}
		}
		return false;
	}

	@Test
	void justKeepingOnJumpingGetsHit() {
		for (double distance = 4.5; distance < 17; distance += 0.1) {
			for (int step = 0; step < JUMP.length; step++) {
				int from = step;
				java.util.function.IntToDoubleFunction hopping = tick -> JUMP[(tick + from) % JUMP.length];
				for (int gap : new int[] {17, 18, 19}) {
					assertTrue(hit(distance, 0, hopping) || hit(distance, gap, hopping), distance + " blocks, step " + step);
				}
			}
		}
	}

	@Test
	void timedJumpsClearBothWaves() {
		for (double distance = 4.5; distance < 17; distance += 0.1) {
			int window = 0;
			for (int jumpAt = 0; jumpAt < 40; jumpAt++) {
				int at = jumpAt;
				// One jump for each wave, as late after its start.
				java.util.function.IntToDoubleFunction timed = tick -> {
					int since = tick >= at + 18 ? tick - at - 18 : tick - at;
					return since >= 0 && since < JUMP.length ? JUMP[since] : 0;
				};
				if (!hit(distance, 0, timed) && !hit(distance, 18, timed)) {
					window++;
				}
			}
			assertTrue(window >= 4, distance + " blocks: only " + window + " ticks to jump in");
		}
	}

	// ---- whom he goes for ----

	@Test
	void fewFoesTheNearestHoldsHim() {
		Random random = new Random(1);
		for (int i = 0; i < 300; i++) {
			assertEquals(0, KrampusTarget.choose(1 + i % 3, false, random::nextInt));
		}
	}

	@Test
	void withFourOrMoreHeGoesForSomebodyElseNowAndThen() {
		Random random = new Random(1);
		int[] chosen = new int[5];
		for (int i = 0; i < 3000; i++) {
			chosen[KrampusTarget.choose(5, false, random::nextInt)]++;
		}
		assertEquals(2000, chosen[0], 120);
		for (int other = 1; other < 5; other++) {
			assertEquals(250, chosen[other], 60);
		}
	}

	@Test
	void inKrampusnachtHeGoesForAnyone() {
		Random random = new Random(1);
		Set<Integer> chosen = new java.util.HashSet<>();
		for (int i = 0; i < 100; i++) {
			chosen.add(KrampusTarget.choose(2, true, random::nextInt));
		}
		assertEquals(Set.of(0, 1), chosen);
	}

	// ---- hits on him ----

	@Test
	void everyAttackersHitsCount() {
		HitWindows hits = new HitWindows();
		for (int player = 0; player < 5; player++) {
			assertEquals(8, hits.admit(new java.util.UUID(0, player), 8, 100));
		}
	}

	@Test
	void oneAttackerHasMinecraftsPause() {
		HitWindows hits = new HitWindows();
		java.util.UUID player = new java.util.UUID(0, 1);
		assertEquals(5, hits.admit(player, 5, 100));
		assertEquals(0, hits.admit(player, 5, 104));
		assertEquals(3, hits.admit(player, 8, 105), "a stronger hit adds the difference");
		assertEquals(0, hits.admit(player, 8, 109));
		assertEquals(5, hits.admit(player, 5, 110));
	}

	// ---- shapes ----

	@Test
	void aShockwaveCanBeJumped() {
		assertTrue(KrampusShapes.jumpsOver(false, 1));
		assertFalse(KrampusShapes.jumpsOver(false, 0.1), "barely off the ground");
		assertFalse(KrampusShapes.jumpsOver(true, 1), "standing on an edge");
	}

	// ---- scaling ----

	@Test
	void soloNormalHas1450Health() {
		BossScaling scaling = BossScaling.of(DungeonsConfig.defaults(), Difficulty.EASY, 1);
		assertEquals(1450, KrampusStats.BASE_HEALTH * KrampusStats.healthMultiplier(scaling)
				/ KrampusStats.damageTaken(scaling), 1e-9);
		assertEquals(18, KrampusStats.BASE_DAMAGE * scaling.damage(), 1e-9);
	}

	@Test
	void healthAboveMinecraftsCapBecomesToughness() {
		// 200 x 5 x 2.0 x 5.2 = 10400 HP for 4 players on Hard
		BossScaling scaling = BossScaling.of(DungeonsConfig.defaults(), Difficulty.HARD, 4);
		double health = KrampusStats.BASE_HEALTH * KrampusStats.healthMultiplier(scaling);
		assertEquals(1024, health, 1e-9);
		assertEquals(10400, health / KrampusStats.damageTaken(scaling), 1e-9);
	}

	// ---- charge ----

	/** Runs a charge to its end; {@code hitAfter} = tick at which he hits somebody, or never if negative. */
	private static double run(KrampusCharge charge, int hitAfter) {
		double travelled = 0;
		for (int tick = 0; tick < 200; tick++) {
			if (tick == hitAfter) {
				charge.hitSomebody();
			}
			double speed = charge.tick(travelled);
			if (speed == 0) {
				return travelled;
			}
			travelled += speed;
		}
		throw new AssertionError("never stopped");
	}

	@Test
	void aChargeStopsWithin25Blocks() {
		assertEquals(25, run(new KrampusCharge(1.1, 100), -1), 1.2);
		assertTrue(run(new KrampusCharge(1.3, 100), -1) <= 25.01);
		assertTrue(run(new KrampusCharge(1.1, 20), -1) <= 20.01);
	}

	@Test
	void hittingSomebodyBrakesHim() {
		double hit = run(new KrampusCharge(1.1, 25), 3);
		assertTrue(hit > 5 && hit < 13, "stopped after " + hit);
	}

	@Test
	void chargeDamageFallsEvenlyWithHisSpeed() {
		KrampusCharge charge = new KrampusCharge(1.1, 25);
		charge.tick(0);
		assertEquals(12, charge.damage(), 1e-4);
		charge.hitSomebody();
		float before = charge.damage();
		for (int i = 1; i <= 7; i++) {
			charge.tick(i);
			assertEquals(12 / 14.0, before - charge.damage(), 1e-3);
			before = charge.damage();
		}
		assertEquals(6, charge.damage(), 1e-3);
	}

	// ---- recharge ----

	@Test
	void rechargeHealsByMinionsAndTime() {
		KrampusRecharge recharge = new KrampusRecharge();
		recharge.begin();
		double one = recharge.tick(1);
		assertEquals(3 * one, recharge.tick(3), 1e-9);
		assertEquals(0, recharge.tick(0), 1e-9);
		assertEquals(KrampusRecharge.PER_MINION_SECOND, one * 20, 1e-9);
	}

	@Test
	void rechargeEndsWithTimeOrWithoutMinions() {
		KrampusRecharge recharge = new KrampusRecharge();
		recharge.begin();
		assertFalse(recharge.over(2));
		assertTrue(recharge.over(0));
		for (int i = 0; i < KrampusRecharge.MAX_TICKS; i++) {
			recharge.tick(1);
		}
		assertTrue(recharge.over(1));
	}

	@Test
	void rechargeIsCappedPerTimeAndPerFight() {
		KrampusRecharge recharge = new KrampusRecharge();
		double fight = 0;
		for (int n = 0; n < 6; n++) {
			recharge.begin();
			double healed = 0;
			while (!recharge.over(KrampusBrain.MAX_MINIONS)) {
				healed += recharge.tick(KrampusBrain.MAX_MINIONS);
			}
			assertTrue(healed <= KrampusRecharge.PER_RECHARGE + 1e-9);
			fight += healed;
		}
		assertEquals(KrampusRecharge.PER_FIGHT, fight, 1e-9);
		assertFalse(recharge.worthwhile(8));
	}

	// ---- minions ----

	@Test
	void theSackBringsDifferentKinds() {
		Random random = new Random(3);
		for (int i = 0; i < 200; i++) {
			List<MinionKind> squad = MinionKind.squad(4, List.of(), random::nextInt);
			assertEquals(4, squad.size());
			assertEquals(4, Set.copyOf(squad).size());
		}
	}

	@Test
	void onlyOneCarolerAndReindeerAtATime() {
		Random random = new Random(5);
		List<MinionKind> alive = List.of(MinionKind.CAROLER, MinionKind.REINDEER);
		for (int i = 0; i < 200; i++) {
			List<MinionKind> squad = MinionKind.squad(4, alive, random::nextInt);
			assertFalse(squad.contains(MinionKind.CAROLER) || squad.contains(MinionKind.REINDEER));
			assertEquals(4, squad.size());
		}
	}

	@Test
	void aLobLandsWhereItAimed() {
		double[] v = KrampusShapes.lob(8, -1, 3, 0.05, 16);
		double x = 0;
		double y = 0;
		double z = 0;
		for (int i = 0; i < 16; i++) {
			x += v[0];
			y += v[1];
			z += v[2];
			v[1] -= 0.05;
		}
		assertEquals(8, x, 1e-9);
		assertEquals(-1, y, 1e-9);
		assertEquals(3, z, 1e-9);
	}
}
