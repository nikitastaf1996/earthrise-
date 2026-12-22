package io.github.nikitastaf1996.earthrise

import android.content.res.AssetManager
import android.opengl.GLES30.*
import java.nio.ByteBuffer
import java.nio.ByteOrder

class GlException(message: String) : RuntimeException(message)

private const val HEADER = "#version 300 es\nprecision highp float;\nprecision highp int;\nprecision highp sampler2D;\n"
private val INCLUDE = Regex("""(?m)^#include (\S+)$""")

private fun source(assets: AssetManager, name: String): String =
    INCLUDE.replace(assets.open("shaders/$name").bufferedReader().use { it.readText() }) { source(assets, it.groupValues[1]) }

class Program(assets: AssetManager, vertex: String, fragment: String) {
    private val id = glCreateProgram()
    private val locations = HashMap<String, Int>()

    init {
        val shaders = listOf(GL_VERTEX_SHADER to vertex, GL_FRAGMENT_SHADER to fragment).map { (type, name) ->
            glCreateShader(type).also {
                glShaderSource(it, HEADER + source(assets, name))
                glCompileShader(it)
                glAttachShader(id, it)
            }
        }
        glLinkProgram(id)
        val status = IntArray(1)
        glGetProgramiv(id, GL_LINK_STATUS, status, 0)
        if (status[0] == 0) {
            throw GlException("$vertex + $fragment: " + shaders.joinToString(" ") { glGetShaderInfoLog(it) } + glGetProgramInfoLog(id))
        }
        shaders.forEach { glDeleteShader(it) }
    }

    fun use() = glUseProgram(id)
    private fun at(name: String) = locations.getOrPut(name) { glGetUniformLocation(id, name) }
    fun set(name: String, x: Float) = glUniform1f(at(name), x)
    fun set(name: String, x: Float, y: Float) = glUniform2f(at(name), x, y)
    fun set(name: String, v: FloatArray) =
        if (v.size == 16) glUniformMatrix4fv(at(name), 1, false, v, 0) else glUniform3f(at(name), v[0], v[1], v[2])

    fun texture(name: String, unit: Int, texture: Int) {
        glActiveTexture(GL_TEXTURE0 + unit)
        glBindTexture(GL_TEXTURE_2D, texture)
        glUniform1i(at(name), unit)
    }
}

fun floats(data: FloatArray): ByteBuffer =
    ByteBuffer.allocateDirect(data.size * 4).order(ByteOrder.nativeOrder()).apply { asFloatBuffer().put(data) }

private fun buffer(target: Int, data: ByteBuffer): Int {
    val id = IntArray(1)
    glGenBuffers(1, id, 0)
    glBindBuffer(target, id[0])
    glBufferData(target, data.capacity(), data, GL_STATIC_DRAW)
    return id[0]
}

private fun vertexArray(): Int = IntArray(1).also { glGenVertexArrays(1, it, 0); glBindVertexArray(it[0]) }[0]

/** A regular sheet of (nx × ny) cells spanning x0..x1 by 0..1; the vertex shaders bend it into shape. */
class Grid(nx: Int, ny: Int, x0: Float, x1: Float, y0: Float = 0f) {
    private val vao = vertexArray()
    private val count = nx * ny * 6

    init {
        val v = FloatArray((nx + 1) * (ny + 1) * 2)
        var k = 0
        for (j in 0..ny) for (i in 0..nx) {
            v[k++] = x0 + (x1 - x0) * i / nx
            v[k++] = y0 + (1 - y0) * j / ny
        }
        buffer(GL_ARRAY_BUFFER, floats(v))
        glEnableVertexAttribArray(0)
        glVertexAttribPointer(0, 2, GL_FLOAT, false, 0, 0)
        val bytes = ByteBuffer.allocateDirect(count * 4).order(ByteOrder.nativeOrder())
        val ix = bytes.asIntBuffer()
        for (j in 0 until ny) for (i in 0 until nx) {
            val a = j * (nx + 1) + i
            val b = a + nx + 1
            ix.put(a).put(b).put(a + 1).put(b).put(b + 1).put(a + 1)
        }
        buffer(GL_ELEMENT_ARRAY_BUFFER, bytes)
        glBindVertexArray(0)
    }

    fun draw() {
        glBindVertexArray(vao)
        glDrawElements(GL_TRIANGLES, count, GL_UNSIGNED_INT, 0)
    }
}

/** Loose vec4s: either drawn as points, or as one full quad per entry. */
class Vec4s(data: FloatArray, private val perInstance: Boolean) {
    private val vao = vertexArray()
    private val count = data.size / 4

    init {
        if (perInstance) {
            buffer(GL_ARRAY_BUFFER, floats(floatArrayOf(-1f, -1f, 1f, -1f, -1f, 1f, 1f, 1f)))
            glEnableVertexAttribArray(0)
            glVertexAttribPointer(0, 2, GL_FLOAT, false, 0, 0)
        }
        val slot = if (perInstance) 1 else 0
        buffer(GL_ARRAY_BUFFER, floats(data))
        glEnableVertexAttribArray(slot)
        glVertexAttribPointer(slot, 4, GL_FLOAT, false, 0, 0)
        if (perInstance) glVertexAttribDivisor(slot, 1)
        glBindVertexArray(0)
    }

    fun draw() {
        glBindVertexArray(vao)
        if (perInstance) glDrawArraysInstanced(GL_TRIANGLE_STRIP, 0, 4, count) else glDrawArrays(GL_POINTS, 0, count)
    }
}

fun newTexture(wrapS: Int, wrapT: Int, minFilter: Int): Int {
    val id = IntArray(1)
    glGenTextures(1, id, 0)
    glBindTexture(GL_TEXTURE_2D, id[0])
    glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_S, wrapS)
    glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_T, wrapT)
    glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, minFilter)
    glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, GL_LINEAR)
    return id[0]
}

/** Half-float colour target; with [samples] > 0 it renders multisampled and [resolve]s into [texture]. */
class Target(val width: Int, val height: Int, tile: Boolean = false, private val samples: Int = 0, depth: Boolean = false) {
    val texture = newTexture(
        if (tile) GL_REPEAT else GL_CLAMP_TO_EDGE, if (tile) GL_REPEAT else GL_CLAMP_TO_EDGE,
        if (tile) GL_LINEAR_MIPMAP_LINEAR else GL_LINEAR,
    )
    private val frames = IntArray(2)
    private val stores = IntArray(2)

    init {
        glTexImage2D(GL_TEXTURE_2D, 0, GL_RGBA16F, width, height, 0, GL_RGBA, GL_HALF_FLOAT, null)
        glGenFramebuffers(2, frames, 0)
        glBindFramebuffer(GL_FRAMEBUFFER, frames[0])
        glFramebufferTexture2D(GL_FRAMEBUFFER, GL_COLOR_ATTACHMENT0, GL_TEXTURE_2D, texture, 0)
        if (samples > 0) {
            check()
            glBindFramebuffer(GL_FRAMEBUFFER, frames[1])
        }
        if (samples > 0 || depth) glGenRenderbuffers(2, stores, 0)
        if (samples > 0) {
            glBindRenderbuffer(GL_RENDERBUFFER, stores[0])
            glRenderbufferStorageMultisample(GL_RENDERBUFFER, samples, GL_RGBA16F, width, height)
            glFramebufferRenderbuffer(GL_FRAMEBUFFER, GL_COLOR_ATTACHMENT0, GL_RENDERBUFFER, stores[0])
        }
        if (depth) {
            glBindRenderbuffer(GL_RENDERBUFFER, stores[1])
            glRenderbufferStorageMultisample(GL_RENDERBUFFER, samples, GL_DEPTH_COMPONENT24, width, height)
            glFramebufferRenderbuffer(GL_FRAMEBUFFER, GL_DEPTH_ATTACHMENT, GL_RENDERBUFFER, stores[1])
        }
        try { check() } catch (e: GlException) { delete(); throw e }
    }

    private fun check() {
        val status = glCheckFramebufferStatus(GL_FRAMEBUFFER)
        if (status != GL_FRAMEBUFFER_COMPLETE) throw GlException("framebuffer ${width}x$height x$samples: 0x${status.toString(16)}")
    }

    fun bind() {
        glBindFramebuffer(GL_FRAMEBUFFER, frames[if (samples > 0) 1 else 0])
        glViewport(0, 0, width, height)
    }

    fun resolve() {
        if (samples == 0) return
        glBindFramebuffer(GL_READ_FRAMEBUFFER, frames[1])
        glBindFramebuffer(GL_DRAW_FRAMEBUFFER, frames[0])
        glBlitFramebuffer(0, 0, width, height, 0, 0, width, height, GL_COLOR_BUFFER_BIT, GL_NEAREST)
        glInvalidateFramebuffer(GL_READ_FRAMEBUFFER, 2, intArrayOf(GL_COLOR_ATTACHMENT0, GL_DEPTH_ATTACHMENT), 0)
    }

    fun mipmaps() {
        glBindTexture(GL_TEXTURE_2D, texture)
        glGenerateMipmap(GL_TEXTURE_2D)
    }

    /** Drops the framebuffers of a finished bake, keeping its texture. */
    fun keepTexture(): Int { glDeleteFramebuffers(2, frames, 0); return texture }

    fun delete() {
        glDeleteFramebuffers(2, frames, 0)
        glDeleteRenderbuffers(2, stores, 0)
        glDeleteTextures(1, intArrayOf(texture), 0)
    }
}
