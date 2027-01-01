package dev.maxful.scheduling;

import org.junit.jupiter.api.Test;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.concurrent.atomic.AtomicInteger;
import static org.junit.jupiter.api.Assertions.*;

class BudgetedDrainTest {
	@Test void burstIsSpreadWithoutLosingOrReorderingJobs() {
		var queue = new ArrayDeque<Integer>();
		for (int i = 0; i < 1000; i++) queue.add(i);
		var completed = new ArrayList<Integer>();
		var clock = new AtomicInteger();
		assertEquals(3, BudgetedDrain.run(queue, job -> {
			completed.add(job);
			clock.addAndGet(400);
		}, () -> clock.get() < 1000));
		assertEquals(997, queue.size());
		while (!queue.isEmpty()) BudgetedDrain.run(queue, completed::add, () -> false);
		assertEquals(1000, completed.size());
		for (int i = 0; i < 1000; i++) assertEquals(i, completed.get(i));
	}

	@Test void expiredBudgetStillMakesProgressAndEmptyQueueIsSafe() {
		var queue = new ArrayDeque<Integer>();
		queue.add(1);
		queue.add(2);
		assertEquals(1, BudgetedDrain.run(queue, job -> {}, () -> false));
		assertEquals(1, BudgetedDrain.run(queue, job -> {}, () -> false));
		assertEquals(0, BudgetedDrain.run(queue, job -> fail(), () -> true));
	}
}
