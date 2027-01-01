package dev.maxful.scheduling;

import java.util.Queue;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

/** Processes indivisible jobs within a soft budget, guaranteeing progress even after an overrun. */
public final class BudgetedDrain {
	private BudgetedDrain() {}

	public static <T> int run(Queue<T> queue, Consumer<T> action, BooleanSupplier hasBudget) {
		int done = 0;
		T item;
		while ((done == 0 || hasBudget.getAsBoolean()) && (item = queue.poll()) != null) {
			action.accept(item);
			done++;
		}
		return done;
	}
}
