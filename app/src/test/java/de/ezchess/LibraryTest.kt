package de.ezchess

import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File
import javax.imageio.ImageIO

/**
 * Builds the shipped piece library (assets/piece_library.txt) from starting-position images
 * and measures how well the reader does on many board themes / piece sets without calibration.
 *
 * Needs the images from tools/fetch_lichess_boards.py (build/lichess-data); skipped otherwise.
 */
class LibraryTest {
    private val data = File("../build/lichess-data")
    private val libFile = File("src/main/assets/piece_library.txt")

    private fun load(f: File): Img {
        val bi = ImageIO.read(f)
        val px = IntArray(bi.width * bi.height)
        bi.getRGB(0, 0, bi.width, bi.height, px, 0, bi.width)
        return Img(px, bi.width, bi.height)
    }

    @Test
    fun buildLibraryAndMeasure() {
        assumeTrue("run tools/fetch_lichess_boards.py first", File(data, "start").isDirectory)
        val starts = listOf(File("src/test/resources/shots/start_chesscom.png")) +
            File(data, "start").listFiles { f -> f.name.endsWith(".png") }!!.sortedBy { it.name }
        val lib = ArrayList<TemplateSet>()
        for (f in starts) {
            val img = load(f)
            val rect = BoardFinder.find(img)
            val set = rect?.let { PieceReader(ArrayList()).setFromStart(img, it) }
            if (set == null) { println("could not learn ${f.name} (rect=$rect)"); continue }
            lib.add(set)
        }
        libFile.writeText(lib.joinToString("===\n") { it.serialize() })
        println("library: ${lib.size} piece sets -> $libFile")

        val reader = PieceReader(ArrayList(), lib)
        var total = 0; var exact = 0; var found = 0; var sqWrong = 0
        val tests = File(data, "test").listFiles { f -> f.name.endsWith(".png") }!!.sortedBy { it.name } +
            File("src/test/resources/shots").listFiles { f -> f.name.matches(Regex("m\\d.*\\.png")) }!!.sorted()
        for (f in tests) {
            val exp = File(f.path.replace(".png", ".fen")).readLines()
            total++
            val img = load(f)
            val rect = BoardFinder.find(img)
            if (rect == null) { println("MISS  ${f.name}: no board"); continue }
            found++
            val rec = reader.read(img, rect)
            val fen = rec?.let { Chess.placementFen(it.board) }
            val wrong = if (rec == null) 64 else diff(fen!!, exp[0])
            sqWrong += wrong
            val orientOk = exp.size < 2 || rec == null || rec.whiteBottom == (exp[1] == "white")
            if (wrong == 0 && orientOk) exact++
            println("${if (wrong == 0 && orientOk) "ok   " else "WRONG"} ${f.name}: $wrong squares wrong, conf=${rec?.confidence}" +
                (if (wrong > 0) "\n      got $fen\n      exp ${exp[0]}" else "") + (if (!orientOk) " orientation!" else ""))
        }
        println("RESULT boards found $found/$total, exact $exact/$total, wrong squares $sqWrong")
    }

    private fun expand(fen: String): String = fen.split("/").joinToString("") { r -> r.map { c -> if (c.isDigit()) ".".repeat(c - '0') else "$c" }.joinToString("") }
    private fun diff(a: String, b: String): Int { val x = expand(a); val y = expand(b); return x.indices.count { x[it] != y[it] } }
}
