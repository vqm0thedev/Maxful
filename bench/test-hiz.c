#define GL_GLEXT_PROTOTYPES
#include <EGL/egl.h>
#include <GL/glcorearb.h>
#include <stdio.h>
#include <stdlib.h>

static void check(int condition, const char *message) {
	if (condition) return;
	fprintf(stderr, "%s\n", message);
	exit(EXIT_FAILURE);
}

static GLuint compile(const char *path) {
	FILE *file = fopen(path, "rb");
	check(file != NULL, path);
	char source[8192];
	size_t size = fread(source, 1, sizeof(source) - 1, file);
	check(feof(file) && !ferror(file), "Could not read shader");
	fclose(file);
	source[size] = '\0';

	const GLchar *text = source;
	GLuint shader = glCreateShader(GL_COMPUTE_SHADER);
	glShaderSource(shader, 1, &text, NULL);
	glCompileShader(shader);
	GLint ok;
	glGetShaderiv(shader, GL_COMPILE_STATUS, &ok);
	if (!ok) glGetShaderInfoLog(shader, sizeof(source), NULL, source);
	check(ok, source);

	GLuint program = glCreateProgram();
	glAttachShader(program, shader);
	glLinkProgram(program);
	glDeleteShader(shader);
	glGetProgramiv(program, GL_LINK_STATUS, &ok);
	if (!ok) glGetProgramInfoLog(program, sizeof(source), NULL, source);
	check(ok, source);
	return program;
}

static void sizes(GLuint program, int source, int target) {
	glUseProgram(program);
	glUniform2i(glGetUniformLocation(program, "srcSize"), source, source);
	glUniform2i(glGetUniformLocation(program, "dstSize"), target, target);
}

static void reduce(GLuint first, GLuint down, GLuint input, GLuint pyramid, int hole) {
	float depth[17 * 17];
	for (int i = 0; i < 17 * 17; i++) depth[i] = 0.25f;
	depth[hole * 17 + hole] = 1.0f;

	glBindTextureUnit(13, input);
	glTextureSubImage2D(input, 0, 0, 0, 17, 17, GL_RED, GL_FLOAT, depth);
	sizes(first, 17, 9);
	glBindImageTexture(0, pyramid, 0, GL_FALSE, 0, GL_WRITE_ONLY, GL_R32F);
	glDispatchCompute(2, 2, 1);

	const int mip[] = {9, 4, 2, 1};
	for (int i = 1; i < 4; ++i) {
		glMemoryBarrier(GL_SHADER_IMAGE_ACCESS_BARRIER_BIT);
		sizes(down, mip[i - 1], mip[i]);
		glBindImageTexture(0, pyramid, i - 1, GL_FALSE, 0, GL_READ_ONLY, GL_R32F);
		glBindImageTexture(1, pyramid, i, GL_FALSE, 0, GL_WRITE_ONLY, GL_R32F);
		glDispatchCompute(1, 1, 1);
	}
	glMemoryBarrier(GL_TEXTURE_UPDATE_BARRIER_BIT | GL_TEXTURE_FETCH_BARRIER_BIT);
}

int main(void) {
	EGLDisplay display = eglGetDisplay(EGL_DEFAULT_DISPLAY);
	check(eglInitialize(display, NULL, NULL), "Could not initialize EGL");
	check(eglBindAPI(EGL_OPENGL_API), "Could not bind OpenGL");
	const EGLint attrs[] = {EGL_SURFACE_TYPE, EGL_PBUFFER_BIT, EGL_RENDERABLE_TYPE, EGL_OPENGL_BIT, EGL_NONE};
	EGLConfig config;
	EGLint count;
	check(eglChooseConfig(display, attrs, &config, 1, &count) && count > 0, "No EGL pbuffer config");
	const EGLint dimensions[] = {EGL_WIDTH, 1, EGL_HEIGHT, 1, EGL_NONE};
	EGLSurface surface = eglCreatePbufferSurface(display, config, dimensions);
	const EGLint version[] = {EGL_CONTEXT_MAJOR_VERSION, 4, EGL_CONTEXT_MINOR_VERSION, 5, EGL_NONE};
	EGLContext context = eglCreateContext(display, config, EGL_NO_CONTEXT, version);
	check(eglMakeCurrent(display, surface, surface, context), "Could not start an OpenGL 4.5 context");

	const GLuint first = compile("src/client/resources/assets/maxful/shaders/hiz_first.comp");
	const GLuint down = compile("src/client/resources/assets/maxful/shaders/hiz_down.comp");
	const GLuint cull = compile("src/client/resources/assets/maxful/shaders/section_cull.comp");
	GLuint input, pyramid;
	glCreateTextures(GL_TEXTURE_2D, 1, &input);
	glTextureStorage2D(input, 1, GL_R32F, 17, 17);
	glTextureParameteri(input, GL_TEXTURE_MIN_FILTER, GL_NEAREST);
	glCreateTextures(GL_TEXTURE_2D, 1, &pyramid);
	glTextureStorage2D(pyramid, 4, GL_R32F, 9, 9);
	glTextureParameteri(pyramid, GL_TEXTURE_MIN_FILTER, GL_NEAREST_MIPMAP_NEAREST);

	reduce(first, down, input, pyramid, 16);
	float mip[16];
	glGetTextureImage(pyramid, 1, GL_RED, GL_FLOAT, sizeof(mip), mip);
	check(mip[15] == 1.0f, "Odd mip reduction lost the uncovered bottom-right pixel");

	reduce(first, down, input, pyramid, 12);
	// The first box covers source pixel (12, 12), but lies left of x=0.75 in normalized coordinates.
	const float boxes[16] = {0.456f, 0.42f, 0, 0, 0.486f, 0.72f, 0.1f, 0,
	                        -0.92f, -0.94f, 0, 0, -0.56f, -0.6f, 0.1f, 0};
	const float identity[16] = {1, 0, 0, 0, 0, 1, 0, 0, 0, 0, 1, 0, 0, 0, 0, 1};
	GLuint buffers[2], result[2];
	glCreateBuffers(2, buffers);
	glNamedBufferStorage(buffers[0], sizeof(boxes), boxes, 0);
	glNamedBufferStorage(buffers[1], sizeof(result), NULL, 0);
	glBindBufferBase(GL_SHADER_STORAGE_BUFFER, 5, buffers[0]);
	glBindBufferBase(GL_SHADER_STORAGE_BUFFER, 6, buffers[1]);
	glBindTextureUnit(13, pyramid);
	glUseProgram(cull);
	glUniformMatrix4fv(glGetUniformLocation(cull, "viewProj"), 1, GL_FALSE, identity);
	glUniform1ui(glGetUniformLocation(cull, "count"), 2);
	glUniform2i(glGetUniformLocation(cull, "depthSize"), 17, 17);
	glUniform1i(glGetUniformLocation(cull, "hizLevels"), 4);
	glDispatchCompute(1, 1, 1);
	glMemoryBarrier(GL_BUFFER_UPDATE_BARRIER_BIT);
	glGetNamedBufferSubData(buffers[1], 0, sizeof(result), result);
	check(glGetError() == GL_NO_ERROR, "Unexpected OpenGL error");
	check(result[0] == 1, "A visible box was culled near an odd mip boundary");
	check(result[1] == 0, "An occluded box was not culled");
	puts("Hi-Z shaders passed on an odd-sized framebuffer");

	eglMakeCurrent(display, EGL_NO_SURFACE, EGL_NO_SURFACE, EGL_NO_CONTEXT);
	eglDestroyContext(display, context);
	eglDestroySurface(display, surface);
	eglTerminate(display);
	return EXIT_SUCCESS;
}
