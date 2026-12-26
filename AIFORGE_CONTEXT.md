# AIForge Custom Build Context

This branch (`aiforge-custom`) contains all customizations for the AIForge cube draft APK
for a Pixel 9 Pro XL. Hand this file to Claude Code on desktop or laptop as starting context.

## Where things live

- **GitHub:** fork `billyhewlett/forge`, branch `aiforge-custom` = source of truth. Upstream is
  `Card-Forge/forge` `master` (remote `origin` locally; the fork is remote `billyhewlett`).
- **Desktop checkout:** `E:\fl-aiforge-v2` (a git worktree of `E:\fl`). Its local branch is named
  `aiforge-booster-fix` for historical reasons but tracks/pushes `billyhewlett/aiforge-custom`.
  Other worktrees are stale — ignore: `E:\fl` (`master`, April) and `E:\fl-aiforge-merge`
  (`aiforge-custom-synced`, July, folded into aiforge-custom; has an old uncommitted rankings edit).
- **Laptop:** `C:\Users\billy\Documents\forge`. `git pull` before building there — an old checkout
  will push old cube files to the phone.
- **Keep one line of history: push after every change** (desktop and laptop), and on the other machine
  `git pull` (fast-forward) before building or merging. 2026-11-29: the desktop's last 10 commits
  were never pushed; the laptop merged upstream into the stale GitHub branch, built the phone from it
  (old cube, no replay fixes), and that merge also kept the fork's old copy of parts of
  `ChangeZoneAi` (dropping upstream's newer Ugin's Labyrinth / Intuition code). Fixed by redoing the
  upstream merge on the desktop branch and merging the laptop branch with `-s ours` plus a
  cherry-pick of its one real change (69c5fd9).
- **Inputs (not in git), desktop `C:\Users\billy\Downloads`:** CubeCobra exports `AIForge (N).dck`
  (highest N = newest), 17lands exports `card-ratings-YYYY-MM-DD.csv`.
- **Tools (in git), `forge-gui-android/tools/`:** `update_cube.py` (apply a CubeCobra export),
  `rerank.py` (build `AIForgeRankings.txt`), `cube_diff.py` (describe swaps for the changelog),
  plus `build-aiforge.ps1` one level up (build/deploy).
- **`CUBE_CHANGELOG.md`** (repo root): one entry per cube update, newest first.
- **Upstream PRs:** `UPSTREAM_PRS.md` (repo root) — each general fix isolated as `pr/<name>` in the
  worktree `E:\fl-upstream-prs` (cut from Card-Forge `master`), with PR text, review notes, tests,
  and what's on hold. Not pushed / not opened yet.
- **Desktop play (desktop PC): `E:\Forge-AIForge`** — `Forge (desktop UI).cmd` (classic Swing UI) and
  `Forge (phone-style UI).cmd` (forge-gui-mobile-dev, same UI as the phone). Its `res` is a
  **junction to `E:\fl-aiforge-v2\forge-gui\res`**, so cube/rankings/card-script changes in the repo
  apply on the next launch with no copying. The jars are copies, so rebuild them after Java
  changes or an upstream merge (code and `res` must come from the same commit — a version mismatch
  shows up as `INVALID PROPERTY ... Translation missing` in `%APPDATA%\Forge\forge.log`):
  `mvn -s .mvn/local-settings.xml -pl forge-gui-desktop,forge-gui-mobile-dev -am package -DskipTests -q`,
  then copy `forge-gui-desktop/target/*-jar-with-dependencies.jar` → `forge-gui-desktop.jar` and
  `forge-gui-mobile-dev/target/*-jar-with-dependencies.jar` → `forge-gui-mobile-dev.jar`.
  User data (decks, prefs) is in `%APPDATA%\Forge`, shared with the older installs
  (`Downloads\FORGE`, `OneDrive\Documents\FORGE`, `E:\FORGE` — stale stock builds, superseded).

---

## Workflow: cube changes (new CubeCobra export)

Run from the checkout root. The user either downloads the export into Downloads, or just says
the list at https://cubecobra.com/cube/list/AIForge is updated — then fetch it directly (public
cube, no login). The `primary=Elo` sort is required: the plain download is color-sorted, and the
rerank needs ELO order (worst first, same as the manual export):

```bash
curl -sSL -o AIForge-elo.dck "https://cubecobra.com/cube/download/forge/AIForge?primary=Elo&secondary=Unsorted&tertiary=Unsorted&quaternary=Unsorted&showother=false"
```

1. `python forge-gui-android/tools/update_cube.py "C:/Users/billy/Downloads/AIForge (N).dck"`
   - New cards get their **original-art printing** automatically (earliest core/expansion set,
     skipping Alpha/Beta/Unlimited); `--original-art "Card"` re-picks an existing card.
   - Takes the card list and order from the export; **keeps the repo's set code for every card
     already in the cube** (those printings were hand-fixed for art — Sol Ring 3ED, Thoughtseize LRW,
     original shocklands etc. — and the export silently reverts them). New cards get the export's
     printing. Never copy the export over `AIForge.dck` wholesale.
   - Prints adds/removes and any name with no `Name:` match in cardsfolder. (Since 2026-12-17
     the CubeCobra list has Karakas instead of its flavor name White Tower of Ecthelion, so none is
     expected.) For any: either add it
     to `FLAVOR_NAMES` in `rerank.py` or the card isn't in Forge yet (then update upstream first).
2. Rerank (next section) — the export's order *is* the ELO baseline, so always rerank after a cube
   change, using the same new export.
3. Describe the swaps: `python forge-gui-android/tools/cube_diff.py` (committed HEAD vs working
   tree; or `--from <rev> --to <rev>`). Prints `old card (#old rank) -> new card (#new rank), color
   type; similar to <existing card> (#rank)`. Pairs old->new by same colors, then same color group,
   then leftovers; "similar to" = an existing cube card in the same color group (single color /
   multicolor / colorless), same broad type preferred, nearest in the new rankings. Add the output
   as a new dated entry at the top of `CUBE_CHANGELOG.md` and in the commit message.
4. Deploy: `.\forge-gui-android\build-aiforge.ps1 -PushOnly`, commit, push.

## Workflow: new 17lands data

17lands export: card-ratings CSV with `ATA`/`ALSA` columns (pick order). The newest one —
typically "last 2 weeks" — is the most important.

```powershell
cd C:\Users\billy\Downloads
python E:\fl-aiforge-v2\forge-gui-android\tools\rerank.py "AIForge (N).dck" `
    card-ratings-<newest>.csv "card-ratings-2026-09-04 (1).csv" `
    E:\fl-aiforge-v2\forge-gui\res\draft\AIForgeRankings.txt
```

- Argument order: ELO baseline (the newest CubeCobra `.dck` export, read directly — it is
  ELO-ordered worst→best and the script reverses it), then 17lands CSVs **newest first**, then output.
- Priority per card: newest CSV with ATA/ALSA for it → older CSVs → otherwise it stays at its ELO
  position. Cards from different CSVs are sorted together (same pick-position scale).
- Only pass ATA/ALSA exports. Win-rate-only exports (e.g. `card-ratings-2026-08-12.csv`, GIH WR)
  are a different scale; the script refuses to mix them. Older CSVs that add no cards are harmless.
- The script prints how many cards came from each CSV and how many stayed at ELO — sanity-check
  it (2026-10-07: 245 from 10-07, 8 from 09-04, 32 at ELO), and eyeball the top ~20 (power/moxen).
- Then `.\forge-gui-android\build-aiforge.ps1 -PushOnly`, commit, push.

---

## Goal

Build a custom MTG Forge Android APK that supports a 285-card singleton cube draft
called "AIForge" with 6 players. The cube includes conspiracy cards (Advantageous
Proclamation, Backup Plan, Double Stroke) and custom cards (Gleemox).

---

## What's In This Branch

### New files (cube/draft config)
- `forge-gui/res/cube/AIForge.dck` — 285 cards in `[Main]` (conspiracies included), with set codes, UTF-8 LF
- `forge-gui/res/draft/AIForge.draft` — Singleton, 6 players, 3 packs of 15, CustomRankings
- `forge-gui/res/draft/AIForgeRankings.txt` — 285 entries, generated by `tools/rerank.py`
- AIForge is the only custom cube. The secondary AADoubleForge cube was removed 2026-10-07.

### Modified card scripts
- `forge-gui/res/cardsfolder/g/gleemox.txt` — removed `DeckLimit:0` ban
- `forge-gui/res/cardsfolder/e/entomb.txt`, `l/luminarch_aspirant.txt` — AI hints (see AI fixes)
- Booster Tutor uses the stock script; cube-pool behaviour is in Java (`GameRules.cubeCardPool`,
  `MakeCardEffect` Booster branch draws 15 random cards from the drafted cube's pool)

### AI fixes (2026-09-06)
- Flash: `FlashCheater` logic in `ChangeZoneAi.java` + phase restriction
- Double Stroke timing, Luminarch Aspirant main-phase casting (`SetStateAi.java`, card script)
- Entomb picks real graveyard targets (big creatures, Echo of Eons; never planeswalkers)

### AI fixes (2026-10-11) — tests: `forge-gui-desktop/.../ai/ability/AIForgeCardAiTest.java`
- **Double Stroke:** names the best cube-ranked instant/sorcery in its own deck, no counterspells
  (`AgendaLogic:BestCopyableSpellInComputerDeck`); if none, names nothing → conspiracy not used
  (was "Morphling"). Copy trigger has `AILogic$ Always` (AI declined every optional copy before).
- **Cube rankings in-game:** `HostedMatch.startMatch(..., cubeName)` loads the cube pool and the
  .draft's CustomRankings into `GameRules` (`getCubeDraftRanking(name)`) for in-game AI choices.
- **Entomb:** never Blightsteel (replacement, never in graveyard); Worldspine-style shufflers only
  with affordable instant reanimation (Necromancy; also Shallow Grave/Corpse Dance, which exile at the
  next end step, so only on our turn before attackers or in the opponent's end step —
  `ChangeZoneAi.temporaryReanimationWindowOpen`, also gating their normal casts). AI responds to the
  shuffle trigger with Necromancy (`ChangeZoneAi.isGraveyardShuffleTrigger`, AiController
  must-respond, PermanentAi MayFlashSac exception).
- **Skullclamp:** `AttachAi.chooseDiesForValueFodder` — equip onto own tokens/low-value creatures it
  kills, repeatedly.
- **Broadside Bombardiers:** `SpecialCardAi.BroadsideBombardiers` (`AILogic$ BroadsideBombardiers`):
  lethal → trade up → doomed fodder. Boast only works after it attacked, so the earliest use is the
  declare-attackers step (kill a blocker before blocks), not beginning of combat. Chosen fodder is
  passed to cost payment via `ComputerUtil.setPlannedSacrifice`.

### Desktop cursor scaling (phone-style UI on PC, 2026-10-11)
- The libGDX UI's custom 32px cursor ignored Windows display scaling and pointer size (tiny on the
  4K/200% desktop with pointer size 4). `GameLauncher.getSystemCursorScale()` (forge-gui-mobile-dev,
  Windows only) = AWT display scale × `HKCU\Control Panel\Cursors\CursorBaseSize`/32, passed to
  `Forge.setDesktopCursorScale()`; `Forge.newScaledCursor()` scales every cursor image. Prints
  `Cursor scale: ...` on startup. Android unaffected (setCursor returns early on mobile).

### Shared signing keystore
- `forge-gui-android/aiforge.keystore` — PKCS12, alias `androiddebugkey`, pass `android`
  Both laptop and desktop must sign with this file to allow `adb install -r` upgrades.

### PR #10292 — Lore Seeker surplus (cube-first booster logic)
- `forge-core/.../UnOpenedProduct.java` — added `getRemainingCards()`
- `forge-gui/.../BoosterDraft.java` — cubeProduct/cubeSurplus fields, addBooster() override
- `forge-gui/.../IBoosterDraft.java` — default `addBooster()` returning null

### PR #10291 — Cogwork Librarian UI
- `forge-gui/.../LimitedPlayer.java`:
  - `public boolean cogworkLibrarianActivatedByUI = false`
  - `hasCogworkLibrarianAvailable()` checks playerFlags
  - `handleCogworkLibrarian()` reads and resets the UI flag
  - Critical bug fix: `draftCard()` was returning `true` instead of `return passPack`
- `forge-gui-mobile/.../FDeckEditor.java`:
  - Shows "[Cogwork Librarian active]" in pack title caption
  - Adds "Pick + Cogwork Librarian" menu item only when `pack.size() > 1`
- `forge-gui/res/languages/en-US.properties` — added `lblUseCogworkLibrarian` key

### PR #10372 — Conspiracy cards in draft
- `forge-gui/.../CustomLimited.java` — merges all DeckSection values into cube pool
- `forge-gui/.../GauntletMini.java` — calls `pl.assignConspiracies()` before starting match

### AI drafting fix — `AI:RemoveDeck:All` suppression
- `forge-gui/.../CardRanker.java` line 101:
  ```java
  if (card.getRules().getAiHints().getRemAIDecks() && IBoosterDraft.CUSTOM_RANKINGS_FILE[0] == null) {
  ```
  Without this fix, any cube card with `AI:RemoveDeck:All` in its card script gets a -20
  draft score penalty that overrides custom rankings. Flash (ranked #54) was picked lower
  than blue cards ranked #100+ because of this flag. The fix skips the penalty when a
  custom rankings file is active.

### Android build
- `forge-gui-android/pom.xml` — `skip-d8` profile disables D8 mojo for Windows build
- `.mvn/jvm.config` — `--add-opens` for Java 22 APK signing

---

## Updating to latest upstream Forge (new cards)

**Do this on every cube update** (user's standing instruction): fetch + merge Card-Forge `master`,
resolve, run the `forge.ai` tests + `DraftReplayTest`, then a FULL build/deploy (not `-PushOnly`) and
rebuild the desktop jars into `E:\Forge-AIForge`.

2026-11-06 merge (400 commits): conflicts were the expected ones (Commander Draft call sites +
`CEditorDraftingProcess` tag, imports, `CardRanker` now `CardAiHints.isRemovedFromAiDecks(...)` + our
custom-rankings condition). Upstream added "Flat Monte Carlo" AI and a test
(`FlatMonteCarloVintageMetaTest`) asserting Flash is `AI:RemoveDeck:All`; our fork keeps Flash as
`RemoveDeck:Random` (FlashCheater AI), so that test's Flash expectation is removed in the fork with a
comment. Upstream's `forge.gamemodes.replay` (ReplaySession) is *game* replay, unrelated to our draft replay.

Previously done 2026-10-07: `git fetch origin && git merge origin/master` (origin = Card-Forge/forge,
billyhewlett = the fork, branch `aiforge-custom`). Expect conflicts only in our touched Java files
(last time: `MakeCardEffect.java`, `HostedMatch.java`). Then run the full script below — it
replaces the phone's whole `res/` so new cards, new editions and our cube files land together.

## Build Pipeline (Windows)

Use the script: `forge-gui-android/build-aiforge.ps1`. Paths default to the script's own
checkout, `$env:ANDROID_HOME` (desktop: `C:\Android`) and `$env:JAVA_HOME` (desktop falls back
to `C:\Program Files\Java\jdk-22`); override with `-Forge/-Sdk/-Jdk`. No junctions needed on the
desktop (`E:\fl-aiforge-v2`).

```powershell
.\forge-gui-android\build-aiforge.ps1           # full build + install + full res/ push
.\forge-gui-android\build-aiforge.ps1 -ResOnly  # re-push the whole res/ only
.\forge-gui-android\build-aiforge.ps1 -PushOnly # just cube/draft/rankings + cardsfolder.zip
```

Do not wrap the script call in `*>&1` / `2>&1` under Windows PowerShell 5.1: adb's normal stderr
output then becomes a terminating error (`NativeCommandError`) even though adb succeeded.

**Why the full res/ push matters:** on launch the app compares `Forge/version.txt` with the
APK's `versionName`. When they differ (any upstream version bump, e.g. 2.0.15 -> 2.0.16) it
downloads the *stock* nightly `assets.zip`, which overwrites `res/` — wiping AIForge.dck/.draft/
rankings and our card scripts. `Push-Res` builds `res/` from this checkout (same layout as the
pom's `android-release-packaging`: plain files + `res/cardsfolder/cardsfolder.zip` + `res/build.txt`),
unzips it on the device, keeps the previous copy as `Forge/res.old/`, and writes `version.txt`
= installed `versionName`, so no download prompt appears.

### Manual steps if the script isn't working

**Prerequisites (short-path junctions — cmd.exe 8191-char limit workaround)**
```powershell
New-Item -ItemType Junction -Path C:\f   -Target C:\Users\billy\Documents\forge
New-Item -ItemType Junction -Path C:\sdk -Target C:\Users\billy\AppData\Local\Android\Sdk
New-Item -ItemType Junction -Path C:\jdk -Target "C:\Program Files\Eclipse Adoptium\jdk-..."
```

**Step 1 — Maven**
```powershell
mvn -f C:\f\pom.xml -pl forge-gui-android -am package -P android-debug,skip-d8 -DskipTests
```
Produces `target/*_obfuscated.jar` (~19.5 MB fat-jar) and a base APK shell.

**Step 2 — D8**
```powershell
$d8 = @("--release","--min-api","26","--lib","C:\sdk\platforms\android-35\android.jar",
        "--output","C:\f\forge-gui-android\target",
        "C:\f\forge-gui-android\target\forge-android-2.0.14-SNAPSHOT-07.19_obfuscated.jar")
& C:\jdk\bin\java.exe -cp C:\sdk\build-tools\35.0.0\lib\d8.jar com.android.tools.r8.D8 @d8
```

**Step 3 — Inject DEX**
```powershell
cd C:\f\forge-gui-android\target
Copy-Item forge-android-*.apk forge-android-aiforge.apk
& C:\jdk\bin\jar.exe uf forge-android-aiforge.apk classes.dex classes2.dex
```

**Step 4 — Sign**
```powershell
& C:\jdk\bin\java.exe -jar C:\Users\billy\Documents\forge\forge-gui-android\tools\uber-apk-signer.jar `
    --apks forge-android-aiforge.apk `
    --ks C:\Users\billy\Documents\forge\forge-gui-android\aiforge.keystore `
    --ksAlias androiddebugkey --ksPass android --ksKeyPass android
```

**Step 5 — Install**
```powershell
adb install -r forge-android-aiforge-aligned-debugSigned.apk
```

**Step 6 — Push data files**

**IMPORTANT (found 2026-08-15, cost an entire debugging session):** Forge Android reads
`.dck`/`.draft`/rankings/`cardsfolder` files **only** from the OBB bundle path
(`/sdcard/Android/obb/<pkg>/Forge/res/...`), never from `/sdcard/Android/data/<pkg>/files/...`.
`ForgeConstants.DECK_CUBE_DIR`, `DRAFT_DIR`, and `CARD_DATA_DIR` are all built from `RES_DIR`,
which on Android resolves to the OBB path (confirmed via `Forge.java` — `assetDir0` passed in
at app start literally *is* the OBB directory). Pushing to `data/.../files/...` (the old
version of this step, below for reference) silently writes to a path the app never reads for
these file types — any fix pushed that way appears to do nothing, no error, no warning. This
was mistaken for caching bugs, preference bugs, and lost git history multiple times before the
real cause was found. The only path constant that legitimately lives under `data/.../files/` is
device preferences (`forge.preferences`), which is why that mechanism always worked correctly.

```powershell
$b = "/sdcard/Android/obb/forge.app/Forge/res"
adb push forge-gui/res/draft/AIForge.draft             $b/draft/AIForge.draft
adb push forge-gui/res/draft/AIForgeRankings.txt       $b/draft/AIForgeRankings.txt
adb push forge-gui/res/cube/AIForge.dck                $b/cube/AIForge.dck
# card scripts live in $b/cardsfolder/cardsfolder.zip — rebuild it from the whole repo cardsfolder
# with `jar cMf cardsfolder.zip -C forge-gui/res/cardsfolder .` and push that (see Push-Data)
```

Always force-stop the app after pushing (`adb shell am force-stop <pkg>`) — a background/foreground
cycle alone does not guarantee a re-read of these files.

<details>
<summary>Old (wrong) path — kept for reference only, do not use</summary>

```powershell
$b = "/sdcard/Android/data/forge.app/files"
adb push forge-gui/res/draft/AIForge.draft             $b/draft/AIForge.draft
adb push forge-gui/res/draft/AIForgeRankings.txt       $b/draft/AIForgeRankings.txt
adb push forge-gui/res/cube/AIForge.dck                $b/cube/AIForge.dck
adb push forge-gui/res/cardsfolder/g/gleemox.txt       $b/cardsfolder/g/gleemox.txt
adb push forge-gui/res/cardsfolder/b/booster_tutor.txt $b/cardsfolder/b/booster_tutor.txt
```
</details>

---

## Build Gotchas (hard-won lessons)

### 1. Maven profiles: BOTH are required
- `-P android-debug,skip-d8` — both profiles must be present
- Without `android-debug`: produces only a small module JAR (~112KB), no APK
- Without `skip-d8`: Maven's D8 mojo runs (fails or produces stale DEX on Windows)

### 2. D8 must run on the fat-jar, not the module jar
- Correct input: `*_obfuscated.jar` (~19.5 MB — ProGuard fat-jar with all dependencies)
- Wrong input: `forge-android-*.jar` without `_obfuscated` suffix (~112 KB module-only jar)
- With the wrong jar: `classes.dex` is ~98KB. App loads but crashes immediately at startup.

### 3. Use `android-35`, not `android-34`
- `C:\sdk\platforms\android-35\android.jar` exists
- `C:\sdk\platforms\android-34\android.jar` does NOT exist on this machine

### 4. Use `jar uf` for DEX injection, NOT .NET ZipFile
- `.NET System.IO.Compression.ZipFile` / `Compress-Archive` corrupts ZIP extra-field headers
- zipalign needs these headers to pad entries to 4-byte alignment
- Symptom 1: `INSTALL_FAILED_CONTAINER_ERROR: Failed to extract native libraries, res=-18`
- Symptom 2: `Targeting R+ requires resources.arsc stored uncompressed and aligned on 4-byte boundary`
- Fix: run `jar uf base.apk classes.dex classes2.dex` from the target/ directory (JDK jar tool)

### 5. Signing key compatibility
- If the device has an APK signed with a different keystore than what you're using now,
  `adb install -r` fails with `INSTALL_FAILED_UPDATE_INCOMPATIBLE`
- Fix: `adb uninstall forge.app` (data in `/sdcard/Android/data/forge.app/` is preserved),
  then `adb install` the new APK
- Prevention: both laptop and desktop use `aiforge.keystore` from this branch

### 6. uber-apk-signer doesn't follow Windows junctions
- Running it via `C:\f\forge-gui-android\tools\uber-apk-signer.jar` fails
- Use the real path: `C:\Users\billy\Documents\forge\forge-gui-android\tools\uber-apk-signer.jar`

### 7. `--no-incremental` flag for ADB debugging
- If install fails with a cryptic error, add `--no-incremental` to `adb install`
- Incremental install can mask the true error with a different one

### 8. Flavor-named cube cards silently get a 0/unpickable rating
- A card added to `AIForge.dck` under a flavor name (needed there so Forge picks the
  right printing/art, e.g. LTC's "White Tower of Ecthelion" for the real card
  "Karakas") will draft fine but always show up with a broken/near-zero rating.
- Root cause: `card.getName()` in Java always returns the true Oracle `Name:` from
  the card's script, never the flavor name — so a rankings entry written under the
  flavor name never matches at lookup time (`CardRanker.getRawScore()` falls through
  to `SCORE_UNPICKABLE`).
- Detection: for every cube card name, check it has a direct `Name:` match somewhere
  under `forge-gui/res/cardsfolder/` — no match means it's either a flavor name or an
  unimplemented card.
- Fix: `forge-gui-android/tools/rerank.py` has a `FLAVOR_NAMES` dict at the top (key = name as
  it appears in the CubeCobra `.dck` export, value = the card's real `Name:`) that
  translates automatically for both 17lands matching and the final rankings output.
  Add new entries there as they're discovered — this will keep happening as the cube
  gets more cards from Commander/Secret Lair products with reskinned reprints.
  `tools/update_cube.py` runs this detection automatically.

### 9. Windows PowerShell 5.1 + adb stderr
- With `$ErrorActionPreference = "Stop"`, any `2>&1` on an adb call (or `*>&1` around the whole
  script) turns adb's normal stderr progress text into a terminating `NativeCommandError`, so the
  script dies even though the push/install succeeded. Don't redirect adb's stderr.

---

## Shared Keystore Setup (for desktop)

The keystore is committed at `forge-gui-android/aiforge.keystore`.
- Format: PKCS12
- Alias: `androiddebugkey`
- Store password: `android`
- Key password: `android`

To verify on a new machine:
```powershell
& C:\jdk\bin\keytool.exe -list -v -keystore forge-gui-android\aiforge.keystore -storepass android
```
Expected alias: `androiddebugkey`. If SHA-256 matches the device's installed APK, you can
use `adb install -r` directly. If it doesn't match, uninstall first.

---

## Known Issues / Pending Work

### Booster Tutor — DONE
Draws 15 random cards from the drafted cube's pool (`GameRules.cubeCardPool`). The old
Spellbook workaround is gone.

### Cube cards with `AI:RemoveDeck:All` (post-fix still worth verifying)
The CardRanker fix suppresses the -20 penalty during custom drafts. However, these cards
may still have other AI behavior issues (the flag affects gameplay AI, not just drafting).
Known affected cards in the cube include Flash and Mystic Confluence.
To find all affected cube cards:
```powershell
# Search for AI:RemoveDeck:All in cards that appear in AIForge.dck
grep -r "AI:RemoveDeck:All" forge-gui/res/cardsfolder/ | grep -f <(cut -d' ' -f2 forge-gui/res/cube/AIForge.dck | tr '[:upper:]' '[:lower:]' | sed 's/ /_/g')
```

### Per-card gameplay AI (whack-a-mole)
Flash, Double Stroke, Luminarch Aspirant and Entomb are fixed (see AI fixes above). Other cube
cards with `AI:RemoveDeck:All` may still be drafted but played badly.

### Conspiracy cards (believed working, low sample rate)
- Only 3/285 cards (~1%) — statistically rare to see them drafted

### Oracle of the Alpha
- Not yet implemented (requires showing 9 power cards for selection)

---

## Card Rankings Summary
- Generated by `tools/rerank.py` — see "Workflow: new 17lands data" above. Last run 2026-10-07:
  baseline `AIForge (4).dck`, CSVs `card-ratings-2026-10-07.csv` (last 2 weeks) then
  `card-ratings-2026-09-04 (1).csv`.
- `setSizes.get("CUSTOM")` = 285 (max rank in AIForgeRankings.txt)
- `ReadDraftRankings.getRanking()` returns `rank / maxRank` as float 0–1
- `CardRanker.getRawScore()` converts to 0–100: `100 - (100 * rkg)`
- Non-custom cards found in the custom rankings file get `rkg /= 2` boost (half the penalty)
- A cube card missing from the rankings gets SCORE_UNPICKABLE (-100) and the AI never picks it —
  every cube card must have an entry (rerank.py guarantees this when run on the current export).
- Strip accents when looking up card names: Lórien Revealed → Lorien Revealed (line 78 ReadDraftRankings)

---

## AIForge.dck structure
```
[metadata]
name=AIForge
[Main]
1 Outland Liberator|DBL
... (285 cards incl. the 3 conspiracies, CubeCobra ELO order worst -> best)
1 Black Lotus|30A
```
File must be UTF-8 no-BOM with LF line endings (not CRLF).
