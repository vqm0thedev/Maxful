package dev.maxful.memory;

import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.LongAdder;

/** Thread-safe interner: equal values come back as one shared instance. Only use for values nobody mutates. */
public final class Dedup<T> {
	private final ConcurrentHashMap<T, T> pool = new ConcurrentHashMap<>();
	private final LongAdder requests = new LongAdder();

	public T intern(T value) {
		if (value == null) return null;
		requests.increment();
		T prev = pool.putIfAbsent(value, value);
		return prev == null ? value : prev;
	}

	public long requests() { return requests.sum(); }

	public int unique() { return pool.size(); }
}
