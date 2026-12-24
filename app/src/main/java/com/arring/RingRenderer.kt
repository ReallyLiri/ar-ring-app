package com.arring

import android.opengl.GLES30.*
import android.opengl.GLSurfaceView
import android.opengl.GLUtils
import java.nio.ByteBuffer
import java.nio.ByteOrder
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.cos
import kotlin.math.sin

class RingRenderer(private val frames: FrameExchange) : GLSurfaceView.Renderer {
    private class Mesh(val vao: Int, val count: Int)

    private var viewWidth = 1
    private var viewHeight = 1
    private var imageWidth = 0
    private var imageHeight = 0
    private var pose: RingPose? = null

    private var texture = 0
    private var backgroundProgram = 0
    private var metalProgram = 0
    private var shadowProgram = 0
    private var spriteProgram = 0
    private var emptyVao = 0
    private val hearts = HeartBubbles()
    private val startNanos = System.nanoTime()
    private var lastTime = 0f
    private var ringVisibility = 0f
    private lateinit var band: Mesh
    private lateinit var cylinder: Mesh
    private lateinit var sphere: Mesh

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        imageWidth = 0
        imageHeight = 0
        pose = null
        backgroundProgram = program(BACKGROUND_VERTEX, BACKGROUND_FRAGMENT)
        metalProgram = program(MESH_VERTEX, METAL_FRAGMENT)
        shadowProgram = program(MESH_VERTEX, SHADOW_FRAGMENT)
        spriteProgram = program(SPRITE_VERTEX, SPRITE_FRAGMENT)
        emptyVao = IntArray(1).also { glGenVertexArrays(1, it, 0) }[0]
        band = mesh(RingDesign.band())
        cylinder = mesh(FingerShape.cylinder())
        sphere = mesh(FingerShape.sphere())

        texture = IntArray(1).also { glGenTextures(1, it, 0) }[0]
        glBindTexture(GL_TEXTURE_2D, texture)
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, GL_LINEAR)
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, GL_LINEAR)
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_S, GL_CLAMP_TO_EDGE)
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_T, GL_CLAMP_TO_EDGE)
    }

    override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
        viewWidth = width
        viewHeight = height
        glViewport(0, 0, width, height)
    }

    override fun onDrawFrame(gl: GL10?) {
        frames.take()?.let {
            upload(it)
            pose = it.pose
            frames.release(it.bitmap)
        }
        glClearColor(0f, 0f, 0f, 1f)
        glClear(GL_COLOR_BUFFER_BIT or GL_DEPTH_BUFFER_BIT)
        if (imageWidth == 0) return

        val fill = maxOf(viewWidth.toFloat() / imageWidth, viewHeight.toFloat() / imageHeight)
        val scaleX = fill * imageWidth / viewWidth
        val scaleY = fill * imageHeight / viewHeight
        drawBackground(scaleX, scaleY)
        val time = (System.nanoTime() - startNanos) / 1e9f
        pose?.let { drawRing(it, fill, scaleX, scaleY, time) }
        hearts.update((time - lastTime).coerceIn(0f, 0.1f), spawning = pose != null)
        lastTime = time
        drawSprites(hearts.sprites(viewWidth.toFloat(), viewHeight.toFloat()))
    }

    private fun upload(frame: Frame) {
        val bitmap = frame.bitmap
        glBindTexture(GL_TEXTURE_2D, texture)
        if (bitmap.width == imageWidth && bitmap.height == imageHeight) {
            GLUtils.texSubImage2D(GL_TEXTURE_2D, 0, 0, 0, bitmap)
        } else {
            GLUtils.texImage2D(GL_TEXTURE_2D, 0, bitmap, 0)
            imageWidth = bitmap.width
            imageHeight = bitmap.height
        }
    }

    private fun drawBackground(scaleX: Float, scaleY: Float) {
        glDisable(GL_DEPTH_TEST)
        glUseProgram(backgroundProgram)
        glUniform2f(glGetUniformLocation(backgroundProgram, "uScale"), scaleX, scaleY)
        glBindTexture(GL_TEXTURE_2D, texture)
        glBindVertexArray(emptyVao)
        glDrawArrays(GL_TRIANGLE_STRIP, 0, 4)
    }

    private fun drawRing(pose: RingPose, fill: Float, scaleX: Float, scaleY: Float, time: Float) {
        glEnable(GL_DEPTH_TEST)
        val projection = FloatArray(16)
        projection[0] = 2f * scaleX / imageWidth
        projection[5] = 2f * scaleY / imageHeight
        projection[10] = -0.5f / imageHeight
        projection[15] = 1f
        for (program in listOf(metalProgram, shadowProgram)) {
            glUseProgram(program)
            glUniformMatrix4fv(glGetUniformLocation(program, "uProjection"), 1, false, projection, 0)
        }

        glColorMask(false, false, false, false)
        drawHand(pose.bones)
        glColorMask(true, true, true, true)

        val side = pose.axis.cross(pose.up)
        drawShadow(pose, side)
        glUseProgram(metalProgram)
        glUniform1f(glGetUniformLocation(metalProgram, "uTime"), time)
        draw(
            band,
            metalProgram,
            matrix(side * pose.radius, pose.axis * pose.length, pose.up * pose.radius, pose.center),
        )

        val toCamera = Vec3(0f, 0f, 1f).perpendicularTo(pose.axis) ?: pose.up
        val across = pose.axis.cross(toCamera)
        val front = pose.center + toCamera * (pose.radius * 1.15f)
        val shown = if (HandShape.hides(pose.bones, front)) 0f else 1f
        ringVisibility += (shown - ringVisibility) * 0.15f
        fun onScreen(point: Vec3) = Vec3(viewWidth / 2f + point.x * fill, viewHeight / 2f + point.y * fill, 0f)
        val middle = onScreen(pose.center)
        val radius = pose.radius * fill
        drawSprites(
            RingSparkle.dust(middle.x, middle.y, radius, ringVisibility, time) +
                RingSparkle.glints(radius, ringVisibility, time) { angle ->
                    onScreen(pose.center + (toCamera * cos(angle) + across * sin(angle)) * (pose.radius * 1.14f))
                },
        )
    }

    private fun drawSprites(sprites: List<Sprite>) {
        glDisable(GL_DEPTH_TEST)
        glEnable(GL_BLEND)
        glBlendFunc(GL_ONE, GL_ONE_MINUS_SRC_ALPHA)
        glUseProgram(spriteProgram)
        glBindVertexArray(emptyVao)
        val center = glGetUniformLocation(spriteProgram, "uCenter")
        val size = glGetUniformLocation(spriteProgram, "uSize")
        val rotation = glGetUniformLocation(spriteProgram, "uRotation")
        val color = glGetUniformLocation(spriteProgram, "uColor")
        val kind = glGetUniformLocation(spriteProgram, "uKind")
        glUniform2f(glGetUniformLocation(spriteProgram, "uView"), viewWidth.toFloat(), viewHeight.toFloat())
        for (sprite in sprites) {
            glUniform2f(center, sprite.x, sprite.y)
            glUniform1f(size, sprite.size)
            glUniform1f(rotation, sprite.rotation)
            glUniform4f(color, sprite.color.x, sprite.color.y, sprite.color.z, sprite.alpha)
            glUniform1i(kind, sprite.kind.ordinal)
            glDrawArrays(GL_TRIANGLE_STRIP, 0, 4)
        }
        glDisable(GL_BLEND)
    }

    private fun drawShadow(pose: RingPose, side: Vec3) {
        val radius = pose.radius * 0.985f
        glUseProgram(shadowProgram)
        glEnable(GL_BLEND)
        glBlendFunc(GL_ONE, GL_ONE_MINUS_SRC_ALPHA)
        glDepthMask(false)
        draw(
            cylinder,
            shadowProgram,
            matrix(
                side * radius,
                pose.axis * (pose.length * 1.8f),
                pose.up * radius,
                pose.center - pose.axis * (pose.length * 0.9f),
            ),
        )
        glDepthMask(true)
        glDisable(GL_BLEND)
    }

    private fun drawHand(bones: List<Bone>) {
        for (bone in bones) {
            val radius = bone.radius
            val length = bone.to - bone.from
            if (length.length < 1e-3f) continue
            val axis = length.normalized()
            val up = Vec3(0f, 0f, 1f).perpendicularTo(axis) ?: Vec3(0f, 1f, 0f).perpendicularTo(axis) ?: continue
            draw(cylinder, shadowProgram, matrix(axis.cross(up) * radius, length, up * radius, bone.from))
            for (end in listOf(bone.from, bone.to)) {
                draw(
                    sphere,
                    shadowProgram,
                    matrix(Vec3(radius, 0f, 0f), Vec3(0f, radius, 0f), Vec3(0f, 0f, radius), end),
                )
            }
        }
    }

    private fun draw(mesh: Mesh, program: Int, model: FloatArray) {
        glUniformMatrix4fv(glGetUniformLocation(program, "uModel"), 1, false, model, 0)
        glBindVertexArray(mesh.vao)
        glDrawArrays(GL_TRIANGLES, 0, mesh.count)
    }

    private fun matrix(x: Vec3, y: Vec3, z: Vec3, origin: Vec3) = floatArrayOf(
        x.x, x.y, x.z, 0f,
        y.x, y.y, y.z, 0f,
        z.x, z.y, z.z, 0f,
        origin.x, origin.y, origin.z, 1f,
    )

    private fun mesh(vertices: FloatArray): Mesh {
        val buffer = ByteBuffer.allocateDirect(vertices.size * 4).order(ByteOrder.nativeOrder()).asFloatBuffer()
        buffer.put(vertices).position(0)
        val vao = IntArray(1).also { glGenVertexArrays(1, it, 0) }[0]
        val vbo = IntArray(1).also { glGenBuffers(1, it, 0) }[0]
        glBindVertexArray(vao)
        glBindBuffer(GL_ARRAY_BUFFER, vbo)
        glBufferData(GL_ARRAY_BUFFER, vertices.size * 4, buffer, GL_STATIC_DRAW)
        glEnableVertexAttribArray(0)
        glVertexAttribPointer(0, 3, GL_FLOAT, false, 24, 0)
        glEnableVertexAttribArray(1)
        glVertexAttribPointer(1, 3, GL_FLOAT, false, 24, 12)
        glBindVertexArray(0)
        return Mesh(vao, vertices.size / 6)
    }

    private fun program(vertexSource: String, fragmentSource: String): Int {
        val program = glCreateProgram()
        glAttachShader(program, shader(GL_VERTEX_SHADER, vertexSource))
        glAttachShader(program, shader(GL_FRAGMENT_SHADER, fragmentSource))
        glLinkProgram(program)
        val status = IntArray(1)
        glGetProgramiv(program, GL_LINK_STATUS, status, 0)
        check(status[0] != 0) { glGetProgramInfoLog(program) }
        return program
    }

    private fun shader(type: Int, source: String): Int {
        val shader = glCreateShader(type)
        glShaderSource(shader, source)
        glCompileShader(shader)
        val status = IntArray(1)
        glGetShaderiv(shader, GL_COMPILE_STATUS, status, 0)
        check(status[0] != 0) { glGetShaderInfoLog(shader) }
        return shader
    }
}
