package de.ezchess

/**
 * Minimal chess model: just enough to build a valid FEN from a recognised board.
 * Squares are 0..63, index = rank * 8 + file (a1 = 0, h8 = 63).
 * Pieces are FEN chars ('P','n',...) or '.' for empty.
 */
object Chess {
    const val EMPTY = '.'

    val START: CharArray = run {
        val b = CharArray(64) { EMPTY }
        val back = "RNBQKBNR"
        for (f in 0 until 8) {
            b[f] = back[f]; b[8 + f] = 'P'
            b[48 + f] = 'p'; b[56 + f] = back[f].lowercaseChar()
        }
        b
    }

    fun isWhite(p: Char) = p != EMPTY && p.isUpperCase()
    fun isBlack(p: Char) = p != EMPTY && p.isLowerCase()
    fun sq(file: Int, rank: Int) = rank * 8 + file
    fun name(s: Int) = "" + ('a' + s % 8) + ('1' + s / 8)
    fun parseSq(n: String) = sq(n[0] - 'a', n[1] - '1')

    fun placementFen(b: CharArray): String {
        val sb = StringBuilder()
        for (r in 7 downTo 0) {
            var empty = 0
            for (f in 0 until 8) {
                val p = b[sq(f, r)]
                if (p == EMPTY) empty++ else {
                    if (empty > 0) { sb.append(empty); empty = 0 }
                    sb.append(p)
                }
            }
            if (empty > 0) sb.append(empty)
            if (r > 0) sb.append('/')
        }
        return sb.toString()
    }

    private val KNIGHT = arrayOf(intArrayOf(1, 2), intArrayOf(2, 1), intArrayOf(-1, 2), intArrayOf(-2, 1),
        intArrayOf(1, -2), intArrayOf(2, -1), intArrayOf(-1, -2), intArrayOf(-2, -1))
    private val KING = arrayOf(intArrayOf(1, 0), intArrayOf(-1, 0), intArrayOf(0, 1), intArrayOf(0, -1),
        intArrayOf(1, 1), intArrayOf(1, -1), intArrayOf(-1, 1), intArrayOf(-1, -1))
    private val ROOK_DIRS = arrayOf(intArrayOf(1, 0), intArrayOf(-1, 0), intArrayOf(0, 1), intArrayOf(0, -1))
    private val BISHOP_DIRS = arrayOf(intArrayOf(1, 1), intArrayOf(1, -1), intArrayOf(-1, 1), intArrayOf(-1, -1))

    /** Is square [s] attacked by side [white]? */
    fun attacked(b: CharArray, s: Int, white: Boolean): Boolean {
        val f = s % 8; val r = s / 8
        fun at(ff: Int, rr: Int): Char = if (ff in 0..7 && rr in 0..7) b[sq(ff, rr)] else '#'
        fun own(c: Char) = if (white) c.uppercaseChar() else c.lowercaseChar()
        val pr = if (white) r - 1 else r + 1
        if (at(f - 1, pr) == own('p') || at(f + 1, pr) == own('p')) return true
        for (d in KNIGHT) if (at(f + d[0], r + d[1]) == own('n')) return true
        for (d in KING) if (at(f + d[0], r + d[1]) == own('k')) return true
        for ((dirs, a, q) in listOf(Triple(ROOK_DIRS, own('r'), own('q')), Triple(BISHOP_DIRS, own('b'), own('q')))) {
            for (d in dirs) {
                var ff = f + d[0]; var rr = r + d[1]
                while (ff in 0..7 && rr in 0..7) {
                    val p = b[sq(ff, rr)]
                    if (p != EMPTY) { if (p == a || p == q) return true; break }
                    ff += d[0]; rr += d[1]
                }
            }
        }
        return false
    }

    fun inCheck(b: CharArray, white: Boolean): Boolean {
        val k = b.indexOf(if (white) 'K' else 'k')
        return k >= 0 && attacked(b, k, !white)
    }

    /** Basic sanity: Stockfish crashes on some illegal positions, so reject them. */
    fun plausible(b: CharArray): Boolean {
        if (b.count { it == 'K' } != 1 || b.count { it == 'k' } != 1) return false
        for (f in 0 until 8) {
            val a = b[sq(f, 0)]; val h = b[sq(f, 7)]
            if (a == 'P' || a == 'p' || h == 'P' || h == 'p') return false
        }
        if (b.count { isWhite(it) } > 16 || b.count { isBlack(it) } > 16) return false
        // promotions: extra pieces beyond the starting set need missing pawns
        for (white in listOf(true, false)) {
            fun n(c: Char) = b.count { it == (if (white) c else c.lowercaseChar()) }
            val extra = maxOf(0, n('Q') - 1) + maxOf(0, n('R') - 2) + maxOf(0, n('B') - 2) + maxOf(0, n('N') - 2)
            if (n('P') + extra > 8) return false
        }
        return true
    }
}

/**
 * Tracks the game across screenshots: infers side to move from what changed,
 * castling rights from kings/rooks that have left their squares, and en passant.
 */
class GameTracker {
    var board: CharArray? = null; private set
    var whiteToMove = true
    private val moved = HashSet<Int>()          // squares whose original piece has moved (castling)
    private var ep = -1
    /** Set when the side to move could not be inferred from a move (a guess). */
    var stmGuessed = false; private set

    fun reset() { board = null; moved.clear(); ep = -1 }

    /**
     * Feed a newly recognised board. Returns true if the position changed.
     * [userIsWhite] is used as the guess for side to move when nothing better is known.
     */
    fun update(nb: CharArray, userIsWhite: Boolean, lastMoverWhite: Boolean? = null): Boolean {
        val old = board
        if (old != null && old.contentEquals(nb)) return false
        ep = -1
        if (nb.contentEquals(Chess.START)) {
            moved.clear(); whiteToMove = true; stmGuessed = false
        } else if (old == null) {
            whiteToMove = userIsWhite; stmGuessed = true
        } else {
            // Squares that changed and are now occupied tell us who moved.
            var w = 0; var bl = 0
            val changed = (0 until 64).filter { old[it] != nb[it] }
            for (s in changed) {
                moved.add(s)
                if (Chess.isWhite(nb[s])) w++ else if (Chess.isBlack(nb[s])) bl++
            }
            if (w > 0 && bl == 0) { whiteToMove = false; stmGuessed = false }
            else if (bl > 0 && w == 0) { whiteToMove = true; stmGuessed = false }
            else if (changed.size > 6) { moved.clear(); whiteToMove = userIsWhite; stmGuessed = true }
            // pawn double push -> en passant square
            if (changed.size == 2) {
                val to = changed.firstOrNull { nb[it] == 'P' || nb[it] == 'p' }
                val from = changed.firstOrNull { nb[it] == Chess.EMPTY }
                if (to != null && from != null && to % 8 == from % 8 && kotlin.math.abs(to / 8 - from / 8) == 2 &&
                    old[from] == nb[to]) ep = (to + from) / 2
            }
        }
        if (lastMoverWhite != null && !nb.contentEquals(Chess.START)) { whiteToMove = !lastMoverWhite; stmGuessed = false }
        board = nb.copyOf()
        // The side that is NOT to move can never be in check: flip if needed.
        if (Chess.inCheck(nb, !whiteToMove) && !Chess.inCheck(nb, whiteToMove)) whiteToMove = !whiteToMove
        return true
    }

    fun flipSide() { whiteToMove = !whiteToMove; ep = -1; stmGuessed = false }

    fun fen(): String? {
        val b = board ?: return null
        if (!Chess.plausible(b)) return null
        if (Chess.inCheck(b, !whiteToMove)) return null
        val sb = StringBuilder()
        fun can(k: Int, r: Int, kc: Char, rc: Char) =
            b[k] == kc && b[r] == rc && k !in moved && r !in moved
        if (can(4, 7, 'K', 'R')) sb.append('K')
        if (can(4, 0, 'K', 'R')) sb.append('Q')
        if (can(60, 63, 'k', 'r')) sb.append('k')
        if (can(60, 56, 'k', 'r')) sb.append('q')
        val castle = if (sb.isEmpty()) "-" else sb.toString()
        val epS = if (ep >= 0 && (ep / 8 == 2) == whiteToMove.not()) Chess.name(ep) else "-"
        return "${Chess.placementFen(b)} ${if (whiteToMove) 'w' else 'b'} $castle $epS 0 1"
    }
}
