package se.metacraft.winter_dungeons.mc.minion;

import se.metacraft.winter_dungeons.core.boss.KrampusShapes;
import se.metacraft.winter_dungeons.core.boss.MinionKind;
import se.metacraft.winter_dungeons.mc.boss.KrampusEffects;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/** Toy Soldier: tank with sword and shield; Bayonet Charge, Defensive Formation (blocks frontal hits). */
final class MinionSoldier extends KrampusMinion {
	private static final int FORMATION_TICKS = 100;
	private static final double CHARGE_SPEED = 0.6;
	/** To either side of where it looks. */
	private static final double SHIELD_ANGLE = 75;
	private static final float SHIELDED_ELSEWHERE = 0.5f;

	private int formationLeft;
	private Vec3 chargeFrom = Vec3.ZERO;
	private Vec3 last = Vec3.ZERO;

	MinionSoldier(ServerLevel level, MinionHost host, boolean strong) {
		super(level, host, MinionKind.SOLDIER, strong);
	}

	@Override
	boolean tryAct(ServerLevel level, double distance) {
		boolean sees = hasLineOfSight(prey);
		if (distance < 9 && getHealth() < getMaxHealth() * 0.8 && ready("formation", 260)) {
			formationLeft = FORMATION_TICKS;
			begin("formation", "defensive_formation_start");
			sound(level, "item.shield.block", 1.2f, 0.7f);
		} else if (distance > 3.5 && distance < 11 && sees && ready("charge", 140)) {
			begin("charge", "bayonet_charge_start");
			sound(level, "item.armor.equip_iron", 1.5f, 0.7f);
			sound(level, "block.note_block.snare", 2f, 1f);
		} else if (distance < 2.9 && sees && ready("chop", 22)) {
			begin("chop", "basic_attack");
		} else {
			return false;
		}
		return true;
	}

	@Override
	protected void act(ServerLevel level, List<ServerPlayer> foes, String action, int tick) {
		switch (action) {
			case "chop" -> {
				hold();
				if (tick < 9) {
					facePrey(14);
				} else if (tick >= 10 && tick <= 11) {
					for (ServerPlayer player : foes) {
						if (inCone(player, 3.3, 60) && struck.add(player.getUUID()) && strike(level, player, 1)) {
							sound(level, "entity.player.attack.strong", 1f, 0.9f);
						}
					}
				}
				if (over()) {
					done(6);
				}
			}
			case "charge" -> {
				hold();
				if (tick < 12) {
					facePrey(14); // then it locks
				}
				if (tick % 4 == 0) {
					sound(level, "block.note_block.snare", 2f, 1.2f);
				}
				if (over()) {
					chargeFrom = position();
					last = position();
					begin("run", "bayonet_charge_loop");
				}
			}
			case "run" -> run(level, foes, tick);
			case "formation" -> {
				hold();
				facePrey(10);
				if (over()) {
					begin("guard", "defensive_formation_loop");
				}
			}
			case "guard" -> guard();
			default -> { // end, unguard
				hold();
				if (over()) {
					done(10);
				}
			}
		}
	}

	private void run(ServerLevel level, List<ServerPlayer> foes, int tick) {
		double moved = position().subtract(last).horizontalDistance();
		last = position();
		if (tick % 5 == 0) {
			sound(level, "entity.iron_golem.step", 1f, 1.3f);
		}
		for (ServerPlayer player : foes) {
			if (getBoundingBox().inflate(0.6, 0.2, 0.6).expandTowards(ahead(1)).intersects(player.getBoundingBox())
					&& struck.add(player.getUUID())) {
				strike(level, player, 1.2);
				KrampusEffects.throwBack(player, player.position().subtract(ahead(1)), 1.3, 0.4);
				sound(level, "item.trident.hit", 1.5f, 0.8f);
				begin("end", "bayonet_charge_end");
				return;
			}
		}
		if (tick > 4 && moved < CHARGE_SPEED * 0.3 || position().subtract(chargeFrom).horizontalDistance() > 13
				|| tick > 40 || !floorAhead(level)) {
			hold();
			begin("end", "bayonet_charge_end");
			return;
		}
		rush(CHARGE_SPEED);
	}

	private void guard() {
		facePrey(6);
		if (--formationLeft <= 0 || prey == null) {
			begin("unguard", "defensive_formation_end");
			return;
		}
		boolean walk = flatDistance(prey) > 2.5;
		if (walk) {
			rush(0.09);
		} else {
			hold();
		}
		String pose = walk ? "defensive_walk" : "defensive_formation_loop";
		boolean flinching = animation().equals("defensive_block_hit") && !over();
		if (!flinching && !animation().equals(pose)) {
			begin("guard", pose);
		}
	}

	private boolean guarding() {
		return "guard".equals(action()) || "formation".equals(action());
	}

	@Override
	protected float lets(ServerLevel level, DamageSource source) {
		if (!guarding()) {
			return 1;
		}
		Vec3 from = source.getSourcePosition();
		if (from != null && Math.abs(KrampusShapes.turn(facing, KrampusShapes.yawTo(from.x - getX(), from.z - getZ())))
				<= SHIELD_ANGLE) {
			sound(level, "item.shield.block", 1f, 0.9f);
			if ("guard".equals(action())) {
				begin("guard", "defensive_block_hit");
			}
			return 0;
		}
		return SHIELDED_ELSEWHERE;
	}

	@Override
	double near() {
		return 0;
	}

	@Override
	double far() {
		return 2.2;
	}

	@Override
	protected SoundEvent getAmbientSound() {
		return SoundEvents.ARMOR_STAND_HIT;
	}

	@Override
	protected SoundEvent getHurtSound(DamageSource source) {
		return SoundEvents.ARMOR_STAND_HIT;
	}

	@Override
	protected SoundEvent getDeathSound() {
		return SoundEvents.ARMOR_STAND_BREAK;
	}
}
