# Getting ezchess into F-Droid

F-Droid builds every app itself from source, so there's no "upload" button. Instead:

1. Fork https://gitlab.com/fdroid/fdroiddata
2. Copy `de.ezchess.yml` from this folder to `metadata/de.ezchess.yml` in your fork
3. Check it locally if you can: `fdroid readmeta && fdroid lint de.ezchess && fdroid build -v -l de.ezchess`
4. Open a merge request. The reviewers usually reply within a few weeks

The store texts and changelogs come from `fastlane/metadata/android/` in this repo.

One thing reviewers may ask about: `tools/build_stockfish.sh` downloads Stockfish's neural network
(`nn-*.nnue`) from tests.stockfishchess.org during the build. It's data, not code, and it's GPLv3 like
Stockfish, but if they want it pinned, add its sha256 check to the script.
