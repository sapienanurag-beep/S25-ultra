package com.luma.camera

import android.graphics.SurfaceTexture
import android.opengl.GLES11Ext
import android.opengl.GLES20
import android.opengl.GLSurfaceView
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10

class LumaRenderer(private val onReady: (SurfaceTexture) -> Unit) : GLSurfaceView.Renderer {
    private var textureId = 0; private var program = 0; private var surfaceTexture: SurfaceTexture? = null
    @Volatile private var profile = LumaProfile.NATURAL
    private lateinit var vertices: FloatBuffer; private lateinit var coords: FloatBuffer
    private val matrix = FloatArray(16)
    fun setProfile(value: LumaProfile) { profile = value }
    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        vertices = buffer(floatArrayOf(-1f,-1f, 1f,-1f, -1f,1f, 1f,1f))
        coords = buffer(floatArrayOf(0f,1f, 1f,1f, 0f,0f, 1f,0f))
        val ids = IntArray(1); GLES20.glGenTextures(1, ids, 0); textureId = ids[0]
        GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, textureId)
        GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
        GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)
        program = link(VS, FS)
        surfaceTexture = SurfaceTexture(textureId).also { st -> st.setOnFrameAvailableListener { }; onReady(st) }
    }
    override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) { GLES20.glViewport(0, 0, width, height) }
    override fun onDrawFrame(gl: GL10?) {
        val st = surfaceTexture ?: return
        try { st.updateTexImage(); st.getTransformMatrix(matrix) } catch (_: Exception) { return }
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT); GLES20.glUseProgram(program)
        val p = GLES20.glGetAttribLocation(program, "aPosition"); val t = GLES20.glGetAttribLocation(program, "aTexCoord")
        vertices.position(0); coords.position(0)
        GLES20.glEnableVertexAttribArray(p); GLES20.glVertexAttribPointer(p, 2, GLES20.GL_FLOAT, false, 0, vertices)
        GLES20.glEnableVertexAttribArray(t); GLES20.glVertexAttribPointer(t, 2, GLES20.GL_FLOAT, false, 0, coords)
        GLES20.glUniformMatrix4fv(GLES20.glGetUniformLocation(program, "uMatrix"), 1, false, matrix, 0)
        GLES20.glUniform1i(GLES20.glGetUniformLocation(program, "uImage"), 0)
        GLES20.glUniform1f(GLES20.glGetUniformLocation(program, "uSat"), profile.saturation)
        GLES20.glUniform1f(GLES20.glGetUniformLocation(program, "uContrast"), profile.contrast)
        GLES20.glUniform1f(GLES20.glGetUniformLocation(program, "uWarmth"), profile.warmth)
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0); GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, textureId)
        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
    }
    private fun buffer(a: FloatArray): FloatBuffer = ByteBuffer.allocateDirect(a.size*4).order(ByteOrder.nativeOrder()).asFloatBuffer().put(a).also { it.position(0) }
    private fun shader(type: Int, source: String): Int {
        val s = GLES20.glCreateShader(type); GLES20.glShaderSource(s, source); GLES20.glCompileShader(s)
        val ok = IntArray(1); GLES20.glGetShaderiv(s, GLES20.GL_COMPILE_STATUS, ok, 0); check(ok[0] == GLES20.GL_TRUE) { GLES20.glGetShaderInfoLog(s) }; return s
    }
    private fun link(v: String, f: String): Int {
        val p = GLES20.glCreateProgram(); GLES20.glAttachShader(p, shader(GLES20.GL_VERTEX_SHADER, v)); GLES20.glAttachShader(p, shader(GLES20.GL_FRAGMENT_SHADER, f)); GLES20.glLinkProgram(p)
        val ok = IntArray(1); GLES20.glGetProgramiv(p, GLES20.GL_LINK_STATUS, ok, 0); check(ok[0] == GLES20.GL_TRUE) { GLES20.glGetProgramInfoLog(p) }; return p
    }
    companion object {
        private const val VS = """attribute vec4 aPosition; attribute vec2 aTexCoord; uniform mat4 uMatrix; varying vec2 vUv; void main(){ gl_Position=aPosition; vUv=(uMatrix*vec4(aTexCoord,0.0,1.0)).xy; }"""
        private const val FS = """#extension GL_OES_EGL_image_external : require
precision mediump float; uniform samplerExternalOES uImage; uniform float uSat, uContrast, uWarmth; varying vec2 vUv; void main(){ vec3 c=texture2D(uImage,vUv).rgb; c=min(c,vec3(.82)+max(c-vec3(.82),vec3(0.0))*.72); c=(c-.5)*uContrast+.5; float y=dot(c,vec3(.2126,.7152,.0722)); c=y+(c-y)*uSat; c.r+=uWarmth; c.b-=uWarmth; gl_FragColor=vec4(clamp(c,0.0,1.0),1.0); }"""
    }
}
