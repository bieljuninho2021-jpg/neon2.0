package com.asfaltoneon.game.engine

import android.opengl.GLES30
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import kotlin.math.cos
import kotlin.math.sin

class Mesh(vertices: FloatArray) {
    private var vaoId = 0
    private var vboId = 0
    val vertexCount = vertices.size / STRIDE_FLOATS
    private val data: FloatArray = vertices

    companion object {
        // pos(3) + normal(3) + color(3) + matType(1) = 10 floats
        const val STRIDE_FLOATS = 10
        const val STRIDE_BYTES = STRIDE_FLOATS * 4
    }

    fun upload() {
        val vaos = IntArray(1)
        val vbos = IntArray(1)
        GLES30.glGenVertexArrays(1, vaos, 0)
        GLES30.glGenBuffers(1, vbos, 0)
        vaoId = vaos[0]
        vboId = vbos[0]

        val buf: FloatBuffer = ByteBuffer.allocateDirect(data.size * 4)
            .order(ByteOrder.nativeOrder())
            .asFloatBuffer()
            .put(data)
        buf.position(0)

        GLES30.glBindVertexArray(vaoId)
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, vboId)
        GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, data.size * 4, buf, GLES30.GL_STATIC_DRAW)

        GLES30.glEnableVertexAttribArray(0)
        GLES30.glVertexAttribPointer(0, 3, GLES30.GL_FLOAT, false, STRIDE_BYTES, 0)
        GLES30.glEnableVertexAttribArray(1)
        GLES30.glVertexAttribPointer(1, 3, GLES30.GL_FLOAT, false, STRIDE_BYTES, 12)
        GLES30.glEnableVertexAttribArray(2)
        GLES30.glVertexAttribPointer(2, 3, GLES30.GL_FLOAT, false, STRIDE_BYTES, 24)
        GLES30.glEnableVertexAttribArray(3)
        GLES30.glVertexAttribPointer(3, 1, GLES30.GL_FLOAT, false, STRIDE_BYTES, 36)

        GLES30.glBindVertexArray(0)
    }

    fun draw() {
        if (vaoId == 0 || vertexCount == 0) return
        GLES30.glBindVertexArray(vaoId)
        GLES30.glDrawArrays(GLES30.GL_TRIANGLES, 0, vertexCount)
        GLES30.glBindVertexArray(0)
    }

    fun release() {
        if (vaoId != 0) {
            GLES30.glDeleteVertexArrays(1, intArrayOf(vaoId), 0)
            vaoId = 0
        }
        if (vboId != 0) {
            GLES30.glDeleteBuffers(1, intArrayOf(vboId), 0)
            vboId = 0
        }
    }
}

class MeshBuilder {
    private val list = ArrayList<Float>(1024)

    fun addVertex(x: Float, y: Float, z: Float, nx: Float, ny: Float, nz: Float, r: Float, g: Float, b: Float, matType: Float = 0f) {
        list.add(x); list.add(y); list.add(z)
        list.add(nx); list.add(ny); list.add(nz)
        list.add(r); list.add(g); list.add(b)
        list.add(matType)
    }

    fun addQuad(
        x0: Float, y0: Float, z0: Float,
        x1: Float, y1: Float, z1: Float,
        x2: Float, y2: Float, z2: Float,
        x3: Float, y3: Float, z3: Float,
        nx: Float, ny: Float, nz: Float,
        r: Float, g: Float, b: Float, matType: Float = 0f
    ) {
        addVertex(x0, y0, z0, nx, ny, nz, r, g, b, matType)
        addVertex(x1, y1, z1, nx, ny, nz, r, g, b, matType)
        addVertex(x2, y2, z2, nx, ny, nz, r, g, b, matType)
        addVertex(x0, y0, z0, nx, ny, nz, r, g, b, matType)
        addVertex(x2, y2, z2, nx, ny, nz, r, g, b, matType)
        addVertex(x3, y3, z3, nx, ny, nz, r, g, b, matType)
    }

    fun addBox(cx: Float, cy: Float, cz: Float, sx: Float, sy: Float, sz: Float, r: Float, g: Float, b: Float, matType: Float = 0f) {
        val hx = sx * 0.5f; val hy = sy * 0.5f; val hz = sz * 0.5f
        val x0 = cx - hx; val x1 = cx + hx
        val y0 = cy - hy; val y1 = cy + hy
        val z0 = cz - hz; val z1 = cz + hz

        // +Z
        addQuad(x0, y0, z1, x1, y0, z1, x1, y1, z1, x0, y1, z1, 0f, 0f, 1f, r, g, b, matType)
        // -Z
        addQuad(x1, y0, z0, x0, y0, z0, x0, y1, z0, x1, y1, z0, 0f, 0f, -1f, r, g, b, matType)
        // +X
        addQuad(x1, y0, z1, x1, y0, z0, x1, y1, z0, x1, y1, z1, 1f, 0f, 0f, r, g, b, matType)
        // -X
        addQuad(x0, y0, z0, x0, y0, z1, x0, y1, z1, x0, y1, z0, -1f, 0f, 0f, r, g, b, matType)
        // +Y
        addQuad(x0, y1, z1, x1, y1, z1, x1, y1, z0, x0, y1, z0, 0f, 1f, 0f, r, g, b, matType)
        // -Y
        addQuad(x0, y0, z0, x1, y0, z0, x1, y0, z1, x0, y0, z1, 0f, -1f, 0f, r, g, b, matType)
    }

    fun addCylinderY(cx: Float, cy: Float, cz: Float, radius: Float, height: Float, segments: Int, r: Float, g: Float, b: Float, matType: Float = 0f) {
        val hy = height * 0.5f
        for (i in 0 until segments) {
            val a0 = (i.toFloat() / segments) * (2f * Math.PI.toFloat())
            val a1 = ((i + 1).toFloat() / segments) * (2f * Math.PI.toFloat())
            val x0 = cx + cos(a0) * radius; val z0 = cz + sin(a0) * radius
            val x1 = cx + cos(a1) * radius; val z1 = cz + sin(a1) * radius
            val nx0 = cos(a0); val nz0 = sin(a0)
            val nx1 = cos(a1); val nz1 = sin(a1)

            // Side quad (CCW outward winding)
            addVertex(x1, cy - hy, z1, nx1, 0f, nz1, r, g, b, matType)
            addVertex(x0, cy - hy, z0, nx0, 0f, nz0, r, g, b, matType)
            addVertex(x0, cy + hy, z0, nx0, 0f, nz0, r, g, b, matType)
            addVertex(x1, cy - hy, z1, nx1, 0f, nz1, r, g, b, matType)
            addVertex(x0, cy + hy, z0, nx0, 0f, nz0, r, g, b, matType)
            addVertex(x1, cy + hy, z1, nx1, 0f, nz1, r, g, b, matType)

            // Top cap (+Y)
            addVertex(cx, cy + hy, cz, 0f, 1f, 0f, r, g, b, matType)
            addVertex(x1, cy + hy, z1, 0f, 1f, 0f, r, g, b, matType)
            addVertex(x0, cy + hy, z0, 0f, 1f, 0f, r, g, b, matType)

            // Bottom cap (-Y)
            addVertex(cx, cy - hy, cz, 0f, -1f, 0f, r, g, b, matType)
            addVertex(x0, cy - hy, z0, 0f, -1f, 0f, r, g, b, matType)
            addVertex(x1, cy - hy, z1, 0f, -1f, 0f, r, g, b, matType)
        }
    }

    fun addTaperedBox(
        cx: Float, cy: Float, cz: Float,
        bottomSx: Float, bottomSz: Float,
        topSx: Float, topSz: Float,
        sy: Float,
        r: Float, g: Float, b: Float,
        matType: Float = 0f
    ) {
        val hy = sy * 0.5f
        val bx0 = cx - bottomSx * 0.5f; val bx1 = cx + bottomSx * 0.5f
        val bz0 = cz - bottomSz * 0.5f; val bz1 = cz + bottomSz * 0.5f
        val tx0 = cx - topSx * 0.5f; val tx1 = cx + topSx * 0.5f
        val tz0 = cz - topSz * 0.5f; val tz1 = cz + topSz * 0.5f
        val y0 = cy - hy; val y1 = cy + hy

        // +Z
        addQuad(bx0, y0, bz1, bx1, y0, bz1, tx1, y1, tz1, tx0, y1, tz1, 0f, 0f, 1f, r, g, b, matType)
        // -Z
        addQuad(bx1, y0, bz0, bx0, y0, bz0, tx0, y1, tz0, tx1, y1, tz0, 0f, 0f, -1f, r, g, b, matType)
        // +X
        addQuad(bx1, y0, bz1, bx1, y0, bz0, tx1, y1, tz0, tx1, y1, tz1, 1f, 0f, 0f, r, g, b, matType)
        // -X
        addQuad(bx0, y0, bz0, bx0, y0, bz1, tx0, y1, tz1, tx0, y1, tz0, -1f, 0f, 0f, r, g, b, matType)
        // +Y
        addQuad(tx0, y1, tz1, tx1, y1, tz1, tx1, y1, tz0, tx0, y1, tz0, 0f, 1f, 0f, r, g, b, matType)
        // -Y
        addQuad(bx0, y0, bz0, bx1, y0, bz0, bx1, y0, bz1, bx0, y0, bz1, 0f, -1f, 0f, r, g, b, matType)
    }

    fun addEllipsoid(
        cx: Float, cy: Float, cz: Float,
        rx: Float, ry: Float, rz: Float,
        latSegs: Int, lonSegs: Int,
        r: Float, g: Float, b: Float,
        matType: Float = 0f
    ) {
        val pi = Math.PI.toFloat()
        for (lat in 0 until latSegs) {
            val t0 = (lat.toFloat() / latSegs) * pi
            val t1 = ((lat + 1).toFloat() / latSegs) * pi
            val st0 = sin(t0); val ct0 = cos(t0)
            val st1 = sin(t1); val ct1 = cos(t1)

            for (lon in 0 until lonSegs) {
                val p0 = (lon.toFloat() / lonSegs) * (2f * pi)
                val p1 = ((lon + 1).toFloat() / lonSegs) * (2f * pi)
                val sp0 = sin(p0); val cp0 = cos(p0)
                val sp1 = sin(p1); val cp1 = cos(p1)

                val nx00 = st0 * cp0; val ny00 = ct0; val nz00 = st0 * sp0
                val nx01 = st0 * cp1; val ny01 = ct0; val nz01 = st0 * sp1
                val nx10 = st1 * cp0; val ny10 = ct1; val nz10 = st1 * sp0
                val nx11 = st1 * cp1; val ny11 = ct1; val nz11 = st1 * sp1

                val x00 = cx + nx00 * rx; val y00 = cy + ny00 * ry; val z00 = cz + nz00 * rz
                val x01 = cx + nx01 * rx; val y01 = cy + ny01 * ry; val z01 = cz + nz01 * rz
                val x10 = cx + nx10 * rx; val y10 = cy + ny10 * ry; val z10 = cz + nz10 * rz
                val x11 = cx + nx11 * rx; val y11 = cy + ny11 * ry; val z11 = cz + nz11 * rz

                addVertex(x00, y00, z00, nx00, ny00, nz00, r, g, b, matType)
                addVertex(x01, y01, z01, nx01, ny01, nz01, r, g, b, matType)
                addVertex(x11, y11, z11, nx11, ny11, nz11, r, g, b, matType)

                addVertex(x00, y00, z00, nx00, ny00, nz00, r, g, b, matType)
                addVertex(x11, y11, z11, nx11, ny11, nz11, r, g, b, matType)
                addVertex(x10, y10, z10, nx10, ny10, nz10, r, g, b, matType)
            }
        }
    }

    fun build(): Mesh = Mesh(list.toFloatArray())
}
