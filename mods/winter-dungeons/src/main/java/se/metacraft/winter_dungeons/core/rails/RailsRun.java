package se.metacraft.winter_dungeons.core.rails;

import se.metacraft.winter_dungeons.core.geometry.Cell;
import se.metacraft.winter_dungeons.core.geometry.Side;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * The cart of Room 1 in one Run (SPEC.md section 16): driving along connected rails, fuel, stations, and getting it
 * free again. Not saved: Runs are never resumed.
 */
public final class RailsRun {
	/** The rails as they lie now. */
	public interface Track {
		Optional<RailShape> at(Cell cell);
	}

	public enum State {
		DRIVING,
		/** At the end of the rails; uses nothing. */
		WAITING,
		/** Out of fuel away from a station: about to return to the last one. */
		EMPTY,
		/** The rail under it is gone: about to return to the last station. */
		DERAILED,
		/** At the gate. */
		ARRIVED
	}

	/**
	 * What happened in one tick.
	 *
	 * @param station     the one it loaded fuel at (0 = the cart start)
	 * @param reachedGate it has arrived
	 * @param returned    it was put back to its last station
	 */
	public record Step(Optional<Integer> station, boolean reachedGate, boolean returned) {
		private static final Step NOTHING = new Step(Optional.empty(), false, false);
	}

	private record Place(double x, double y, double z) {
		Place towards(Place to, double part) {
			return new Place(x + (to.x - x) * part, y + (to.y - y) * part, z + (to.z - z) * part);
		}
	}

	private static final double MIDDLE = 0.5;
	private static final double ROUNDING = 1e-9;

	private final List<Cell> stations;
	private final Cell gateEnd;
	private final List<Integer> legFuel;
	private final double blocksPerTick;
	private final int returnTicks;

	/** The one it stands on, or drives away from. */
	private Cell cell;
	/** Where it drove last, or drives now; which side it faces at the start. */
	private Side heading;
	/** At the cart start before anything else: it may leave any way. */
	private boolean fresh = true;
	/** The one it drives to; {@code null} while it stands. */
	private Cell target;
	private double progress;
	private Place from;
	private Place edge;
	private Place to;

	private final Side startFacing;
	private int lastStation;
	private Side stationHeading;
	private boolean stationFresh = true;
	private int fuel;
	private int strandedTicks;
	private State state = State.WAITING;

	/**
	 * @param facing   which way it goes from the start if there are several
	 * @param stations in order, without the start
	 * @param legFuel  what the start and each station load
	 */
	public RailsRun(Cell start, Side facing, List<Cell> stations, Cell gateEnd, List<Integer> legFuel,
			double blocksPerTick, int returnTicks) {
		this.stations = new ArrayList<>(List.of(start));
		this.stations.addAll(stations);
		this.gateEnd = gateEnd;
		this.legFuel = List.copyOf(legFuel);
		this.blocksPerTick = blocksPerTick;
		this.returnTicks = returnTicks;
		this.heading = facing;
		this.startFacing = facing;
		this.stationHeading = facing;
		standAt(start, Optional.empty());
		this.fuel = fullFuel();
	}

	/** Call every tick. */
	public Step tick(Track track) {
		if (state == State.ARRIVED) {
			return Step.NOTHING;
		}
		double left = blocksPerTick;
		Optional<Integer> loaded = Optional.empty();
		if (target != null) {
			progress += left;
			if (progress < 1 - ROUNDING) {
				return Step.NOTHING;
			}
			left = progress - 1;
			standAt(target, track.at(target));
			if (cell.equals(gateEnd)) {
				state = State.ARRIVED;
				return new Step(Optional.empty(), true, false);
			}
			loaded = load();
			if (left <= ROUNDING) {
				return new Step(loaded, false, false);
			}
		}
		depart(track, left);
		if (state != State.EMPTY && state != State.DERAILED) {
			strandedTicks = 0;
			return new Step(loaded, false, false);
		}
		if (++strandedTicks < returnTicks) {
			return Step.NOTHING;
		}
		returnToStation(track);
		return new Step(Optional.empty(), false, true);
	}

	private void standAt(Cell at, Optional<RailShape> shape) {
		cell = at;
		target = null;
		from = middle(at, shape);
	}

	private Optional<Integer> load() {
		int station = stations.indexOf(cell);
		if (station < 0) {
			return Optional.empty();
		}
		lastStation = station;
		stationHeading = heading;
		stationFresh = false;
		fuel = fullFuel();
		return Optional.of(station);
	}

	private void depart(Track track, double firstPart) {
		Optional<RailShape> shape = track.at(cell);
		standAt(cell, shape);
		if (shape.isEmpty()) {
			state = cell.equals(stations.get(lastStation)) ? State.WAITING : State.DERAILED;
			return;
		}
		if (fuel == 0) {
			state = State.EMPTY;
			return;
		}
		Optional<Side> side = nextSide(track, shape.get());
		if (side.isEmpty()) {
			state = State.WAITING;
			return;
		}
		heading = side.get();
		fresh = false;
		fuel--;
		target = connected(track, shape.get(), heading).orElseThrow();
		progress = firstPart;
		edge = new Place(cell.x() + MIDDLE + heading.dx() * MIDDLE, cell.y() + shape.get().rise(heading),
				cell.z() + MIDDLE + heading.dz() * MIDDLE);
		to = middle(target, track.at(target));
		state = State.DRIVING;
	}

	private Optional<Side> nextSide(Track track, RailShape shape) {
		Optional<Side> onward = fresh ? Optional.empty() : shape.other(heading.opposite());
		if (onward.isPresent()) {
			return onward.filter(side -> connected(track, shape, side).isPresent());
		}
		// The rail doesn't lead back where it came from (any more): straight on, or else any way there is.
		if (shape.exits().contains(heading) && connected(track, shape, heading).isPresent()) {
			return Optional.of(heading);
		}
		return shape.exits().stream().filter(side -> connected(track, shape, side).isPresent()).findFirst();
	}

	/** The rail this one is connected to at that exit. */
	private Optional<Cell> connected(Track track, RailShape shape, Side exit) {
		Side back = exit.opposite();
		int rise = shape.rise(exit);
		Cell level = cell.beside(exit, rise);
		if (track.at(level).filter(s -> s.exits().contains(back) && s.rise(back) == 0).isPresent()) {
			return Optional.of(level);
		}
		Cell below = cell.beside(exit, rise - 1);
		return track.at(below).filter(s -> s.exits().contains(back) && s.rise(back) == 1).map(s -> below);
	}

	private void returnToStation(Track track) {
		Cell station = stations.get(lastStation);
		standAt(station, track.at(station));
		heading = stationHeading;
		fresh = stationFresh;
		fuel = fullFuel();
		strandedTicks = 0;
		state = State.WAITING;
	}

	/**
	 * Back to the cart start with its fuel, as at the beginning (user, 2026-12-11: when it is stuck or out of fuel). The
	 * rails stay where they are.
	 */
	public void resetToStart(Track track) {
		lastStation = 0;
		stationHeading = startFacing;
		stationFresh = true;
		returnToStation(track);
	}

	/** Whether it stands at a station (the cart start included). */
	public boolean isAtStation() {
		return target == null && stations.contains(cell);
	}

	/** Somebody turns it around: at once if it drives, otherwise it looks for a way back from now on. */
	public void turn(Track track) {
		if (state == State.ARRIVED) {
			return;
		}
		if (target != null) {
			Cell back = cell;
			Place start = from;
			cell = target;
			from = to;
			target = back;
			to = start;
			progress = 1 - progress;
			heading = heading.opposite();
			return;
		}
		Side ahead = track.at(cell).flatMap(shape -> shape.other(heading.opposite())).orElse(heading);
		heading = ahead.opposite();
		fresh = false;
	}

	/** Whether it stands on this rail, or is between it and another: that one can't be taken. */
	public boolean isOn(Cell rail) {
		return rail.equals(cell) || rail.equals(target);
	}

	/** Fixed for the Run, unlike rails players lay: the start, the stations and the gate end. */
	public boolean isStop(Cell rail) {
		return stations.contains(rail) || rail.equals(gateEnd);
	}

	public State state() {
		return state;
	}

	public int fuel() {
		return fuel;
	}

	/** What its last station loads. */
	public int fullFuel() {
		return legFuel.get(lastStation);
	}

	/** The last one it loaded fuel at; 0 = the cart start. */
	public int lastStation() {
		return lastStation;
	}

	/** The way it drives, or drove last. */
	public Side heading() {
		return heading;
	}

	public double x() {
		return place().x;
	}

	/** Where the rail lies: the bottom of a level one's block. */
	public double y() {
		return place().y;
	}

	public double z() {
		return place().z;
	}

	private Place place() {
		if (target == null) {
			return from;
		}
		return progress < MIDDLE ? from.towards(edge, progress / MIDDLE) : edge.towards(to, (progress - MIDDLE) / MIDDLE);
	}

	private static Place middle(Cell cell, Optional<RailShape> rail) {
		double x = cell.x() + MIDDLE;
		double y = cell.y();
		double z = cell.z() + MIDDLE;
		if (rail.filter(RailShape::climbs).isPresent()) {
			y += MIDDLE;
		} else if (rail.filter(RailShape::bends).isPresent()) {
			for (Side exit : rail.get().exits()) {
				x += exit.dx() * MIDDLE / 2;
				z += exit.dz() * MIDDLE / 2;
			}
		}
		return new Place(x, y, z);
	}
}
