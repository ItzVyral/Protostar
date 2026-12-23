package fr.vyral.protostar.hole;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/** A set of whole numbers, kept as ranges: half a million things in a row are only two numbers. Both ends of a range are in it. */
final class Ranges {
	private final TreeMap<Long, Long> ranges = new TreeMap<>();
	private long size;

	static Ranges of(List<Long> ends) {
		Ranges found = new Ranges();
		for (int index = 0; index + 1 < ends.size(); index += 2) {
			found.add(ends.get(index), ends.get(index + 1));
		}
		return found;
	}

	/** First and last of each range, one after the other. */
	List<Long> ends() {
		List<Long> ends = new ArrayList<>(ranges.size() * 2);
		ranges.forEach((from, to) -> {
			ends.add(from);
			ends.add(to);
		});
		return ends;
	}

	void add(long from, long to) {
		if (to < from) {
			return;
		}
		remove(from, to);
		size += to - from + 1;
		Map.Entry<Long, Long> before = ranges.floorEntry(from);
		if (before != null && before.getValue() == from - 1) {
			from = before.getKey();
		}
		Long after = ranges.remove(to + 1);
		ranges.put(from, after == null ? to : after);
	}

	void remove(long from, long to) {
		Map.Entry<Long, Long> before = ranges.lowerEntry(from);
		if (before != null && before.getValue() >= from) {
			long end = before.getValue();
			ranges.put(before.getKey(), from - 1);
			size -= Math.min(end, to) - from + 1;
			if (end > to) {
				ranges.put(to + 1, end);
				return;
			}
		}
		for (Map.Entry<Long, Long> next = ranges.ceilingEntry(from); next != null && next.getKey() <= to; next = ranges.ceilingEntry(from)) {
			ranges.remove(next.getKey());
			size -= Math.min(next.getValue(), to) - next.getKey() + 1;
			if (next.getValue() > to) {
				ranges.put(to + 1, next.getValue());
				return;
			}
		}
	}

	boolean contains(long number) {
		Map.Entry<Long, Long> range = ranges.floorEntry(number);
		return range != null && range.getValue() >= number;
	}

	/** The end of the run that starts at this number, which must be in the set. */
	long runFrom(long number) {
		return ranges.floorEntry(number).getValue();
	}

	/** The lowest number from this one on, or -1. */
	long next(long number) {
		if (contains(number)) {
			return number;
		}
		Long after = ranges.higherKey(number);
		return after == null ? -1 : after;
	}

	boolean isEmpty() {
		return ranges.isEmpty();
	}

	long size() {
		return size;
	}
}
