package app.ressoa.visual.android

import android.opengl.GLES31
import app.ressoa.visual.gl.Gl
import java.nio.ByteBuffer
import java.nio.FloatBuffer
import java.nio.IntBuffer

/** O OpenGL ES do celular por trás da mesma interface que o laboratório usa no computador. */
internal class AndroidGl : Gl {
    private val one = IntArray(1)

    private inline fun generate(call: (Int, IntArray, Int) -> Unit): Int {
        call(1, one, 0)
        return one[0]
    }

    private inline fun delete(id: Int, call: (Int, IntArray, Int) -> Unit) {
        one[0] = id
        call(1, one, 0)
    }

    override fun createShader(type: Int) = GLES31.glCreateShader(type)
    override fun shaderSource(shader: Int, source: String) = GLES31.glShaderSource(shader, source)
    override fun compileShader(shader: Int) = GLES31.glCompileShader(shader)
    override fun shaderCompiled(shader: Int): Boolean {
        GLES31.glGetShaderiv(shader, GLES31.GL_COMPILE_STATUS, one, 0)
        return one[0] == GLES31.GL_TRUE
    }

    override fun shaderLog(shader: Int): String = GLES31.glGetShaderInfoLog(shader).orEmpty()
    override fun deleteShader(shader: Int) = GLES31.glDeleteShader(shader)
    override fun createProgram() = GLES31.glCreateProgram()
    override fun attachShader(program: Int, shader: Int) = GLES31.glAttachShader(program, shader)
    override fun linkProgram(program: Int) = GLES31.glLinkProgram(program)
    override fun programLinked(program: Int): Boolean {
        GLES31.glGetProgramiv(program, GLES31.GL_LINK_STATUS, one, 0)
        return one[0] == GLES31.GL_TRUE
    }

    override fun programLog(program: Int): String = GLES31.glGetProgramInfoLog(program).orEmpty()
    override fun useProgram(program: Int) = GLES31.glUseProgram(program)
    override fun deleteProgram(program: Int) = GLES31.glDeleteProgram(program)
    override fun uniformLocation(program: Int, name: String) = GLES31.glGetUniformLocation(program, name)
    override fun uniform1i(location: Int, v: Int) = GLES31.glUniform1i(location, v)
    override fun uniform1f(location: Int, v: Float) = GLES31.glUniform1f(location, v)
    override fun uniform2f(location: Int, a: Float, b: Float) = GLES31.glUniform2f(location, a, b)
    override fun uniform3f(location: Int, a: Float, b: Float, c: Float) = GLES31.glUniform3f(location, a, b, c)
    override fun uniform4f(location: Int, a: Float, b: Float, c: Float, d: Float) = GLES31.glUniform4f(location, a, b, c, d)
    override fun uniform1fv(location: Int, count: Int, v: FloatArray) = GLES31.glUniform1fv(location, count, v, 0)
    override fun uniform2fv(location: Int, count: Int, v: FloatArray) = GLES31.glUniform2fv(location, count, v, 0)
    override fun uniform3fv(location: Int, count: Int, v: FloatArray) = GLES31.glUniform3fv(location, count, v, 0)
    override fun uniform4fv(location: Int, count: Int, v: FloatArray) = GLES31.glUniform4fv(location, count, v, 0)
    override fun uniformMatrix4fv(location: Int, count: Int, transpose: Boolean, v: FloatArray) =
        GLES31.glUniformMatrix4fv(location, count, transpose, v, 0)

    override fun genBuffer() = generate(GLES31::glGenBuffers)
    override fun deleteBuffer(id: Int) = delete(id, GLES31::glDeleteBuffers)
    override fun bindBuffer(target: Int, id: Int) = GLES31.glBindBuffer(target, id)
    override fun bindBufferBase(target: Int, index: Int, id: Int) = GLES31.glBindBufferBase(target, index, id)
    override fun bufferData(target: Int, data: FloatBuffer, usage: Int) = GLES31.glBufferData(target, data.remaining() * 4, data, usage)
    override fun bufferData(target: Int, bytes: Int, usage: Int) = GLES31.glBufferData(target, bytes, null, usage)
    override fun bufferDataInt(target: Int, data: IntBuffer, usage: Int) = GLES31.glBufferData(target, data.remaining() * 4, data, usage)
    override fun bufferSubData(target: Int, offsetBytes: Int, data: FloatBuffer) =
        GLES31.glBufferSubData(target, offsetBytes, data.remaining() * 4, data)

    override fun genVertexArray() = generate(GLES31::glGenVertexArrays)
    override fun deleteVertexArray(id: Int) = delete(id, GLES31::glDeleteVertexArrays)
    override fun bindVertexArray(id: Int) = GLES31.glBindVertexArray(id)
    override fun enableVertexAttribArray(index: Int) = GLES31.glEnableVertexAttribArray(index)
    override fun vertexAttribPointer(index: Int, size: Int, type: Int, normalized: Boolean, stride: Int, offset: Int) =
        GLES31.glVertexAttribPointer(index, size, type, normalized, stride, offset)

    override fun vertexAttribDivisor(index: Int, divisor: Int) = GLES31.glVertexAttribDivisor(index, divisor)
    override fun genTexture() = generate(GLES31::glGenTextures)
    override fun deleteTexture(id: Int) = delete(id, GLES31::glDeleteTextures)
    override fun activeTexture(unit: Int) = GLES31.glActiveTexture(unit)
    override fun bindTexture(target: Int, id: Int) = GLES31.glBindTexture(target, id)
    override fun texStorage2D(target: Int, levels: Int, format: Int, width: Int, height: Int) =
        GLES31.glTexStorage2D(target, levels, format, width, height)

    override fun texSubImage2D(target: Int, level: Int, x: Int, y: Int, w: Int, h: Int, format: Int, type: Int, data: ByteBuffer) =
        GLES31.glTexSubImage2D(target, level, x, y, w, h, format, type, data)

    override fun texSubImage2D(target: Int, level: Int, x: Int, y: Int, w: Int, h: Int, format: Int, type: Int, data: FloatBuffer) =
        GLES31.glTexSubImage2D(target, level, x, y, w, h, format, type, data)

    override fun texParameteri(target: Int, name: Int, value: Int) = GLES31.glTexParameteri(target, name, value)
    override fun generateMipmap(target: Int) = GLES31.glGenerateMipmap(target)
    override fun bindImageTexture(unit: Int, texture: Int, level: Int, layered: Boolean, layer: Int, access: Int, format: Int) =
        GLES31.glBindImageTexture(unit, texture, level, layered, layer, access, format)

    override fun genFramebuffer() = generate(GLES31::glGenFramebuffers)
    override fun deleteFramebuffer(id: Int) = delete(id, GLES31::glDeleteFramebuffers)
    override fun bindFramebuffer(target: Int, id: Int) = GLES31.glBindFramebuffer(target, id)
    override fun framebufferTexture2D(target: Int, attachment: Int, texTarget: Int, texture: Int, level: Int) =
        GLES31.glFramebufferTexture2D(target, attachment, texTarget, texture, level)

    override fun genRenderbuffer() = generate(GLES31::glGenRenderbuffers)
    override fun deleteRenderbuffer(id: Int) = delete(id, GLES31::glDeleteRenderbuffers)
    override fun bindRenderbuffer(target: Int, id: Int) = GLES31.glBindRenderbuffer(target, id)
    override fun renderbufferStorage(target: Int, format: Int, width: Int, height: Int) =
        GLES31.glRenderbufferStorage(target, format, width, height)

    override fun renderbufferStorageMultisample(target: Int, samples: Int, format: Int, width: Int, height: Int) =
        GLES31.glRenderbufferStorageMultisample(target, samples, format, width, height)

    override fun framebufferRenderbuffer(target: Int, attachment: Int, rbTarget: Int, id: Int) =
        GLES31.glFramebufferRenderbuffer(target, attachment, rbTarget, id)

    override fun framebufferComplete(target: Int) = GLES31.glCheckFramebufferStatus(target) == GLES31.GL_FRAMEBUFFER_COMPLETE
    override fun blitFramebuffer(sx0: Int, sy0: Int, sx1: Int, sy1: Int, dx0: Int, dy0: Int, dx1: Int, dy1: Int, mask: Int, filter: Int) =
        GLES31.glBlitFramebuffer(sx0, sy0, sx1, sy1, dx0, dy0, dx1, dy1, mask, filter)

    override fun invalidateFramebuffer(target: Int, attachment: Int) = GLES31.glInvalidateFramebuffer(target, 1, intArrayOf(attachment), 0)
    override fun drawBuffers(attachments: IntArray) = GLES31.glDrawBuffers(attachments.size, attachments, 0)
    override fun viewport(x: Int, y: Int, w: Int, h: Int) = GLES31.glViewport(x, y, w, h)
    override fun clearColor(r: Float, g: Float, b: Float, a: Float) = GLES31.glClearColor(r, g, b, a)
    override fun clear(mask: Int) = GLES31.glClear(mask)
    override fun enable(cap: Int) = GLES31.glEnable(cap)
    override fun disable(cap: Int) = GLES31.glDisable(cap)
    override fun blendFunc(src: Int, dst: Int) = GLES31.glBlendFunc(src, dst)
    override fun blendFuncSeparate(srcRgb: Int, dstRgb: Int, srcA: Int, dstA: Int) = GLES31.glBlendFuncSeparate(srcRgb, dstRgb, srcA, dstA)
    override fun blendEquation(mode: Int) = GLES31.glBlendEquation(mode)
    override fun depthFunc(func: Int) = GLES31.glDepthFunc(func)
    override fun depthMask(on: Boolean) = GLES31.glDepthMask(on)
    override fun cullFace(mode: Int) = GLES31.glCullFace(mode)
    override fun colorMask(r: Boolean, g: Boolean, b: Boolean, a: Boolean) = GLES31.glColorMask(r, g, b, a)
    override fun drawArrays(mode: Int, first: Int, count: Int) = GLES31.glDrawArrays(mode, first, count)
    override fun drawElements(mode: Int, count: Int, type: Int, offset: Int) = GLES31.glDrawElements(mode, count, type, offset)
    override fun drawArraysInstanced(mode: Int, first: Int, count: Int, instances: Int) =
        GLES31.glDrawArraysInstanced(mode, first, count, instances)

    override fun drawElementsInstanced(mode: Int, count: Int, type: Int, offset: Int, instances: Int) =
        GLES31.glDrawElementsInstanced(mode, count, type, offset, instances)

    override fun dispatchCompute(x: Int, y: Int, z: Int) = GLES31.glDispatchCompute(x, y, z)
    override fun memoryBarrier(bits: Int) = GLES31.glMemoryBarrier(bits)
    override fun readPixels(x: Int, y: Int, w: Int, h: Int, format: Int, type: Int, out: ByteBuffer) =
        GLES31.glReadPixels(x, y, w, h, format, type, out)

    override fun getError() = GLES31.glGetError()
    override fun getString(name: Int): String = GLES31.glGetString(name).orEmpty()
    override fun getInteger(name: Int): Int {
        GLES31.glGetIntegerv(name, one, 0)
        return one[0]
    }
}
