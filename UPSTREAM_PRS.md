# Upstream PR plan (Card-Forge/forge)

Prepared 2026-10-12 against upstream `master` @ `3a025afacf8`. Each change is isolated on its
own local branch in the worktree **`E:\fl-upstream-prs`** (a worktree of `E:\fl`), cut from
current upstream `master`. Nothing has been pushed to GitHub or opened as a PR.

To open one: `git -C E:\fl-upstream-prs push billyhewlett pr/<name>`, then open a PR from
`billyhewlett:pr/<name>` into `Card-Forge:master` and paste the description below.

All branches together were merged onto current `master` and checked: the build passes
(checkstyle included) and all 405 `forge.ai` tests pass, 22 of which are new.

## Overview

| # | Branch | What | Status |
|---|--------|------|--------|
| 1 | `pr/draft-pick-return-value` | Extra draft pick lost after a draft-action card (1-line bug fix) | **Ready**, open first |
| 2 | `pr/draft-custom-rankings-ai-hints` | Custom cube rankings override the AI:RemoveDeck draft penalty | **Ready** |
| 3 | `pr/luminarch-aspirant-main1` | Luminarch Aspirant cast before combat | **Ready** |
| 4 | `pr/ai-double-stroke` | Double Stroke names a spell it plays and actually copies | **Ready** |
| 5 | `pr/ai-skullclamp` | Skullclamp equips cheap creatures it kills, to draw | **Ready** |
| 6 | `pr/ai-broadside-bombardiers` | Broadside Bombardiers sacrifices for lethal or up-trades | **Ready** |
| 7 | `pr/ai-entomb-reanimation` | Entomb vs Blightsteel/Worldspine; reanimate in response; Shallow Grave timing | **Ready** |
| 8 | `pr/draft-lore-seeker-cube` | Lore Seeker adds a cube-surplus booster (redo of closed #10292) | **Ready** |
| 9 | `pr/cube-booster-tutor` | Booster Tutor opens its pack from the cube in cube-draft games | **Ready**, may get design pushback |
| 10 | `pr/cube-rankings-ingame-ai` | Cube draft rankings available to in-game AI (Double Stroke uses them) | **Wait**: stacked on #4 and #9 |
| 11 | `pr/desktop-mobile-cursor-scale` | PC phone-style UI: cursor scales with display scaling and pointer size | **Ready** |
| 12 | `pr/gleemox-limited-legal` | Gleemox's self-ban text doesn't ban it (CR 113.6n); playable in Limited/cube | **Ready** |
| — | (not branched) | Flash "FlashCheater" AI | **Wait**: needs rework |
| — | (not branched) | Candelabra of Tawnos AI | **Wait**: unverified, needs rework |
| — | (not branched) | Cogwork Librarian draft button (closed #10291) | **Wait**: needs desktop UI + prompt fallback |

**How the PRs relate:**
- **Merge conflict:** #8 and #9 each add a one-line default method at the same spot in
  `IBoosterDraft`. Whichever merges second needs a trivial conflict resolution that keeps both lines.
- **Stacked PR:** #10 is built on #4 and #9 and contains their commits. Open it only after both are
  merged, or rebase it then.
- Everything else is independent.

**Overlap with current Forge source:**
- **Commander Draft (#10779, merged 2026-10-11):** it touches the same draft-to-match code as #9
  (`CEditorDraftingProcess`, `CSubmenuDraft`, `GauntletMini`). #9 is resolved to keep Commander
  Draft's tag and variant set, and to pass the cube name as well.
- **Mobile Commander Draft gap (upstream, not ours):** mobile `LoadDraftScreen` still starts every
  draft game as plain `GameType.Draft`. #9 only adds the cube name there.
- **Nothing else overlaps.** No upstream commit since our last merge touches the AI files these PRs
  change in a way that matters. `ChangeZoneAi` and `AiController` changed nearby, and the patches
  applied cleanly. Upstream still has the `draftCard` return bug (#1).

**Personal changes (don't upstream):**
- **AIForge's own files:** the cube, draft and rankings files, `AIFORGE_CONTEXT.md`,
  `CUBE_CHANGELOG.md`, `forge-gui-android/tools/*` and `build-aiforge.ps1`.
- **Phone build setup:** the signing keystore, the `skip-d8` profile in `forge-gui-android/pom.xml`
  and `.mvn/jvm.config`. These are Windows phone-build workarounds.
- **Preferences:** the Gleemox unban, and `ALLOW_CUSTOM_CARDS_IN_DECKS_CONFORMANCE` defaulting to
  `true`.
- **Cube-specific `DeckNeeds`/`DeckHints` names:** on Flash, Atraxa, Torsten, Vaultborn, Woodfall,
  Worldspine, Candelabra, Mishra's Workshop, Tolarian Academy and Urza's Saga. See the Flash and
  Candelabra wait items.

**Changes made during isolation (not yet in `aiforge-custom`):**
- **#4:** Double Agenda cards also get the "name nothing rather than Morphling" fallback.
- **#7:** the instant-reanimation detector no longer depends on the order of `Origin$` and
  `Destination$` in the card script.
- **#8:** cube-surplus packs only in singleton cubes. A non-singleton pool doesn't drain, so its
  "remaining cards" would include cards already in packs.
- **#9:** Booster Tutor's pack is 15 *distinct* cube cards. It used to sample with replacement.

Port these back to `aiforge-custom` before your next build. Just ask and I'll do it.

---

## 1. `pr/draft-pick-return-value`: Draft: keep the pack when an extra pick follows a draft-action card

**Description**

> `LimitedPlayer.draftCard()` computes `passPack`. It's `false` when Cogwork Librarian, Leovold's
> Operative or Agent of Acquisitions grants another pick from the same pack, and the early return
> paths return it. But the path that processes the drafted card's draft actions ends with
> `return true`. So taking an extra pick right after drafting a card that has a draft action (Lore
> Seeker, Cogwork Spy, any "Reveal CARDNAME" conspiracy) passes the pack, and the extra pick is lost.
> This changes that path to return `passPack` too. Callers (`BoosterDraft`, `BoosterDraftHost`)
> already treat the result as "pass the pack".
>
> 🤖 Generated with [Claude Code](https://claude.com/claude-code)

**Review:** a one-line fix. This is the uncontroversial part of closed #10291. The automated review
there worried about the changed return contract, but every caller already uses the value as
`passPack`.

**Test:** in a Conspiracy cube draft, draft Cogwork Librarian. On a later pick, use it, and make
your first pick of that pack a card with a draft action (e.g. Lore Seeker). Before the fix the pack
moves on; after it, you get your second pick from the same pack.

## 2. `pr/draft-custom-rankings-ai-hints`: Draft AI: custom cube rankings override the RemoveDeck penalty

**Description**

> `CardRanker` subtracts 20 from any card whose script has `AI:RemoveDeck:All`. In a custom draft
> with a `CustomRankings` file, the cube designer's ranking should be the authority, but that flat
> penalty overrode it. For example, Flash ranked in a cube's top 60 was picked below cards ranked
> 100+. This skips the penalty when a custom rankings file is active. Set drafts and cubes without
> custom rankings are unchanged.
>
> 🤖 Generated with [Claude Code](https://claude.com/claude-code)

**Review:** it relies on the existing static `IBoosterDraft.CUSTOM_RANKINGS_FILE`, as `CardRanker`
already does for the rankings themselves.

**Possible pushback:** "RemoveDeck:All means the AI can't *play* it." That's true, but it's about
deck building. The draft pick should follow the designer's ranking, and deck building still filters
the card separately.

**Test:** run a draft of a cube with `CustomRankings` and a highly ranked `RemoveDeck:All` card
(Flash). Watch the AI picks in the draft log: Flash should go around its ranked position, not
20 points later.

## 3. `pr/luminarch-aspirant-main1`: Luminarch Aspirant: AI always casts it before combat

**Description**

> Its value is the "at the beginning of combat on your turn" counter, so it should be cast in main
> phase 1. `PlayMain1:TRUE` only forces that when the AI already controls creatures. With an empty
> board it waited for main 2 and lost that turn's counter. This uses `PlayMain1:ALWAYS`, as 54 other
> cards do.
>
> 🤖 Generated with [Claude Code](https://claude.com/claude-code)

**Test:** give the AI Luminarch Aspirant on an empty board. It should cast it in main 1 and put the
counter on it that combat.

## 4. `pr/ai-double-stroke`: AI: Double Stroke names a spell it plays and actually copies it

**Description**

> Fixes three separate problems with Double Stroke (hidden agenda: copy the named instant/sorcery):
> - **Name choice:** the old `MostProminentSpellInComputerDeck` is meaningless in singleton decks.
>   The new `BestCopyableSpellInComputerDeck` names an instant/sorcery from the AI's own deck (highest
>   mana value), never a counterspell.
> - **Nothing to name:** when no card fits, `chooseCardName` fell back to "Morphling", a card the AI
>   doesn't have. Hidden/double agenda conspiracies now name nothing, and the conspiracy is left out of
>   the game, which `Player.initVariantsZones` already supports.
> - **Never copied:** the optional copy trigger had no `AILogic`, so `CopySpellAbilityAi.doTriggerNoCost`
>   always declined it. This adds `AILogic$ Always`.
> - **Late reveal:** the AI now turns the agenda face up as soon as the named card is in hand, as well
>   as on its own turn, so an instant cast on the opponent's turn is copied too.
>
> Tests: `DoubleStrokeAiTest`.
>
> 🤖 Generated with [Claude Code](https://claude.com/claude-code)

**Review:**
- **"Highest mana value"** is a crude stand-in for "best spell". #10 upgrades it to cube rankings in
  cube games.
- **Counterspell detection** looks at the spell's own API. A modal card with a counter mode (Mystic
  Confluence) can still be named, which is acceptable since its other modes copy fine.
- **Other agendas:** the blank-name fallback now applies to every hidden or double agenda. That
  removes bogus "Morphling" names from all of them.

**Test:**
- **Name choice:** draft Double Stroke into an AI deck that has Time Walk and Flame Slash (and a
  Counterspell). After the game, check the revealed name: Time Walk.
- **Copying:** when the AI casts the named spell, it should copy it.
- **No spells:** with an AI deck that has no instants or sorceries, Double Stroke shouldn't appear in
  its command zone.

## 5. `pr/ai-skullclamp`: AI: Skullclamp-style equipment kills cheap creatures to draw

**Description**

> Equipment with a toughness penalty and a "whenever equipped creature dies" payoff (Skullclamp) was
> never equipped onto a creature it would kill, which is the point of the card. `AttachAi` now
> prefers our least valuable creature it kills: a token, a creature with evaluation ≤ 150, or one
> dying this turn anyway. It does this every time equip is available, skipping the "only move
> equipment to a better creature / once per turn" checks.
>
> Detection is generic (negative `AddToughness` plus a ChangesZone Battlefield→Graveyard trigger on
> `EquippedBy`), not by name.
>
> Tests: `SkullclampAiTest`.
>
> 🤖 Generated with [Claude Code](https://claude.com/claude-code)

**Review:**
- **Value threshold:** 150 is a judgment call. A 1/1 token is about 100 and a vanilla 2/2 about 160,
  so it won't clamp real X/1 threats.
- **Unaffordable equips:** it won't equip if the AI can't pay, because normal cost checks still run.

**Test:** give the AI Skullclamp, a few 1/1 tokens and spare mana. Each main phase it should clamp a
token and draw two, repeatedly while mana allows. It should *not* clamp a valuable X/1.

## 6. `pr/ai-broadside-bombardiers`: AI: Broadside Bombardiers sacrifices for lethal, up-trades or doomed fodder

**Description**

> The boast's "sacrifice another creature or artifact" cost was never paid, because the card has no
> `AIPreference` SacCost hint. The new `SpecialCardAi.BroadsideBombardiers`
> (`AILogic$ BroadsideBombardiers`):
> 1. **Lethal:** if an opponent can be killed, sacrifice the cheapest card that gets there.
> 2. **Up-trade:** otherwise kill a creature or planeswalker worth clearly more than the sacrificed
>    card (a 1/1 token for a 2/2). It never trades mana rocks or other non-token artifacts.
> 3. **Doomed fodder:** otherwise use a creature that dies this turn anyway (an evoked Fury, a pending
>    sacrifice) for free damage.
>
> The chosen card is passed to the cost check and the payment through a new `ComputerUtil`
> planned-sacrifice hook (`setPlannedSacrifice`/`getPlannedSacrifice`, keyed weakly by source card),
> so the AI sacrifices what it planned. Boast still only works after the creature attacked, so the
> earliest use is the declare-attackers step, which can kill a would-be blocker.
>
> Tests: `BroadsideBombardiersAiTest`.
>
> 🤖 Generated with [Claude Code](https://claude.com/claude-code)

**Review:**
- **Generic hook:** the planned-sacrifice hook is small and reusable by other special AIs.
- **Stale plans:** the plan is cleared each time the logic runs. A plan left over when the AI does
  something else could only affect another sacrifice cost of the same source card.
- **Attacking:** the attack AI doesn't know Bombardiers can remove a blocker, so it may still decline
  to attack.
- **Doomed-fodder path:** not covered by unit tests. Test it manually.

**Test:**
- **Lethal:** the opponent is at 4, and the AI has Bombardiers plus a 2-drop. After attacking, the AI
  flings the 2-drop at the opponent's face.
- **Up-trade:** the AI has a 1/1 token and the opponent a 2/2. After attacking, it flings the token
  at the 2/2.
- **Mana rock:** with only Sol Ring as fodder, nothing happens.
- **Evoke:** after combat, the AI evokes Fury, then flings it in response to the sacrifice trigger.

## 7. `pr/ai-entomb-reanimation`: AI: Entomb skips cards that won't stay in the graveyard; reanimate in response

**Description**

> - **Entomb choice:** new `AILogic$ Entomb` picks a reanimation target: a big creature, an artifact
>   when Goblin Welder is out, or Echo of Eons. Never a planeswalker.
> - **Cards that leave the graveyard:** a self "put into a graveyard … instead" replacement
>   (Blightsteel Colossus) never reaches it, so it's never picked. A "shuffle it into its owner's
>   library" trigger (Worldspine Wurm, Eldrazi titans) is only picked if the AI holds affordable
>   instant-speed reanimation to answer it. Both are detected from the card script, not by name.
> - **Answering the shuffle trigger:** `AiController` treats it as must-respond. `PermanentAi` lets a
>   `MayFlashSac` reanimator (Necromancy) be flashed in at that moment, where it otherwise never casts
>   one at instant speed.
> - **Temporary reanimation:** spells that exile the creature at the next end step (Shallow Grave,
>   Corpse Dance) are cast only when the creature gets to attack. That means the AI's own turn before
>   attackers, or the opponent's end step, after which the exile waits for the AI's end step. This
>   gate also applies to their ordinary casts outside the Entomb combo.
>
> Tests: `EntombReanimationAiTest` (12).
>
> 🤖 Generated with [Claude Code](https://claude.com/claude-code)

**Review:**
- **Name checks:** "Goblin Welder" and "Echo of Eons" are matched by name. Forge AI has precedent
  for this, but a reviewer may ask for SVars.
- **Other "put into graveyard" cards:** Buried Alive, Unmarked Grave and Final Parting could reuse
  `AILogic$ Entomb` in a follow-up.
- **Wider responses:** the must-respond case means the AI considers all its spells while that trigger
  is on the stack, not only the reanimator.

**Test:**
- **Blightsteel:** the AI has Entomb, and its library holds Blightsteel and a big creature. Entomb
  takes the big creature.
- **Wurm with Necromancy:** with Worldspine Wurm and Necromancy in hand (plus mana), Entomb takes the
  Wurm, and the AI flashes Necromancy in response to the shuffle trigger.
- **Wurm with Shallow Grave:** on the AI's own main 1, it should take the Wurm and Shallow Grave it.
  In the opponent's main phase it should take something else.
- **Shallow Grave in the opponent's end step:** a reanimated creature should attack on the AI's turn
  and be exiled at the AI's end step.

## 8. `pr/draft-lore-seeker-cube`: Draft: Lore Seeker adds a booster from the cube's surplus in cube drafts

**Description**

> In a custom (cube) draft, Lore Seeker's "add a booster pack to the draft" opened a pack from a
> random real-world set. In a singleton cube draft it now adds a pack built from the cube cards nobody
> opened. The singleton pool removes cards from its print sheets as packs are generated, so
> `UnOpenedProduct.getRemainingCards()` after the opening packs is exactly the undrafted surplus.
>
> The pack has the current booster size (15 if unknown). When the surplus runs out, or for non-cube or
> non-singleton drafts, it falls back to the old random-set booster.
>
> Supersedes #10292 (closed as stale). It addresses the review note there: a non-positive booster size
> no longer hands out the whole remaining cube.
>
> 🤖 Generated with [Claude Code](https://claude.com/claude-code)

**Review:**
- **Previous review:** this addresses tehdiplomat's comment on #10292.
- **Non-singleton cubes:** they now keep the old behaviour, as a guard I added during isolation.
- **No unit test:** Forge's draft tests are disabled. Test it manually.

**Test:** draft a singleton custom cube containing Lore Seeker, and draft it. The added pack should
contain only cube cards, none already opened this draft, and the draft log should say "added a cube
booster". Repeat with a set draft: you get a normal set booster.

## 9. `pr/cube-booster-tutor`: Cube draft games: Booster Tutor opens its pack from the cube

**Description**

> In a game from a custom (cube) draft, Booster Tutor opened a booster of a random real-world set,
> pulling in cards from outside the cube. It now opens a 15-card pack of distinct cards from the
> cube's card list.
>
> To know which cube a game belongs to:
> - The finished draft records the cube name in the human deck's draft notes (`cube`), on desktop
>   and mobile.
> - `HostedMatch.startMatch(..., cubeName)` looks the cube up and puts its card list into `GameRules`
>   (`getCubeCardPool`).
> - Draft games from the desktop and mobile draft screens and from the gauntlet pass the name.
>   Commander Draft's variants are kept.
>
> Outside cube drafts nothing changes.
>
> Tests: `BoosterTutorCubeTest`.
>
> 🤖 Generated with [Claude Code](https://claude.com/claude-code)

**Review:**
- **Possible design pushback:** printed Booster Tutor opens "a sealed Magic booster pack". "Open a
  cube pack" is the common cube house rule, but maintainers may want it optional.
- **Draft vs. game pool:** the pack comes from the whole cube list, including cards in players' decks,
  because the undrafted surplus isn't saved with the draft. Saving it would be a follow-up.
- **Older saved drafts:** drafts saved before this change have no `cube` note, so they behave as
  before.

**Test:**
- **Cube game:** finish a cube draft and start a game. Cast Booster Tutor: all 15 revealed cards are
  cube cards with no duplicates.
- **Gauntlet:** repeat via the gauntlet ("Gauntlet Mini").
- **Set draft:** a set draft still opens a real set booster.
- **Commander Draft:** check it still starts with Commander rules.
- **Phone:** repeat on mobile.

## 10. `pr/cube-rankings-ingame-ai`: Cube draft games: in-game AI can use the cube's draft rankings (WAIT)

**Description**

> This builds on #4 and #9. When a game comes from a custom draft whose `.draft` file has
> `CustomRankings`, `HostedMatch` also loads those rankings into `GameRules`
> (`getCubeDraftRanking(name)`: rank / cube size, lower is better).
>
> First user: Double Stroke names the instant/sorcery the cube ranks highest (Time Walk over
> Fireball) instead of the most expensive one. Unranked cards and non-cube games keep the
> mana-value order.
>
> Tests: `DoubleStrokeAiTest.testPrefersCubeDraftRankingOverManaValue`.
>
> 🤖 Generated with [Claude Code](https://claude.com/claude-code)

**Why wait:** it contains #4's and #9's commits. Open it once both are merged, after rebasing it
onto `master`.

**Review:** `BoosterDraft.getCustomRankingsFileName(cubeName)` scans the cached custom-draft list.
It's cheap and runs once per match start.

**Test:** the #4 test in a cube draft whose rankings put a cheap spell (e.g. Time Walk) above an
expensive one. The AI names the cheap one.

## 11. `pr/desktop-mobile-cursor-scale`: Desktop (mobile UI): scale custom cursors with display scaling and pointer size

**Description**

> `forge-gui-mobile-dev` replaces the OS pointer with fixed 32×32 cursor images, drawn at native
> pixel size. They ignore Windows display scaling and the accessibility pointer size. On a 4K screen
> at 200% with pointer size 4 (a ~160px system pointer), Forge's cursor is a fifth of the size the
> user picked.
>
> The fix:
> - **GameLauncher (Windows only)** computes the scale as the AWT display scale times
>   `HKCU\Control Panel\Cursors\CursorBaseSize` / 32, and passes it to `Forge.setDesktopCursorScale()`.
> - **Forge** scales every cursor pixmap: nearest-neighbour for whole-number scales, bilinear
>   otherwise. The hotspot is kept.
> - **Other platforms:** other OSes and Android are unchanged (scale 1). Startup logs the scale it
>   chose.
>
> 🤖 Generated with [Claude Code](https://claude.com/claude-code)

**Review:**
- **Power-of-two cursors:** LWJGL3 only accepts cursor images with power-of-two sides, so the scaled
  image is drawn onto a transparent power-of-two canvas (160 → 256). The first version crashed when a
  match opened the magnifier cursor. Any failure now falls back to the unscaled cursor.
- **Windows-only:** this is deliberate. Initialising AWT before GLFW is unsafe on macOS, and there's
  no registry elsewhere.
- **Startup cost:** one `reg query` process at launch.
- **Possible pushback:** maintainers may prefer a manual cursor-size preference instead of, or in
  addition to, auto-detection.

**Test:**
- **High-DPI screen:** on a 4K/200% screen, launch the phone-style UI. The console shows
  `Cursor scale: 5.0 (display 2.0 x pointer 2.5)` at pointer size 4, and the cursor matches the
  Windows pointer.
- **Pointer size changed:** change the Windows pointer size and relaunch. The cursor follows.
- **Magnifier cursor:** start a match (e.g. load a saved draft) and toggle the magnifier: no crash, and the cursor stays large.
- **Normal screen:** at 100% / 1080p it looks exactly as before.

## 12. `pr/gleemox-limited-legal`: Gleemox: card text can't ban it; playable in Limited/cube

**Description**

> **What:** removes `K:DeckLimit:0:This card is banned.` from `gleemox.txt`. The Oracle text is
> unchanged. Gleemox becomes playable in Limited and cube decks. It stays illegal in every sanctioned
> Constructed format.
>
> **Why the card's own text can't ban it.** "This card is banned." is a deck-construction ability.
> [Comprehensive Rules](https://magic.wizards.com/en/rules) 113.6n (effective September 25, 2026):
>
> > An ability that modifies the rules for deck construction functions before the game begins. Such an
> > ability modifies not just the Comprehensive Rules, but also the Magic: The Gathering Tournament
> > Rules and any other documents that set the deck construction rules for a specific format. However,
> > such an ability can't affect the format legality of a card, including whether it's banned or
> > restricted.
>
> So whether Gleemox is legal depends only on each format's own rules, not on its text. Forge
> currently enforces the text as a hard 0-copy limit in every deck format, Limited included.
>
> **Wizards plays it in Limited.** Gleemox has only ever existed on MTGO, and Wizards put it in
> MTGO's own cube:
> - ["Set the Power to Maximum!"](https://www.mtgo.com/news/no-holds-barred-vintage-cube)
>   (MTGO News, Nov 22, 2024) announced the No Holds Barred Vintage Cube with Gleemox in the card
>   list: "Luckily, we have our own silver-bordered Mox on *Magic Online* with Gleemox, and even though
>   it has self-banning rules text on the card itself, you are certainly free to play it here!"
> - ["No Holds Barred Vintage Cube 2025"](https://www.mtgo.com/news/no-holds-barred-vintage-cube-2025)
>   (MTGO News, Dec 3, 2025) lists it again (Colorless): "Additional fast-mana is also present in the
>   form of Spirit Guides, 'Name Sticker' Goblin and most notably Gleemox."
>
> **Banned lists are Constructed-only.** Wizards'
> [Banned and Restricted page](https://magic.wizards.com/en/banned-restricted-list): "These lists
> apply only to Constructed formats and not Limited formats." Gleemox isn't on it.
>
> **Constructed is unaffected in Forge:**
> - **Set lists:** Gleemox's only printing is Magic Online Promos (`PRM`), which isn't in the `Sets:`
>   list of any `res/formats/Sanctioned` format (Standard, Pioneer, Modern, Extended, Historic, Legacy,
>   Vintage).
> - **Pauper:** it's rare, and Pauper only allows commons.
> - **No new legality code needed:** each format's existing legality rules already handle it.
>   Gleemox was the only card using `DeckLimit:0`.
>
> **Tests:** `GleemoxLegalityTest` checks that Gleemox has no card-imposed deck limit and is playable
> in Limited, and that it's still not legal in Standard, Pioneer, Modern, Pauper, Legacy or Vintage.
> The first test fails before this change; the Constructed one passes before and after.
>
> 🤖 Generated with [Claude Code](https://claude.com/claude-code)

**Review:**
- **Oracle text:** the line stays, which matches the printed card and CR 113.6n (the text exists but
  does nothing).
- **Forge's free "Constructed" mode** (no format chosen) will now accept Gleemox, like any other card
  outside sanctioned formats.
- **Tournament Rules not cited:** the MTR arguments (7.2, 3.3) were left out because I didn't verify
  them first-hand. The CR, the B&R page and the two MTGO articles were checked directly.
- **Difference from `aiforge-custom`:** your build also removed the Oracle line and sets
  `ALLOW_CUSTOM_CARDS_IN_DECKS_CONFORMANCE` to true. Neither is needed with this fix. Consider
  aligning your build to this PR.

**Test:**
- **Cube with Gleemox:** draft or build a custom cube containing it. It can be drafted, kept in the
  deck, and played, with no "banned" deck error, and with `ALLOW_CUSTOM_CARDS_IN_DECKS_CONFORMANCE`
  left at its default (false).
- **Constructed:** add Gleemox to a Vintage deck. Deck conformance should reject it as not legal in
  Vintage.

---

## Waiting on rework

**Flash: `AILogic$ FlashCheater`** (in `aiforge-custom`, not branched)
- **Dead code:** the `FlashCheaterPhase` branch is never referenced, and `doFlashCheaterLogic`
  computes a `bestTarget` it never uses.
- **Duplicated check:** the CMC ≥ 7 test appears in both `checkAiLogic` and `doFlashCheaterLogic`.
- **Wrong assumption:** "always worth casting" is false for a vanilla fatty that just gets sacrificed.
  It should require value from enter-the-battlefield or death triggers (Atraxa, Worldspine,
  Woodfall/persist), or the ability to pay the reduced cost.
- **Cube-specific script data:** `flash.txt`'s `DeckNeeds` names five AIForge creatures, and
  `DeckHints:Name$Flash` was added to those creatures. Upstream would need generic hints, or none.

**Candelabra of Tawnos: `AILogic$ CandelabraAI`** (not branched)
- **X and targets unclear:** the activation decision doesn't set X or targets, and I couldn't confirm
  how `UntapAi` chooses X lands for "Untap X target lands". It may untap the wrong lands.
- **New convention and hardcoding:** it adds a new `UntapMe` SVar convention (on Workshop, Academy and
  Saga) and an Urza's Saga name check.
- **Untested:** there are no tests. It needs a scenario test, and probably a target-selection change,
  before upstreaming.

**Cogwork Librarian draft button** (closed #10291; in `aiforge-custom`, mobile only)
- **Desktop UI missing:** tool4ever's review said desktop has no wiring, so the feature would break
  there. It needs the button in `CEditorDraftingProcess` too.
- **Default behaviour:** the automated review objected to the opt-in default silently skipping the
  extra pick. Keep the button, but fall back to the old yes/no prompt when the ability is pending and
  the button wasn't used.
- **Unused string:** `lblUseCogworkLibrarian` was added but isn't used (the menu item is a literal).
  Localize the menu item with it.
- **Already split out:** the `draftCard` return fix is #1.
