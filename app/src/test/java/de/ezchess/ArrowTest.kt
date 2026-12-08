package de.ezchess

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import javax.imageio.ImageIO

/** Arrows blended onto a clean board and removed again must not change what the reader sees. */
class ArrowTest {
    @Test
    fun unblendRestoresBoard() {
        val bi = ImageIO.read(File("src/test/resources/shots/m4_knight.png"))
        val px = IntArray(bi.width * bi.height); bi.getRGB(0, 0, bi.width, bi.height, px, 0, bi.width)
        val img = Img(px.copyOf(), bi.width, bi.height)
        val rect = BoardFinder.find(img)!!
        val arrows = listOf(
            Arrow(Chess.parseSq("d2"), Chess.parseSq("e4"), ArrowRaster.BEST),   // knight L
            Arrow(Chess.parseSq("c7"), Chess.parseSq("h2"), ArrowRaster.OPPONENT), // long diagonal
            Arrow(Chess.parseSq("e1"), Chess.parseSq("e8"), ArrowRaster.BEST),   // crosses the other
        )
        val layer = ArrowRaster.render(rect, true, arrows)!!
        val c = ArrowRaster.center(rect, Chess.parseSq("e4"), true)
        val mid = layer.argb[(c[1].toInt() - layer.oy - 20) * layer.w + c[0].toInt() - layer.ox]
        assertTrue("arrow pixels drawn", (mid ushr 24) > 100)

        val lib = File("src/main/assets/piece_library.txt").readText().split("===\n").filter { it.isNotBlank() }.map { TemplateSet.parse(it) }
        fun read(i: Img) = PieceReader(ArrayList(), lib).read(i, rect)
        val clean = read(img)!!
        ArrowRaster.blend(img, layer)
        val dirty = read(img)
        println("with arrows: ${dirty?.let { Chess.placementFen(it.board) + " conf " + it.confidence } ?: "unreadable"}")
        ArrowRaster.unblend(img, layer)
        var maxErr = 0
        for (i in px.indices) for (sh in intArrayOf(0, 8, 16)) maxErr = maxOf(maxErr, kotlin.math.abs(((px[i] shr sh) and 255) - ((img.px[i] shr sh) and 255)))
        val back = read(img)!!
        println("unblended:   ${Chess.placementFen(back.board)} conf ${back.confidence}  max pixel error $maxErr")
        assertEquals(Chess.placementFen(clean.board), Chess.placementFen(back.board))
        assertTrue(maxErr <= 3)
    }
}
