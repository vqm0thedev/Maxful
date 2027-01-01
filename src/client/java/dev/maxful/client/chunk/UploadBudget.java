package dev.maxful.client.chunk;

import dev.maxful.Maxful;
import dev.maxful.scheduling.BudgetedDrain;
import dev.maxful.client.mixin.gl.SectionRenderDispatcherAccessor;
import net.minecraft.client.renderer.chunk.SectionMesh;
import net.minecraft.client.renderer.chunk.SectionRenderDispatcher;

import java.util.Queue;

/**
 * Spreads chunk-mesh uploads over frames. Vanilla uploads every finished mesh in the same frame, so a burst of
 * chunks arriving (flying, teleporting, joining) turns into one long GPU stall. Here each frame uploads at least
 * one mesh and keeps going only while under the time and byte budgets (cheap arena uploads would otherwise pile
 * GPU copy work into one frame); the rest wait for the next frame, still in order.
 */
public final class UploadBudget {
	private UploadBudget() {}

	public static void run(SectionRenderDispatcher dispatcher) {
		SectionRenderDispatcherAccessor a = (SectionRenderDispatcherAccessor) dispatcher;
		ChunkArena.beginFrame();
		int budgetMicros = Maxful.config().uploadBudgetMicros;
		if (budgetMicros <= 0) {
			dispatcher.uploadAllPendingUploads();
			return;
		}
		Queue<Runnable> uploads = a.maxful$toUpload();
		long deadline = System.nanoTime() + budgetMicros * 1000L;
		long byteCap = Maxful.config().uploadBudgetKB * 1024L;
		// Close old meshes first so a sustained upload backlog cannot retain them indefinitely.
		Queue<SectionMesh> close = a.maxful$toClose();
		BudgetedDrain.run(close, SectionMesh::close, () -> System.nanoTime() < deadline);
		BudgetedDrain.run(uploads, Runnable::run, () -> System.nanoTime() < deadline
				&& (byteCap <= 0 || ChunkArena.frameBytes() < byteCap));
	}
}
