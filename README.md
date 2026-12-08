# ezchess

A tiny Android app that puts Stockfish on top of whatever chess app you have open.

I got tired of typing every move of a game into an engine just to see where I went wrong. So ezchess does it for you: it looks at your screen, finds the board, works out the position and draws arrows for the best moves. No copying PGNs, no setting up positions by hand.

- **Green arrow:** the best move for you
- **Red arrow:** the move your opponent will probably play

It's a small floating knight button. Tap it to pause, drag it around, long-press it to stop.

## How it works

No magic, and no internet connection needed. Everything happens on your phone:

1. **Screen capture.** Android's normal screen-recording permission (the same thing screen recorders use) gives ezchess a few frames per second.
2. **Finding the board.** It looks for an 8×8 checkerboard anywhere on the screen, then snaps exactly onto the grid lines.
3. **Reading the pieces.** Each square gets cut out, the background removed, and the piece shape compared against a library of piece sets. If you open a new game (starting position), ezchess learns your exact piece style on the spot.
4. **Whose turn is it?** It's worked out from the last-move highlights most apps draw, or by comparing with the previous position. If it ever gets it wrong, tap the little score pill to flip it.
5. **Stockfish** (the real one, compiled for ARM64) thinks for a few seconds, and the arrows show up.

The arrows never get in the way of the reading: ezchess knows exactly which pixels it drew, so it can subtract them from the screenshot again instead of hiding them. That's why nothing flickers.

## Fair play (please read)

ezchess is for **analysis, puzzles, studying and playing against bots**. Don't use it in games against real people. That's cheating, it ruins the game for someone else, and every chess site will close your account for it.

For what it's worth, chess.com's live-game screen is protected from screen capture (`FLAG_SECURE`), so ezchess only sees a black screen there anyway.

## Building it

You need the Android SDK + NDK (r27 works) and JDK 17+.

```bash
# 1. compile Stockfish for arm64 and fetch its neural network (~100 MB)
./tools/build_stockfish.sh

# 2. build the app
./gradlew assembleDebug
```

`tools/build_stockfish.sh` needs to know where your NDK is: set `NDK` (or `ANDROID_NDK_HOME`) first, e.g. `NDK=~/Android/Sdk/ndk/27.2.12479018 ./tools/build_stockfish.sh`. It works on Linux, macOS and Windows (Git Bash). The APK ends up in `app/build/outputs/apk/debug/`.

Run the vision tests with `./gradlew testDebugUnitTest`. They read real screenshots from `app/src/test/resources/shots` and check that every position comes out right.

## Teaching it more boards

The built-in piece library (`app/src/main/assets/piece_library.txt`) is generated, not hand-made:

```bash
# render every lichess piece set + board theme (needs node with @resvg/resvg-js, see the script)
node tools/render_lichess_assets.mjs
# compose starting positions and 120 random test positions on phone-sized screenshots
python tools/compose_boards.py
# learn the library from the starting positions and measure accuracy on the test boards
./gradlew testDebugUnitTest --tests de.ezchess.LibraryTest
```

Right now it finds the board in 124 of 124 test screenshots. Most of the remaining misreads are on heavily textured boards with a piece set it has never seen on that board, and those go away once ezchess sees a starting position and learns the set.

## Status

It's a hobby project and it works well for me, but it's young:

- tested on a Samsung Galaxy (Android 16), portrait mode only
- works with chess.com and lichess, including the textured lichess boards (wood, marble, metal…) and almost all lichess piece sets
- best with flat 2D boards; 3D boards and photos of real boards won't work
- arm64 phones only

Bug reports with a screenshot are super welcome. A screenshot of a board ezchess misreads is the most useful thing you can send me.

## Credits & license

- [Stockfish](https://stockfishchess.org): the engine, GPLv3. Huge thanks to everyone who works on it.
- The built-in piece templates are small shape features measured from the piece sets on [lichess.org](https://lichess.org) and chess.com's default set. No piece images ship with the app.

ezchess is licensed under the **GNU GPL v3**, the same as Stockfish (see [LICENSE](LICENSE)).
