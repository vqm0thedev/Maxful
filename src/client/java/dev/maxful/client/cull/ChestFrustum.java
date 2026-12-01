package dev.maxful.client.cull;

import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;
import org.joml.FrustumIntersection;
import org.joml.Matrix4f;

/** Frustum for the current world extraction pass, using the projection that draws block entities. */
public final class ChestFrustum {
	private static final Matrix4f CLIP = new Matrix4f();
	private static final FrustumIntersection PLANES = new FrustumIntersection();
	private static Vec3 camera;
	private static int hidden;
	private static int lastHidden;

	private ChestFrustum() {}

	public static void begin(Matrix4f view, Matrix4f projection, Vec3 cameraPosition) {
		PLANES.set(projection.mul(view, CLIP), false);
		camera = cameraPosition;
		hidden = 0;
	}

	public static void end() {
		camera = null;
		lastHidden = hidden;
	}

	public static boolean outside(BlockPos pos) {
		if (camera == null) return false;
		float x = (float) (pos.getX() - camera.x);
		float y = (float) (pos.getY() - camera.y);
		float z = (float) (pos.getZ() - camera.z);
		// Include either half of a double chest, the open lid and block breaking overlays.
		if (PLANES.testAab(x - 1, y - 0.5f, z - 1, x + 2, y + 2, z + 2)) return false;
		hidden++;
		return true;
	}

	public static int lastHidden() { return lastHidden; }
}
