package app.ressoa.visual.lab

import app.ressoa.visual.gl.Gl
import org.lwjgl.opengles.GLES31.*
import java.nio.ByteBuffer
import java.nio.FloatBuffer
import java.nio.IntBuffer

/** O OpenGL ES do computador (LWJGL) por trás da mesma interface usada no celular. */
class LabGl : Gl {
    override fun createShader(type: Int) = glCreateShader(type)
    override fun shaderSource(shader: Int, source: String) = glShaderSource(shader, LiveShaders.refresh(source))
    override fun compileShader(shader: Int) = glCompileShader(shader)
    override fun shaderCompiled(shader: Int) = glGetShaderi(shader, GL_COMPILE_STATUS) == GL_TRUE
    override fun shaderLog(shader: Int): String = glGetShaderInfoLog(shader)
    override fun deleteShader(shader: Int) = glDeleteShader(shader)
    override fun createProgram() = glCreateProgram()
    override fun attachShader(program: Int, shader: Int) = glAttachShader(program, shader)
    override fun linkProgram(program: Int) = glLinkProgram(program)
    override fun programLinked(program: Int) = glGetProgrami(program, GL_LINK_STATUS) == GL_TRUE
    override fun programLog(program: Int): String = glGetProgramInfoLog(program)
    override fun useProgram(program: Int) = glUseProgram(program)
    override fun deleteProgram(program: Int) = glDeleteProgram(program)
    override fun uniformLocation(program: Int, name: String) = glGetUniformLocation(program, name)
    override fun uniform1i(location: Int, v: Int) = glUniform1i(location, v)
    override fun uniform1f(location: Int, v: Float) = glUniform1f(location, v)
    override fun uniform2f(location: Int, a: Float, b: Float) = glUniform2f(location, a, b)
    override fun uniform3f(location: Int, a: Float, b: Float, c: Float) = glUniform3f(location, a, b, c)
    override fun uniform4f(location: Int, a: Float, b: Float, c: Float, d: Float) = glUniform4f(location, a, b, c, d)
    override fun uniform1fv(location: Int, count: Int, v: FloatArray) = glUniform1fv(location, v.copyOf(count))
    override fun uniform2fv(location: Int, count: Int, v: FloatArray) = glUniform2fv(location, v.copyOf(count * 2))
    override fun uniform3fv(location: Int, count: Int, v: FloatArray) = glUniform3fv(location, v.copyOf(count * 3))
    override fun uniform4fv(location: Int, count: Int, v: FloatArray) = glUniform4fv(location, v.copyOf(count * 4))
    override fun uniformMatrix4fv(location: Int, count: Int, transpose: Boolean, v: FloatArray) =
        glUniformMatrix4fv(location, transpose, v.copyOf(count * 16))
    override fun genBuffer() = glGenBuffers()
    override fun deleteBuffer(id: Int) = glDeleteBuffers(id)
    override fun bindBuffer(target: Int, id: Int) = glBindBuffer(target, id)
    override fun bindBufferBase(target: Int, index: Int, id: Int) = glBindBufferBase(target, index, id)
    override fun bufferData(target: Int, data: FloatBuffer, usage: Int) = glBufferData(target, data, usage)
    override fun bufferData(target: Int, bytes: Int, usage: Int) = glBufferData(target, bytes.toLong(), usage)
    override fun bufferDataInt(target: Int, data: IntBuffer, usage: Int) = glBufferData(target, data, usage)
    override fun bufferSubData(target: Int, offsetBytes: Int, data: FloatBuffer) = glBufferSubData(target, offsetBytes.toLong(), data)
    override fun genVertexArray() = glGenVertexArrays()
    override fun deleteVertexArray(id: Int) = glDeleteVertexArrays(id)
    override fun bindVertexArray(id: Int) = glBindVertexArray(id)
    override fun enableVertexAttribArray(index: Int) = glEnableVertexAttribArray(index)
    override fun vertexAttribPointer(index: Int, size: Int, type: Int, normalized: Boolean, stride: Int, offset: Int) =
        glVertexAttribPointer(index, size, type, normalized, stride, offset.toLong())
    override fun vertexAttribDivisor(index: Int, divisor: Int) = glVertexAttribDivisor(index, divisor)
    override fun genTexture() = glGenTextures()
    override fun deleteTexture(id: Int) = glDeleteTextures(id)
    override fun activeTexture(unit: Int) = glActiveTexture(unit)
    override fun bindTexture(target: Int, id: Int) = glBindTexture(target, id)
    override fun texStorage2D(target: Int, levels: Int, format: Int, width: Int, height: Int) =
        glTexStorage2D(target, levels, format, width, height)
    override fun texSubImage2D(target: Int, level: Int, x: Int, y: Int, w: Int, h: Int, format: Int, type: Int, data: ByteBuffer) =
        glTexSubImage2D(target, level, x, y, w, h, format, type, data)
    override fun texSubImage2D(target: Int, level: Int, x: Int, y: Int, w: Int, h: Int, format: Int, type: Int, data: FloatBuffer) =
        glTexSubImage2D(target, level, x, y, w, h, format, type, data)
    override fun texParameteri(target: Int, name: Int, value: Int) = glTexParameteri(target, name, value)
    override fun generateMipmap(target: Int) = glGenerateMipmap(target)
    override fun bindImageTexture(unit: Int, texture: Int, level: Int, layered: Boolean, layer: Int, access: Int, format: Int) =
        glBindImageTexture(unit, texture, level, layered, layer, access, format)
    override fun genFramebuffer() = glGenFramebuffers()
    override fun deleteFramebuffer(id: Int) = glDeleteFramebuffers(id)
    override fun bindFramebuffer(target: Int, id: Int) = glBindFramebuffer(target, id)
    override fun framebufferTexture2D(target: Int, attachment: Int, texTarget: Int, texture: Int, level: Int) =
        glFramebufferTexture2D(target, attachment, texTarget, texture, level)
    override fun genRenderbuffer() = glGenRenderbuffers()
    override fun deleteRenderbuffer(id: Int) = glDeleteRenderbuffers(id)
    override fun bindRenderbuffer(target: Int, id: Int) = glBindRenderbuffer(target, id)
    override fun renderbufferStorage(target: Int, format: Int, width: Int, height: Int) =
        glRenderbufferStorage(target, format, width, height)
    override fun renderbufferStorageMultisample(target: Int, samples: Int, format: Int, width: Int, height: Int) =
        glRenderbufferStorageMultisample(target, samples, format, width, height)
    override fun framebufferRenderbuffer(target: Int, attachment: Int, rbTarget: Int, id: Int) =
        glFramebufferRenderbuffer(target, attachment, rbTarget, id)
    override fun framebufferComplete(target: Int) = glCheckFramebufferStatus(target) == GL_FRAMEBUFFER_COMPLETE
    override fun blitFramebuffer(sx0: Int, sy0: Int, sx1: Int, sy1: Int, dx0: Int, dy0: Int, dx1: Int, dy1: Int, mask: Int, filter: Int) =
        glBlitFramebuffer(sx0, sy0, sx1, sy1, dx0, dy0, dx1, dy1, mask, filter)
    override fun invalidateFramebuffer(target: Int, attachment: Int) = glInvalidateFramebuffer(target, attachment)
    override fun drawBuffers(attachments: IntArray) = glDrawBuffers(attachments)
    override fun viewport(x: Int, y: Int, w: Int, h: Int) = glViewport(x, y, w, h)
    override fun clearColor(r: Float, g: Float, b: Float, a: Float) = glClearColor(r, g, b, a)
    override fun clear(mask: Int) = glClear(mask)
    override fun enable(cap: Int) = glEnable(cap)
    override fun disable(cap: Int) = glDisable(cap)
    override fun blendFunc(src: Int, dst: Int) = glBlendFunc(src, dst)
    override fun blendFuncSeparate(srcRgb: Int, dstRgb: Int, srcA: Int, dstA: Int) = glBlendFuncSeparate(srcRgb, dstRgb, srcA, dstA)
    override fun blendEquation(mode: Int) = glBlendEquation(mode)
    override fun depthFunc(func: Int) = glDepthFunc(func)
    override fun depthMask(on: Boolean) = glDepthMask(on)
    override fun cullFace(mode: Int) = glCullFace(mode)
    override fun colorMask(r: Boolean, g: Boolean, b: Boolean, a: Boolean) = glColorMask(r, g, b, a)
    override fun drawArrays(mode: Int, first: Int, count: Int) = glDrawArrays(mode, first, count)
    override fun drawElements(mode: Int, count: Int, type: Int, offset: Int) = glDrawElements(mode, count, type, offset.toLong())
    override fun drawArraysInstanced(mode: Int, first: Int, count: Int, instances: Int) =
        glDrawArraysInstanced(mode, first, count, instances)
    override fun drawElementsInstanced(mode: Int, count: Int, type: Int, offset: Int, instances: Int) =
        glDrawElementsInstanced(mode, count, type, offset.toLong(), instances)
    override fun dispatchCompute(x: Int, y: Int, z: Int) = glDispatchCompute(x, y, z)
    override fun memoryBarrier(bits: Int) = glMemoryBarrier(bits)
    override fun readPixels(x: Int, y: Int, w: Int, h: Int, format: Int, type: Int, out: ByteBuffer) =
        glReadPixels(x, y, w, h, format, type, out)
    override fun getError() = glGetError()
    override fun getString(name: Int): String = glGetString(name) ?: ""
    override fun getInteger(name: Int) = glGetInteger(name)
}
