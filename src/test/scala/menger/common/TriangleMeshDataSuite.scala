package menger.common

import org.scalatest.flatspec.AnyFlatSpec
import org.scalatest.matchers.should.Matchers

class TriangleMeshDataSuite extends AnyFlatSpec with Matchers:

  import TriangleMeshData.*

  private val Indices = Array(0, 1, 2)

  // Vertex i of a stride-8 triangle: position (i, i, i), normal (0, 0, 1), uv (i / 10, i / 10).
  private def triangle8: TriangleMeshData =
    val vertices = (0 until 3).flatMap(i => Seq(i.toFloat, i.toFloat, i.toFloat, 0f, 0f, 1f, i / 10f, i / 10f))
    TriangleMeshData(vertices.toArray, Indices, DefaultVertexStride)

  private val Rgba = Array(1f, 0f, 0f, 1f, 0f, 1f, 0f, 0.5f, 0f, 0f, 1f, 0f)

  "A TriangleMeshData" should "accept the colour stride 12" in:
    val mesh = TriangleMeshData(new Array[Float](36), Indices, VertexStrideWithColour)
    mesh.numVertices should be (3)
    mesh.vertexStride should be (12)

  it should "name all supported strides in the message for an unsupported one" in:
    val e = the [IllegalArgumentException] thrownBy TriangleMeshData(new Array[Float](21), Indices, 7)
    e.getMessage should include ("6")
    e.getMessage should include ("8")
    e.getMessage should include ("9")
    e.getMessage should include ("12")
    e.getMessage should include ("got 7")

  it should "reject a vertex array that is not a multiple of the colour stride" in:
    an [IllegalArgumentException] should be thrownBy
      TriangleMeshData(new Array[Float](30), Indices, VertexStrideWithColour)

  it should "report UVs for every stride that carries them" in:
    TriangleMeshData(new Array[Float](18), Indices, LegacyVertexStride).hasUVs should be (false)
    TriangleMeshData(new Array[Float](24), Indices, DefaultVertexStride).hasUVs should be (true)
    TriangleMeshData(new Array[Float](27), Indices, VertexStrideWithAlpha).hasUVs should be (true)
    TriangleMeshData(new Array[Float](36), Indices, VertexStrideWithColour).hasUVs should be (true)

  "withColours" should "append the four floats of each vertex after its uv" in:
    val mesh = withColours(triangle8, Rgba)
    mesh.vertexStride should be (VertexStrideWithColour)
    mesh.indices should be (Indices)
    mesh.vertices.grouped(12).map(_.slice(8, 12).toSeq).toSeq should be (
      Seq(Seq(1f, 0f, 0f, 1f), Seq(0f, 1f, 0f, 0.5f), Seq(0f, 0f, 1f, 0f))
    )

  it should "keep position, normal and uv of every vertex" in:
    val source = triangle8
    val mesh = withColours(source, Rgba)
    mesh.vertices.grouped(12).map(_.take(8).toSeq).toSeq should be (
      source.vertices.grouped(8).map(_.toSeq).toSeq
    )

  it should "not clamp values outside [0, 1]" in:
    val mesh = withColours(triangle8, Array.fill(12)(2.5f))
    mesh.vertices.grouped(12).flatMap(_.drop(8)).toSeq.distinct should be (Seq(2.5f))

  it should "accept zero as a value, including a fully transparent alpha" in:
    val mesh = withColours(triangle8, Array.fill(12)(0f))
    mesh.vertices.grouped(12).flatMap(_.drop(8)).toSeq.distinct should be (Seq(0f))

  it should "reject a negative value, naming its index" in:
    val e = the [IllegalArgumentException] thrownBy
      withColours(triangle8, Rgba.updated(6, -0.1f))
    e.getMessage should include ("index 6")
    e.getMessage should include ("-0.1")

  it should "reject a stride-6 mesh" in:
    val legacy = TriangleMeshData(new Array[Float](18), Indices, LegacyVertexStride)
    val e = the [IllegalArgumentException] thrownBy withColours(legacy, Rgba)
    e.getMessage should include ("stride=6")

  it should "reject a mesh that is not stride 8" in:
    val e = the [IllegalArgumentException] thrownBy
      withColours(withAlpha(triangle8, 1f), Rgba)
    e.getMessage should include ("stride=9")

  it should "reject a colour array of the wrong length, naming expected and actual" in:
    val e = the [IllegalArgumentException] thrownBy withColours(triangle8, Array(1f, 1f, 1f))
    e.getMessage should include ("12 for 3 vertices")
    e.getMessage should include ("got 3")

  it should "reject a NaN or infinite value, naming its index" in:
    val nan = the [IllegalArgumentException] thrownBy
      withColours(triangle8, Rgba.updated(5, Float.NaN))
    nan.getMessage should include ("index 5")
    val inf = the [IllegalArgumentException] thrownBy
      withColours(triangle8, Rgba.updated(11, Float.PositiveInfinity))
    inf.getMessage should include ("index 11")

  it should "accept an empty mesh with no colours" in:
    val mesh = withColours(TriangleMeshData(Array.emptyFloatArray, Array.emptyIntArray, DefaultVertexStride), Array.emptyFloatArray)
    mesh.numVertices should be (0)
    mesh.vertexStride should be (VertexStrideWithColour)

  "merge" should "concatenate stride-12 meshes and offset the indices" in:
    val a = withColours(triangle8, Rgba)
    val b = withColours(triangle8, Array.fill(12)(0.25f))
    val merged = merge(Seq(a, b))
    merged.vertexStride should be (VertexStrideWithColour)
    merged.numVertices should be (6)
    merged.indices should be (Array(0, 1, 2, 3, 4, 5))
    merged.vertices.take(36) should be (a.vertices)
    merged.vertices.drop(36) should be (b.vertices)

  it should "reject a stride-12 mesh merged with a stride-8 mesh" in:
    an [IllegalArgumentException] should be thrownBy
      merge(Seq(withColours(triangle8, Rgba), triangle8))

  "expandAlongNormals" should "move positions of a stride-12 mesh and leave the colours alone" in:
    val mesh = withColours(triangle8, Rgba)
    val expanded = expandAlongNormals(mesh, 0.5f)
    expanded.vertexStride should be (VertexStrideWithColour)
    expanded.indices should be (mesh.indices)
    expanded.vertices.grouped(12).zip(mesh.vertices.grouped(12)).foreach { (after, before) =>
      after(0) should be (before(0))
      after(1) should be (before(1))
      after(2) should be (before(2) + 0.5f)
      after.drop(3).toSeq should be (before.drop(3).toSeq)
    }
