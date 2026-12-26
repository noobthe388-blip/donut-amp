package dev.donutamp.core;

import java.util.ArrayDeque;
import java.util.LinkedHashSet;
import java.util.Set;

/** Thread-safe, bounded, first-in first-out. Remembers recent ids so a retried webhook is not shown twice. */
public final class AlertQueue {
	public enum Result { ACCEPTED, DUPLICATE, FULL }

	public static final int CAPACITY = 200;
	private static final int REMEMBERED_IDS = 2000;

	private final ArrayDeque<Donation> queue = new ArrayDeque<>();
	private final Set<String> seen = new LinkedHashSet<>();

	public synchronized Result offer(Donation d) {
		String key = d.id() == null ? null : (d.test() ? "test:" : "real:") + d.id();
		if (key != null && seen.contains(key)) return Result.DUPLICATE;
		if (queue.size() >= CAPACITY) return Result.FULL;
		if (key != null) {
			seen.add(key);
			if (seen.size() > REMEMBERED_IDS) seen.remove(seen.iterator().next());
		}
		queue.addLast(d);
		return Result.ACCEPTED;
	}

	public synchronized Donation poll() { return queue.pollFirst(); }

	public synchronized int size() { return queue.size(); }

	public synchronized void clear() { queue.clear(); }
}
