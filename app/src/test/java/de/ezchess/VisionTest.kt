package de.ezchess

import org.junit.Test
import java.io.File
import javax.imageio.ImageIO

/**
 * Runs board detection + piece reading on every screenshot in src/test/resources/shots.
 * A file named start*.png is used to learn the piece set first.
 * Prints the result; expected FENs can be put in <name>.fen next to the png.
 */
class VisionTest {
    private fun load(f: File): Img {
        val bi = ImageIO.read(f)
        val px = IntArray(bi.width * bi.height)
        bi.getRGB(0, 0, bi.width, bi.height, px, 0, bi.width)
        return Img(px, bi.width, bi.height)
    }

    @Test
    fun shots() {
        val dir = File("src/test/resources/shots")
        val files = dir.listFiles { f -> f.name.endsWith(".png") }!!.sortedBy { if (it.name.startsWith("start")) "0" + it.name else it.name }
        val libFile = File("src/main/assets/piece_library.txt")
        val lib = if (libFile.exists()) libFile.readText().split("===\n").filter { it.isNotBlank() }.map { TemplateSet.parse(it) } else emptyList()
        val reader = PieceReader(ArrayList(), lib)
        var fails = 0
        for (f in files) {
            val img = load(f)
            val t0 = System.nanoTime()
            val rect = BoardFinder.find(img)
            val t1 = System.nanoTime()
            if (rect == null) { println("${f.name}: no board (${(t1 - t0) / 1_000_000} ms)"); continue }
            val rec = reader.read(img, rect)
            val fen = rec?.let { Chess.placementFen(it.board) }
            println("${f.name}: rect=$rect score=${BoardFinder.score(img, rect.x, rect.y, rect.size, 0.06f)} " +
                "(${(t1 - t0) / 1_000_000} ms) fen=$fen whiteBottom=${rec?.whiteBottom} lastMoverWhite=${rec?.lastMoverWhite} conf=${rec?.confidence}")
            val exp = File(dir, f.name.replace(".png", ".fen"))
            if (exp.exists() && fen != exp.readLines()[0].trim()) { println("   MISMATCH expected ${exp.readLines()[0]}"); fails++ }
        }
        if (fails > 0) throw AssertionError("$fails mismatches")
    }
}
