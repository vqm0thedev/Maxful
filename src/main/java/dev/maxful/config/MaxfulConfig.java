package dev.maxful.config;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.List;

/** All Maxful options. Public fields so Gson and the config screen can reach them directly. */
public final class MaxfulConfig {
	public float motionBlurStrength = 0.3f;
	public boolean customTitleScreen = true;
	public boolean styledMenus = true;
	public boolean menuMotion = true;
	public boolean floatingMenus = true;
	/** Skip telemetry work and background Realms notification checks. */
	public boolean debloat = true;
	public volatile boolean refuseServerCustomPackets = false;
	/** Reuse the terrain layer list and model-view matrix when building chunk draws. */
	public boolean fastChunkDrawSetup = true;
	/** Reserve entity-model vertex space per cube instead of per vertex. */
	public boolean bulkModelVertices = true;
	/** Skip rendering entities beyond {@link #entityCullDistance} or hidden behind blocks. */
	public boolean entityCulling = true;
	/** Skip rendering block entities beyond {@link #blockEntityCullDistance} or hidden behind blocks. */
	public boolean blockEntityCulling = true;
	/** Skip extracting vanilla chests that are wholly outside the current view. */
	public boolean chestFrustumCulling = true;
	/** Batch visibility math on a worker for large groups of particles. */
	public boolean particleBatchCulling = true;
	/** Ignore duplicate section render invalidations within a client light-update batch. */
	public boolean batchLightInvalidations = true;
	public int particleRenderDistance = 0;
	public int playerRenderDistance = 0;
	/** Skip compositing the full-screen outline texture on frames with no entity outline draws. */
	public boolean skipEmptyOutlineComposite = true;
	/** Avoid clearing the same world frame twice or clearing an already empty outline target. */
	public boolean skipRedundantFrameClears = true;
	/** Raycast-based occlusion test (needs entity/block-entity culling on). */
	public boolean occlusionCulling = true;
	public int entityCullDistance = 96;
	public int blockEntityCullDistance = 64;
	/** Bake static block entities (closed chests) into chunk meshes. */
	public boolean blockEntityBaking = true;
	/** Deduplicate identical model data after resource load. */
	public boolean memoryDedup = true;
	/** Upload static textures together while retaining atlas size, padding and mipmaps. */
	public boolean directAtlasUpload = true;
	/** Skip glGetError driver round-trips around chunk mesh uploads (less stutter while chunks load). */
	public boolean skipGlErrorChecks = true;
	/** Max time per frame spent uploading finished chunk meshes (µs). 0 = vanilla (upload everything at once). */
	public int uploadBudgetMicros = 1000;
	/** Max arena vertex data uploaded per frame (KB). 0 = no byte limit. */
	public int uploadBudgetKB = 2048;
	/** Chunk meshes share a few big GPU buffers instead of one buffer per section layer. */
	public boolean chunkArena = false; // experimental: no gain over per-section buffers yet (docs/bench-2026-11-29.md)
	/** 64 MB pages the chunk arena may use before falling back to per-section buffers. */
	public int chunkArenaMaxPages = 16;
	/** Hide chunk sections behind terrain using a GPU depth-pyramid test (OpenGL 4.5). */
	public boolean gpuOcclusionCulling = false;
	/** auto | cpu | secondary */
	public String computeBackend = "auto";

	public void applyProfile(String profile) {
		if (!"vanilla".equalsIgnoreCase(profile)) return;
		for (Field f : options()) {
			if (f.getType() == boolean.class) {
				try { f.setBoolean(this, false); } catch (IllegalAccessException e) { throw new IllegalStateException(e); }
			}
		}
		motionBlurStrength = 0;
		computeBackend = "cpu";
		uploadBudgetMicros = 0; // non-boolean features need their own "off" value
		uploadBudgetKB = 0;
		particleRenderDistance = 0;
		playerRenderDistance = 0;
	}

	/** Sets an option by field name from text. Returns false for unknown names or unparsable values. */
	public boolean set(String key, String value) {
		Field f = field(key);
		if (f == null) return false;
		try {
			if (f.getType() == boolean.class) {
				if (!value.equalsIgnoreCase("true") && !value.equalsIgnoreCase("false")) return false;
				f.setBoolean(this, Boolean.parseBoolean(value));
			} else if (f.getType() == float.class) {
				float amount = Float.parseFloat(value);
				if (!Float.isFinite(amount) || amount < 0 || amount > 1) return false;
				f.setFloat(this, amount);
			} else if (f.getType() == int.class) {
				f.setInt(this, Integer.parseInt(value));
			} else if (f.getType() == String.class) {
				f.set(this, value);
			} else {
				return false;
			}
			return true;
		} catch (NumberFormatException e) {
			return false;
		} catch (IllegalAccessException e) {
			throw new IllegalStateException(e);
		}
	}

	public String get(String key) {
		Field f = field(key);
		if (f == null) return null;
		try { return String.valueOf(f.get(this)); } catch (IllegalAccessException e) { throw new IllegalStateException(e); }
	}

	public static List<Field> options() {
		List<Field> out = new ArrayList<>();
		for (Field f : MaxfulConfig.class.getDeclaredFields()) {
			int m = f.getModifiers();
			if (Modifier.isPublic(m) && !Modifier.isStatic(m)) out.add(f);
		}
		return out;
	}

	private static Field field(String key) {
		for (Field f : options()) if (f.getName().equals(key)) return f;
		return null;
	}
}
