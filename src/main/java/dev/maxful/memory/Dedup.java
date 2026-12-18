package dev.maxful.memory;

import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.LongAdder;

/** Thread-safe interner: equal values come back as one shared instance. Only use for values nobody mutates. */
public final class Dedup<T> {
	private final ConcurrentHashMap<T, T> pool = new ConcurrentHashMap<>();
	private final int limit;
	private final LongAdder requests = new LongAdder();

	public Dedup() { this(Integer.MAX_VALUE); }

	public Dedup(int limit) {
		this.limit = limit;
	}

	public T intern(T value) {
		if (value == null) return null;
		// A soft cap lets concurrent model bakers proceed without a global lock.
		if (pool.size() >= limit) {
			T cached = pool.get(value);
			if (cached == null) return value;
			requests.increment();
			return cached;
		}
		requests.increment();
		T prev = pool.putIfAbsent(value, value);
		return prev == null ? value : prev;
	}

	public long requests() { return requests.sum(); }

	public int unique() { return pool.size(); }
}
