package app.ressoa.visual.gl

import java.nio.ByteBuffer
import java.nio.FloatBuffer

/**
 * O pedaço do OpenGL ES 3.1 que os efeitos usam. No celular quem responde é o `GLES31`; no computador, o LWJGL. Assim o
 * mesmo efeito roda nos dois, e os quadros podem ser revisados sem emulador.
 */
@Suppress("ktlint:standard:function-naming")
interface Gl {
    fun createShader(type: Int): Int
    fun shaderSource(shader: Int, source: String)
    fun compileShader(shader: Int)
    fun shaderCompiled(shader: Int): Boolean
    fun shaderLog(shader: Int): String
    fun deleteShader(shader: Int)
    fun createProgram(): Int
    fun attachShader(program: Int, shader: Int)
    fun linkProgram(program: Int)
    fun programLinked(program: Int): Boolean
    fun programLog(program: Int): String
    fun useProgram(program: Int)
    fun deleteProgram(program: Int)
    fun uniformLocation(program: Int, name: String): Int
    fun uniform1i(location: Int, v: Int)
    fun uniform1f(location: Int, v: Float)
    fun uniform2f(location: Int, a: Float, b: Float)
    fun uniform3f(location: Int, a: Float, b: Float, c: Float)
    fun uniform4f(location: Int, a: Float, b: Float, c: Float, d: Float)
    fun uniform1fv(location: Int, count: Int, v: FloatArray)
    fun uniform2fv(location: Int, count: Int, v: FloatArray)
    fun uniform3fv(location: Int, count: Int, v: FloatArray)
    fun uniform4fv(location: Int, count: Int, v: FloatArray)
    fun uniformMatrix4fv(location: Int, count: Int, transpose: Boolean, v: FloatArray)

    fun genBuffer(): Int
    fun deleteBuffer(id: Int)
    fun bindBuffer(target: Int, id: Int)
    fun bindBufferBase(target: Int, index: Int, id: Int)
    fun bufferData(target: Int, data: FloatBuffer, usage: Int)
    fun bufferData(target: Int, bytes: Int, usage: Int)
    fun bufferSubData(target: Int, offsetBytes: Int, data: FloatBuffer)
    fun genVertexArray(): Int
    fun deleteVertexArray(id: Int)
    fun bindVertexArray(id: Int)
    fun enableVertexAttribArray(index: Int)
    fun vertexAttribPointer(index: Int, size: Int, type: Int, normalized: Boolean, stride: Int, offset: Int)
    fun vertexAttribDivisor(index: Int, divisor: Int)

    fun genTexture(): Int
    fun deleteTexture(id: Int)
    fun activeTexture(unit: Int)
    fun bindTexture(target: Int, id: Int)
    fun texStorage2D(target: Int, levels: Int, format: Int, width: Int, height: Int)
    fun texSubImage2D(target: Int, level: Int, x: Int, y: Int, w: Int, h: Int, format: Int, type: Int, data: ByteBuffer)
    fun texSubImage2D(target: Int, level: Int, x: Int, y: Int, w: Int, h: Int, format: Int, type: Int, data: FloatBuffer)
    fun texParameteri(target: Int, name: Int, value: Int)
    fun generateMipmap(target: Int)
    fun bindImageTexture(unit: Int, texture: Int, level: Int, layered: Boolean, layer: Int, access: Int, format: Int)

    fun genFramebuffer(): Int
    fun deleteFramebuffer(id: Int)
    fun bindFramebuffer(target: Int, id: Int)
    fun framebufferTexture2D(target: Int, attachment: Int, texTarget: Int, texture: Int, level: Int)
    fun genRenderbuffer(): Int
    fun deleteRenderbuffer(id: Int)
    fun bindRenderbuffer(target: Int, id: Int)
    fun renderbufferStorage(target: Int, format: Int, width: Int, height: Int)
    fun renderbufferStorageMultisample(target: Int, samples: Int, format: Int, width: Int, height: Int)
    fun framebufferRenderbuffer(target: Int, attachment: Int, rbTarget: Int, id: Int)
    fun framebufferComplete(target: Int): Boolean
    fun blitFramebuffer(sx0: Int, sy0: Int, sx1: Int, sy1: Int, dx0: Int, dy0: Int, dx1: Int, dy1: Int, mask: Int, filter: Int)
    fun invalidateFramebuffer(target: Int, attachment: Int)
    fun drawBuffers(attachments: IntArray)

    fun viewport(x: Int, y: Int, w: Int, h: Int)
    fun clearColor(r: Float, g: Float, b: Float, a: Float)
    fun clear(mask: Int)
    fun enable(cap: Int)
    fun disable(cap: Int)
    fun blendFunc(src: Int, dst: Int)
    fun blendFuncSeparate(srcRgb: Int, dstRgb: Int, srcA: Int, dstA: Int)
    fun blendEquation(mode: Int)
    fun depthFunc(func: Int)
    fun depthMask(on: Boolean)
    fun cullFace(mode: Int)
    fun colorMask(r: Boolean, g: Boolean, b: Boolean, a: Boolean)

    /**
     * Desenha do vértice 0 em diante, e não há como pedir outro começo. O tradutor do emulador atende o `first` do OpenGL mudando o
     * endereço da leitura, e esquece de voltar: o desenho seguinte lê do lugar errado. Um pedaço da memória se desenha com [readGrains].
     */
    fun drawArrays(mode: Int, count: Int)
    fun drawElements(mode: Int, count: Int, type: Int, offset: Int)
    fun drawArraysInstanced(mode: Int, count: Int, instances: Int)
    fun drawElementsInstanced(mode: Int, count: Int, type: Int, offset: Int, instances: Int)
    fun bufferDataInt(target: Int, data: java.nio.IntBuffer, usage: Int)
    fun dispatchCompute(x: Int, y: Int, z: Int)
    fun memoryBarrier(bits: Int)
    fun readPixels(x: Int, y: Int, w: Int, h: Int, format: Int, type: Int, out: ByteBuffer)
    fun getError(): Int
    fun getString(name: Int): String
    fun getInteger(name: Int): Int

    companion object {
        const val FALSE = 0
        const val TRUE = 1
        const val POINTS = 0x0000
        const val LINES = 0x0001
        const val LINE_STRIP = 0x0003
        const val TRIANGLES = 0x0004
        const val TRIANGLE_STRIP = 0x0005
        const val TRIANGLE_FAN = 0x0006
        const val ZERO = 0
        const val ONE = 1
        const val SRC_ALPHA = 0x0302
        const val ONE_MINUS_SRC_ALPHA = 0x0303
        const val ONE_MINUS_SRC_COLOR = 0x0301
        const val DST_COLOR = 0x0306
        const val FUNC_ADD = 0x8006
        const val MAX = 0x8008
        const val LESS = 0x0201
        const val LEQUAL = 0x0203
        const val BACK = 0x0405
        const val DEPTH_TEST = 0x0B71
        const val BLEND = 0x0BE2
        const val CULL_FACE = 0x0B44
        const val BYTE = 0x1400
        const val UNSIGNED_BYTE = 0x1401
        const val UNSIGNED_SHORT = 0x1403
        const val INT = 0x1404
        const val UNSIGNED_INT = 0x1405
        const val FLOAT = 0x1406
        const val HALF_FLOAT = 0x140B
        const val RED = 0x1903
        const val RG = 0x8227
        const val RGBA = 0x1908
        const val R8 = 0x8229
        const val R16F = 0x822D
        const val R32F = 0x822E
        const val RG16F = 0x822F
        const val RGBA8 = 0x8058
        const val SRGB8_ALPHA8 = 0x8C43
        const val RGBA16F = 0x881A
        const val RGBA32F = 0x8814
        const val DEPTH_COMPONENT24 = 0x81A6
        const val TEXTURE_2D = 0x0DE1
        const val TEXTURE0 = 0x84C0
        const val TEXTURE_MAG_FILTER = 0x2800
        const val TEXTURE_MIN_FILTER = 0x2801
        const val TEXTURE_WRAP_S = 0x2802
        const val TEXTURE_WRAP_T = 0x2803
        const val NEAREST = 0x2600
        const val LINEAR = 0x2601
        const val LINEAR_MIPMAP_LINEAR = 0x2703
        const val REPEAT = 0x2901
        const val CLAMP_TO_EDGE = 0x812F
        const val MIRRORED_REPEAT = 0x8370
        const val ARRAY_BUFFER = 0x8892
        const val ELEMENT_ARRAY_BUFFER = 0x8893
        const val UNIFORM_BUFFER = 0x8A11
        const val SHADER_STORAGE_BUFFER = 0x90D2
        const val STREAM_DRAW = 0x88E0
        const val STATIC_DRAW = 0x88E4
        const val DYNAMIC_DRAW = 0x88E8
        const val DYNAMIC_COPY = 0x88EA
        const val FRAGMENT_SHADER = 0x8B30
        const val VERTEX_SHADER = 0x8B31
        const val COMPUTE_SHADER = 0x91B9
        const val FRAMEBUFFER = 0x8D40
        const val READ_FRAMEBUFFER = 0x8CA8
        const val DRAW_FRAMEBUFFER = 0x8CA9
        const val RENDERBUFFER = 0x8D41
        const val COLOR_ATTACHMENT0 = 0x8CE0
        const val DEPTH_ATTACHMENT = 0x8D00
        const val COLOR_BUFFER_BIT = 0x4000
        const val DEPTH_BUFFER_BIT = 0x0100
        const val READ_ONLY = 0x88B8
        const val WRITE_ONLY = 0x88B9
        const val READ_WRITE = 0x88BA
        const val VERTEX_ATTRIB_ARRAY_BARRIER_BIT = 0x0001
        const val TEXTURE_FETCH_BARRIER_BIT = 0x0008
        const val SHADER_IMAGE_ACCESS_BARRIER_BIT = 0x0020
        const val SHADER_STORAGE_BARRIER_BIT = 0x2000
        const val NO_ERROR = 0
        const val VENDOR = 0x1F00
        const val RENDERER = 0x1F01
        const val VERSION = 0x1F02
    }
}
