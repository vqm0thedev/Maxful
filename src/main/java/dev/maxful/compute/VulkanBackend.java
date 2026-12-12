package dev.maxful.compute;

import dev.maxful.cull.OccupancyGrid;
import org.lwjgl.PointerBuffer;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.system.MemoryUtil;
import org.lwjgl.vulkan.*;

import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.IntBuffer;
import java.nio.LongBuffer;
import java.util.ArrayList;
import java.util.BitSet;
import java.util.List;
import java.util.Locale;

import static org.lwjgl.system.MemoryStack.stackPush;
import static org.lwjgl.vulkan.VK10.*;
import static org.lwjgl.vulkan.VK11.VK_API_VERSION_1_1;

/**
 * Vulkan compute on any physical device — typically the GPU that is <em>not</em> drawing the game
 * (e.g. the iGPU on a hybrid laptop). Host-visible buffers: on an iGPU that memory is system RAM, so
 * uploads are a memcpy. All calls are serialized; use from one worker thread.
 */
public final class VulkanBackend implements ComputeBackend {
	public enum Preference { ANY, SECONDARY, PRIMARY }

	public record DeviceInfo(String name, int type, int vendorId) {
		public String typeName() {
			return switch (type) {
				case VK_PHYSICAL_DEVICE_TYPE_INTEGRATED_GPU -> "integrated";
				case VK_PHYSICAL_DEVICE_TYPE_DISCRETE_GPU -> "discrete";
				case VK_PHYSICAL_DEVICE_TYPE_VIRTUAL_GPU -> "virtual";
				case VK_PHYSICAL_DEVICE_TYPE_CPU -> "cpu";
				default -> "other";
			};
		}
	}

	private static final int PUSH_SIZE = 40;
	private static final int LOCAL_SIZE = 64;

	private final VkInstance instance;
	private VkDevice device;
	private final VkQueue queue;
	private final DeviceInfo info;
	private final int hostMemType;
	private final long descSet;
	private long commandPool, descLayout, pipelineLayout, pipeline, descPool, fence;
	private final VkCommandBuffer cmd;
	private Buffer gridBuf, boxBuf, outBuf;
	private OccupancyGrid uploadedGrid;
	private long uploadedRevision;
	private boolean descriptorsDirty;
	private boolean closed;

	private record Buffer(long buffer, long memory, long size, long mapped) {}

	/** Lists Vulkan devices; empty if no Vulkan loader. Never throws. */
	public static List<DeviceInfo> listDevices() {
		List<DeviceInfo> out = new ArrayList<>();
		VkInstance inst = null;
		try {
			inst = createInstance();
			try (MemoryStack s = stackPush()) {
				for (VkPhysicalDevice pd : physicalDevices(inst, s)) out.add(describe(pd, s));
			}
		} catch (Throwable t) {
			// no loader / no driver
		} finally {
			if (inst != null) vkDestroyInstance(inst, null);
		}
		return out;
	}

	/**
	 * @param glVendor value of GL_VENDOR for the GPU that renders the game (null if unknown); SECONDARY picks a
	 *                 device from a different vendor, falling back to an integrated GPU.
	 * @return backend, or null if no suitable device (caller falls back to CPU)
	 */
	public static VulkanBackend tryCreate(Preference pref, String glVendor) {
		try {
			return new VulkanBackend(pref, glVendor);
		} catch (Throwable t) {
			java.io.StringWriter w = new java.io.StringWriter();
			t.printStackTrace(new java.io.PrintWriter(w));
			lastError = w.toString().lines().limit(6).reduce("", (a, b) -> a + " | " + b);
			return null;
		}
	}

	private static volatile String lastError = "";

	/** Why the last {@link #tryCreate} returned null. */
	public static String lastError() { return lastError; }

	private VulkanBackend(Preference pref, String glVendor) throws IOException {
		instance = createInstance();
		try (MemoryStack s = stackPush()) {
			VkPhysicalDevice chosen = null;
			DeviceInfo chosenInfo = null;
			int bestScore = Integer.MIN_VALUE;
			for (VkPhysicalDevice pd : physicalDevices(instance, s)) {
				DeviceInfo d = describe(pd, s);
				if (computeQueueFamily(pd, s) < 0) continue;
				int score = score(d, pref, glVendor);
				if (score > bestScore) { bestScore = score; chosen = pd; chosenInfo = d; }
			}
			if (chosen == null || bestScore < 0) {
				throw new IllegalStateException("no suitable Vulkan compute device");
			}
			info = chosenInfo;
			int family = computeQueueFamily(chosen, s);

			VkDeviceQueueCreateInfo.Buffer qci = VkDeviceQueueCreateInfo.calloc(1, s)
					.sType$Default().queueFamilyIndex(family).pQueuePriorities(s.floats(1f));
			VkDeviceCreateInfo dci = VkDeviceCreateInfo.calloc(s).sType$Default().pQueueCreateInfos(qci);
			PointerBuffer pp = s.mallocPointer(1);
			check(vkCreateDevice(chosen, dci, null, pp), "vkCreateDevice");
			device = new VkDevice(pp.get(0), chosen, dci);
			vkGetDeviceQueue(device, family, 0, pp);
			queue = new VkQueue(pp.get(0), device);
			hostMemType = hostVisibleMemoryType(chosen, s);

			LongBuffer lp = s.mallocLong(1);
			check(vkCreateCommandPool(device, VkCommandPoolCreateInfo.calloc(s).sType$Default()
					.flags(VK_COMMAND_POOL_CREATE_RESET_COMMAND_BUFFER_BIT).queueFamilyIndex(family), null, lp), "pool");
			commandPool = lp.get(0);

			VkDescriptorSetLayoutBinding.Buffer binds = VkDescriptorSetLayoutBinding.calloc(3, s);
			for (int i = 0; i < 3; i++) {
				binds.get(i).binding(i).descriptorType(VK_DESCRIPTOR_TYPE_STORAGE_BUFFER).descriptorCount(1)
						.stageFlags(VK_SHADER_STAGE_COMPUTE_BIT);
			}
			check(vkCreateDescriptorSetLayout(device, VkDescriptorSetLayoutCreateInfo.calloc(s).sType$Default()
					.pBindings(binds), null, lp), "descLayout");
			descLayout = lp.get(0);

			VkPushConstantRange.Buffer push = VkPushConstantRange.calloc(1, s)
					.stageFlags(VK_SHADER_STAGE_COMPUTE_BIT).offset(0).size(PUSH_SIZE);
			check(vkCreatePipelineLayout(device, VkPipelineLayoutCreateInfo.calloc(s).sType$Default()
					.pSetLayouts(s.longs(descLayout)).pPushConstantRanges(push), null, lp), "pipelineLayout");
			pipelineLayout = lp.get(0);

			ByteBuffer spv = loadShader();
			try {
				check(vkCreateShaderModule(device, VkShaderModuleCreateInfo.calloc(s).sType$Default().pCode(spv), null, lp), "shader");
			} finally {
				MemoryUtil.memFree(spv);
			}
			long module = lp.get(0);
			try {
				VkComputePipelineCreateInfo.Buffer pci = VkComputePipelineCreateInfo.calloc(1, s).sType$Default()
						.layout(pipelineLayout);
				pci.get(0).stage().sType$Default().stage(VK_SHADER_STAGE_COMPUTE_BIT).module(module).pName(s.UTF8("main"));
				check(vkCreateComputePipelines(device, VK_NULL_HANDLE, pci, null, lp), "pipeline");
				pipeline = lp.get(0);
			} finally {
				vkDestroyShaderModule(device, module, null);
			}

			VkDescriptorPoolSize.Buffer sizes = VkDescriptorPoolSize.calloc(1, s)
					.type(VK_DESCRIPTOR_TYPE_STORAGE_BUFFER).descriptorCount(3);
			check(vkCreateDescriptorPool(device, VkDescriptorPoolCreateInfo.calloc(s).sType$Default()
					.maxSets(1).pPoolSizes(sizes), null, lp), "descPool");
			descPool = lp.get(0);
			check(vkAllocateDescriptorSets(device, VkDescriptorSetAllocateInfo.calloc(s).sType$Default()
					.descriptorPool(descPool).pSetLayouts(s.longs(descLayout)), lp), "descSet");
			descSet = lp.get(0);

			check(vkAllocateCommandBuffers(device, VkCommandBufferAllocateInfo.calloc(s).sType$Default()
					.commandPool(commandPool).level(VK_COMMAND_BUFFER_LEVEL_PRIMARY).commandBufferCount(1), pp), "cmd");
			cmd = new VkCommandBuffer(pp.get(0), device);
			check(vkCreateFence(device, VkFenceCreateInfo.calloc(s).sType$Default(), null, lp), "fence");
			fence = lp.get(0);
		} catch (IOException | RuntimeException | Error failure) {
			close();
			throw failure;
		}
	}

	private static int score(DeviceInfo d, Preference pref, String glVendor) {
		if (d.type == VK_PHYSICAL_DEVICE_TYPE_CPU) return -1; // llvmpipe: CPU backend is better
		boolean sameAsGl = glVendor != null && vendorMatches(d.vendorId, glVendor);
		return switch (pref) {
			case ANY -> d.type == VK_PHYSICAL_DEVICE_TYPE_DISCRETE_GPU ? 2 : 1;
			case PRIMARY -> sameAsGl ? 10 : (glVendor == null && d.type == VK_PHYSICAL_DEVICE_TYPE_DISCRETE_GPU ? 5 : -1);
			case SECONDARY -> {
				if (glVendor != null) yield sameAsGl ? -1 : 10;
				// unknown GL GPU: assume the game is on the discrete one
				yield d.type == VK_PHYSICAL_DEVICE_TYPE_INTEGRATED_GPU ? 10 : -1;
			}
		};
	}

	static boolean vendorMatches(int vendorId, String glVendor) {
		List<String> words = java.util.Arrays.asList(glVendor.toLowerCase(Locale.ROOT).split("[^a-z0-9]+"));
		return switch (vendorId) {
			case 0x10DE -> words.contains("nvidia");
			// "ati" must be a whole word: "NVIDIA Corporation" contains "ati"
			case 0x1002 -> words.contains("amd") || words.contains("ati") || words.contains("radeon");
			case 0x8086 -> words.contains("intel");
			default -> false;
		};
	}

	public DeviceInfo device() { return info; }

	@Override
	public String name() { return "vulkan(" + info.name + ", " + info.typeName() + ")"; }

	@Override
	public synchronized BitSet cull(OccupancyGrid g, float[] cam, float[] boxes, int count) {
		if (closed) throw new IllegalStateException("closed");
		BitSet out = new BitSet(count);
		if (count == 0) return out;
		int[] words = g.words();
		Buffer previousGrid = gridBuf;
		gridBuf = ensure(gridBuf, words.length * 4L);
		boxBuf = ensure(boxBuf, count * 24L);
		outBuf = ensure(outBuf, count * 4L);
		if (previousGrid != gridBuf || uploadedGrid != g || uploadedRevision != g.revision()) {
			MemoryUtil.memIntBuffer(gridBuf.mapped, words.length).put(words);
			uploadedGrid = g;
			uploadedRevision = g.revision();
		}
		MemoryUtil.memFloatBuffer(boxBuf.mapped, count * 6).put(boxes, 0, count * 6);

		try (MemoryStack s = stackPush()) {
			if (descriptorsDirty) bindBuffers(s);

			ByteBuffer pc = s.malloc(PUSH_SIZE);
			pc.putFloat(0, cam[0]).putFloat(4, cam[1]).putFloat(8, cam[2]).putFloat(12, 0)
					.putInt(16, g.originX()).putInt(20, g.originY()).putInt(24, g.originZ()).putInt(28, 0)
					.putInt(32, g.size()).putInt(36, count);

			check(vkResetCommandBuffer(cmd, 0), "resetCommandBuffer");
			check(vkBeginCommandBuffer(cmd, VkCommandBufferBeginInfo.calloc(s).sType$Default()
					.flags(VK_COMMAND_BUFFER_USAGE_ONE_TIME_SUBMIT_BIT)), "begin");
			vkCmdBindPipeline(cmd, VK_PIPELINE_BIND_POINT_COMPUTE, pipeline);
			vkCmdBindDescriptorSets(cmd, VK_PIPELINE_BIND_POINT_COMPUTE, pipelineLayout, 0, s.longs(descSet), null);
			vkCmdPushConstants(cmd, pipelineLayout, VK_SHADER_STAGE_COMPUTE_BIT, 0, pc);
			vkCmdDispatch(cmd, (count + LOCAL_SIZE - 1) / LOCAL_SIZE, 1, 1);
			VkMemoryBarrier.Buffer barrier = VkMemoryBarrier.calloc(1, s).sType$Default()
					.srcAccessMask(VK_ACCESS_SHADER_WRITE_BIT).dstAccessMask(VK_ACCESS_HOST_READ_BIT);
			vkCmdPipelineBarrier(cmd, VK_PIPELINE_STAGE_COMPUTE_SHADER_BIT, VK_PIPELINE_STAGE_HOST_BIT, 0, barrier, null, null);
			check(vkEndCommandBuffer(cmd), "end");

			check(vkResetFences(device, fence), "resetFence");
			VkSubmitInfo submit = VkSubmitInfo.calloc(s).sType$Default().pCommandBuffers(s.pointers(cmd));
			check(vkQueueSubmit(queue, submit, fence), "submit");
			check(vkWaitForFences(device, fence, true, 2_000_000_000L), "wait");
		}
		IntBuffer res = MemoryUtil.memIntBuffer(outBuf.mapped, count);
		for (int i = 0; i < count; i++) if (res.get(i) != 0) out.set(i);
		return out;
	}

	private void bindBuffers(MemoryStack s) {
		VkDescriptorBufferInfo.Buffer infos = VkDescriptorBufferInfo.calloc(3, s);
		infos.get(0).buffer(gridBuf.buffer).range(VK_WHOLE_SIZE);
		infos.get(1).buffer(boxBuf.buffer).range(VK_WHOLE_SIZE);
		infos.get(2).buffer(outBuf.buffer).range(VK_WHOLE_SIZE);
		VkWriteDescriptorSet.Buffer writes = VkWriteDescriptorSet.calloc(3, s);
		for (int i = 0; i < 3; i++) {
			writes.get(i).sType$Default().dstSet(descSet).dstBinding(i).descriptorCount(1)
					.descriptorType(VK_DESCRIPTOR_TYPE_STORAGE_BUFFER).pBufferInfo(VkDescriptorBufferInfo.create(infos.address(i), 1));
		}
		vkUpdateDescriptorSets(device, writes, null);
		descriptorsDirty = false;
	}

	private Buffer ensure(Buffer b, long size) {
		if (b != null && b.size >= size) return b;
		long alloc = Math.max(size, 4096);
		if (b != null) alloc = Math.max(alloc, b.size * 2);
		try (MemoryStack s = stackPush()) {
			LongBuffer lp = s.mallocLong(1);
			check(vkCreateBuffer(device, VkBufferCreateInfo.calloc(s).sType$Default().size(alloc)
					.usage(VK_BUFFER_USAGE_STORAGE_BUFFER_BIT).sharingMode(VK_SHARING_MODE_EXCLUSIVE), null, lp), "buffer");
			long buffer = lp.get(0);
			long mem = VK_NULL_HANDLE;
			try {
				VkMemoryRequirements req = VkMemoryRequirements.malloc(s);
				vkGetBufferMemoryRequirements(device, buffer, req);
				if ((req.memoryTypeBits() & (1 << hostMemType)) == 0) throw new IllegalStateException("memory type unusable");
				check(vkAllocateMemory(device, VkMemoryAllocateInfo.calloc(s).sType$Default()
						.allocationSize(req.size()).memoryTypeIndex(hostMemType), null, lp), "alloc");
				mem = lp.get(0);
				check(vkBindBufferMemory(device, buffer, mem, 0), "bind");
				PointerBuffer mp = s.mallocPointer(1);
				check(vkMapMemory(device, mem, 0, VK_WHOLE_SIZE, 0, mp), "map");
				if (b != null) free(b);
				descriptorsDirty = true;
				return new Buffer(buffer, mem, alloc, mp.get(0));
			} catch (RuntimeException | Error failure) {
				vkDestroyBuffer(device, buffer, null);
				if (mem != VK_NULL_HANDLE) vkFreeMemory(device, mem, null);
				throw failure;
			}
		}
	}

	private void free(Buffer b) {
		vkUnmapMemory(device, b.memory);
		vkDestroyBuffer(device, b.buffer, null);
		vkFreeMemory(device, b.memory, null);
	}

	@Override
	public synchronized void close() {
		if (closed) return;
		closed = true;
		if (device != null) {
			if (fence != VK_NULL_HANDLE) vkDeviceWaitIdle(device);
			for (Buffer b : new Buffer[]{gridBuf, boxBuf, outBuf}) if (b != null) free(b);
			if (fence != VK_NULL_HANDLE) vkDestroyFence(device, fence, null);
			if (descPool != VK_NULL_HANDLE) vkDestroyDescriptorPool(device, descPool, null);
			if (pipeline != VK_NULL_HANDLE) vkDestroyPipeline(device, pipeline, null);
			if (pipelineLayout != VK_NULL_HANDLE) vkDestroyPipelineLayout(device, pipelineLayout, null);
			if (descLayout != VK_NULL_HANDLE) vkDestroyDescriptorSetLayout(device, descLayout, null);
			if (commandPool != VK_NULL_HANDLE) vkDestroyCommandPool(device, commandPool, null);
			vkDestroyDevice(device, null);
		}
		vkDestroyInstance(instance, null);
	}

	// ---- setup helpers ----

	private static VkInstance createInstance() {
		try (MemoryStack s = stackPush()) {
			VkApplicationInfo app = VkApplicationInfo.calloc(s).sType$Default()
					.pApplicationName(s.UTF8("Maxful")).pEngineName(s.UTF8("Maxful")).apiVersion(VK_API_VERSION_1_1);
			PointerBuffer pp = s.mallocPointer(1);
			check(vkCreateInstance(VkInstanceCreateInfo.calloc(s).sType$Default().pApplicationInfo(app), null, pp), "vkCreateInstance");
			return new VkInstance(pp.get(0), VkInstanceCreateInfo.calloc(s).sType$Default().pApplicationInfo(app));
		}
	}

	private static List<VkPhysicalDevice> physicalDevices(VkInstance inst, MemoryStack s) {
		IntBuffer n = s.mallocInt(1);
		check(vkEnumeratePhysicalDevices(inst, n, null), "enumerate");
		PointerBuffer pp = s.mallocPointer(n.get(0));
		check(vkEnumeratePhysicalDevices(inst, n, pp), "enumerate");
		List<VkPhysicalDevice> out = new ArrayList<>();
		for (int i = 0; i < n.get(0); i++) out.add(new VkPhysicalDevice(pp.get(i), inst));
		return out;
	}

	private static DeviceInfo describe(VkPhysicalDevice pd, MemoryStack s) {
		VkPhysicalDeviceProperties p = VkPhysicalDeviceProperties.malloc(s);
		vkGetPhysicalDeviceProperties(pd, p);
		return new DeviceInfo(p.deviceNameString(), p.deviceType(), p.vendorID());
	}

	private static int computeQueueFamily(VkPhysicalDevice pd, MemoryStack s) {
		IntBuffer n = s.mallocInt(1);
		vkGetPhysicalDeviceQueueFamilyProperties(pd, n, null);
		VkQueueFamilyProperties.Buffer q = VkQueueFamilyProperties.malloc(n.get(0), s);
		vkGetPhysicalDeviceQueueFamilyProperties(pd, n, q);
		int fallback = -1;
		for (int i = 0; i < q.capacity(); i++) {
			int f = q.get(i).queueFlags();
			if ((f & VK_QUEUE_COMPUTE_BIT) == 0) continue;
			if ((f & VK_QUEUE_GRAPHICS_BIT) == 0) return i; // dedicated async compute queue
			if (fallback < 0) fallback = i;
		}
		return fallback;
	}

	private static int hostVisibleMemoryType(VkPhysicalDevice pd, MemoryStack s) {
		VkPhysicalDeviceMemoryProperties mp = VkPhysicalDeviceMemoryProperties.malloc(s);
		vkGetPhysicalDeviceMemoryProperties(pd, mp);
		int want = VK_MEMORY_PROPERTY_HOST_VISIBLE_BIT | VK_MEMORY_PROPERTY_HOST_COHERENT_BIT;
		int best = -1;
		for (int i = 0; i < mp.memoryTypeCount(); i++) {
			int f = mp.memoryTypes(i).propertyFlags();
			if ((f & want) != want) continue;
			if ((f & VK_MEMORY_PROPERTY_DEVICE_LOCAL_BIT) != 0) return i; // iGPU / ReBAR: best of both
			if (best < 0) best = i;
		}
		if (best < 0) throw new IllegalStateException("no host-visible memory");
		return best;
	}

	private static ByteBuffer loadShader() throws IOException {
		try (InputStream in = VulkanBackend.class.getResourceAsStream("/assets/maxful/shaders/cull.spv")) {
			if (in == null) throw new IOException("cull.spv missing");
			byte[] bytes = in.readAllBytes();
			ByteBuffer b = MemoryUtil.memAlloc(bytes.length);
			b.put(bytes).flip();
			return b;
		}
	}

	private static void check(int result, String what) {
		if (result != VK_SUCCESS) throw new IllegalStateException(what + " failed: " + result);
	}
}
