package dev.maxful.control;

import java.util.Arrays;
import java.util.List;
import java.util.Map;

/** Parses one line of the dev control protocol. */
public final class CommandParser {
	/** command → {min args, max args} */
	private static final Map<String, int[]> ARITY = Map.ofEntries(
			Map.entry("set", new int[]{2, 2}),
			Map.entry("get", new int[]{1, 1}),
			Map.entry("config", new int[]{0, 0}),
			Map.entry("profile", new int[]{1, 1}),
			Map.entry("tp", new int[]{3, 5}),
			Map.entry("rd", new int[]{1, 1}),
			Map.entry("screenshot", new int[]{0, 1}),
			Map.entry("stats", new int[]{0, 0}),
			Map.entry("bench", new int[]{1, 1}),
			Map.entry("gpu", new int[]{0, 0}),
			Map.entry("lid", new int[]{4, 4}),
			Map.entry("gui", new int[]{0, 0}),
			Map.entry("cmd", new int[]{1, 64}),
			Map.entry("quit", new int[]{0, 0}));

	private CommandParser() {}

	public static Command parse(String line) {
		String t = line == null ? "" : line.trim();
		if (t.isEmpty()) throw new IllegalArgumentException("empty command");
		String[] parts = t.split("\\s+");
		String name = parts[0].toLowerCase();
		int[] arity = ARITY.get(name);
		if (arity == null) throw new IllegalArgumentException("unknown command: " + name + " (known: " + String.join(", ", ARITY.keySet()) + ")");
		List<String> args = List.copyOf(Arrays.asList(parts).subList(1, parts.length));
		if (args.size() < arity[0] || args.size() > arity[1]) {
			throw new IllegalArgumentException(name + " takes " + arity[0] + (arity[0] == arity[1] ? "" : "-" + arity[1]) + " args");
		}
		return new Command(name, args);
	}
}
