package se.metacraft.winter_dungeons.core.run;

import java.util.UUID;

/** What happens to a player with Run data when they log in (SPEC.md section 4, Disconnect and reconnect; End). */
public enum Reconnect {
	/** No Run data: nothing to do. */
	NOT_IN_A_RUN,
	/** Living Participant of the still-active Run: keeps playing as they were. */
	CONTINUE,
	/** Fallen Participant of the still-active Run: spectating again, camera set again. */
	SPECTATE_AGAIN,
	/** Their Run ended while they were offline: sent out as at the End. */
	SEND_OUT,
	/** Their Run was cancelled at startup: sent out, with the restart notice. */
	SEND_OUT_RESTART_CANCELLED,
	/** An admin stopped their Run while they were offline: sent out, with the admin-cancel notice. */
	SEND_OUT_ADMIN_CANCELLED;

	public static Reconnect of(UUID player, ParticipantState saved, Runs runs, RestartCancels cancels) {
		if (saved == null) {
			return NOT_IN_A_RUN;
		}
		if (runs.runOf(player).filter(run -> run.id().equals(saved.runId())).isPresent()) {
			return saved.fallen() ? SPECTATE_AGAIN : CONTINUE;
		}
		if (cancels.isPending(saved.runId(), player)) {
			return SEND_OUT_RESTART_CANCELLED;
		}
		return cancels.isAdminPending(saved.runId(), player) ? SEND_OUT_ADMIN_CANCELLED : SEND_OUT;
	}
}
