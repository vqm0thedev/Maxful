package dev.maxful.arena;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * First-fit allocator over fixed-size pages, in vertex units (so every offset is a valid base vertex).
 * Free space per page is a map offset → length; neighbours are merged on free. Not thread safe: render thread only.
 */
public final class VertexArena {
	public record Allocation(int page, int offset, int count) {}

	private final int pageVertices;
	private final int maxPages;
	private final List<TreeMap<Integer, Integer>> free = new ArrayList<>();
	private final List<java.util.Set<Allocation>> live = new ArrayList<>();
	private long used;

	public VertexArena(int pageVertices, int maxPages) {
		if (pageVertices <= 0 || maxPages <= 0) throw new IllegalArgumentException();
		this.pageVertices = pageVertices;
		this.maxPages = maxPages;
	}

	/** @return the allocation, or null if it is larger than a page or every page (up to the limit) is too full */
	public Allocation allocate(int vertices) {
		if (vertices <= 0) throw new IllegalArgumentException("vertices must be > 0");
		if (vertices > pageVertices) return null;
		for (int p = 0; p < free.size(); p++) {
			Allocation a = takeFrom(p, vertices);
			if (a != null) return a;
		}
		if (free.size() >= maxPages) return null;
		TreeMap<Integer, Integer> page = new TreeMap<>();
		page.put(0, pageVertices);
		free.add(page);
		live.add(new java.util.HashSet<>());
		return takeFrom(free.size() - 1, vertices);
	}

	private Allocation takeFrom(int p, int vertices) {
		TreeMap<Integer, Integer> page = free.get(p);
		for (Map.Entry<Integer, Integer> e : page.entrySet()) {
			if (e.getValue() < vertices) continue;
			int off = e.getKey(), len = e.getValue();
			page.remove(off);
			if (len > vertices) page.put(off + vertices, len - vertices);
			Allocation a = new Allocation(p, off, vertices);
			live.get(p).add(a);
			used += vertices;
			return a;
		}
		return null;
	}

	public void free(Allocation a) {
		if (a.page() >= live.size() || !live.get(a.page()).remove(a)) throw new IllegalStateException("not allocated: " + a);
		used -= a.count();
		TreeMap<Integer, Integer> page = free.get(a.page());
		int off = a.offset(), len = a.count();
		Map.Entry<Integer, Integer> before = page.floorEntry(off);
		if (before != null && before.getKey() + before.getValue() == off) {
			off = before.getKey();
			len += before.getValue();
			page.remove(before.getKey());
		}
		Integer afterLen = page.get(a.offset() + a.count());
		if (afterLen != null) {
			page.remove(a.offset() + a.count());
			len += afterLen;
		}
		page.put(off, len);
	}

	public int pages() { return free.size(); }

	public long usedVertices() { return used; }

	public int pageVertices() { return pageVertices; }
}
