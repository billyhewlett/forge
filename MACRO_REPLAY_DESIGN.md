# Action Macro Recording & Replay

Status: design draft, not yet implemented.

## Motivation

Some combos require the player to repeat an identical sequence of game
actions many times for a single strategic decision ("loop until I have
enough mana/tokens/life"). Examples:

- Tap/untap mana-doubling loops (Basalt Monolith + Rings of Brighthearth).
- Multi-card chains that span several cards and action types (play a land
  from the graveyard, triggering a landfall effect and a draw/mill
  effect, tap it for mana, sacrifice it to a mana-return effect, repeat).
- Sacrifice-and-return loops (Thopter Foundry + Sword of the Meek).

None of these are "infinite" in the sense of never terminating — they're
finite but unbounded, bounded by some resource (mana available, cards in
a library/graveyard, life total). The player already knows how many times
they want to loop; Forge currently has no way to do that except clicking
through every single iteration by hand.

## Scope

This covers manually-repeated sequences of ordinary game actions,
spanning one or more cards. It is a human-player UX feature:

- It does not change `RepeatEffect`/`RepeatOptional`, which drives
  self-contained scripted repeat effects (Reiterate, Helm of Obedience,
  etc.) via their own per-iteration confirm dialog. That mechanism is
  orthogonal and untouched — see "Relationship to RepeatEffect" below.
- It replays a fixed count chosen by the player up front. "Repeat until
  condition X" is a possible future extension, not v1.
- It never computes the net effect of N loops analytically. Every
  replayed action genuinely re-executes through the real game engine, so
  triggers, state-based actions, and opponent responses all occur exactly
  as if played by hand.
- AI players are unaffected; this is a recording/replay wrapper around
  the human controller only.

### Non-goals (v1)

- Conditional/loop-until-condition termination.
- Deterministic tie-breaking among multiple interchangeable duplicate
  candidates — any ambiguity aborts instead (see Identity Matching).
- The AI using recorded macros for its own play.
- Persisting a macro beyond a single record→replay invocation.

## Design Overview

Three phases:

1. **Record** — the player starts recording; every decision made by the
   human controller from that point on is logged in order.
2. **Stop & specify count** — the player stops recording and enters an
   integer N.
3. **Replay** — the recorded sequence of decisions plays back N times.
   At each decision point during replay, the game asks for input exactly
   as it normally would; the macro layer intercepts that request and
   supplies the recorded answer instead of prompting the human. Every
   other aspect of resolution — triggers, the stack, priority, opponent
   responses, state-based actions — proceeds completely normally.

Because replay only replaces the recording player's own prompts, no game
rule is ever shortcut: opponents (AI or human) see the same priority
windows and the same stack objects as if the sequence were actually
played by hand, on every iteration.

## What Gets Recorded

Every call into the human player's controller (`PlayerControllerHuman`)
during the recording window is logged — not a hand-picked subset of
"interesting" decision types. This includes, for example:

- Which action is taken at a priority window (play a land, activate an
  ability, cast a spell, pass priority).
- Target selection.
- Mana payment choices.
- Trigger ordering when multiple triggers are simultaneously controlled.
- Optional/mandatory yes-no confirmations.

Treating every controller call uniformly, rather than auditing and
special-casing individual ability-resolution code paths, is the
minimal-change approach: it requires one wrapper at the existing
controller boundary instead of changes scattered across the codebase.

## Identity Matching

The hard part of replay is that game objects have no stable identity
across iterations. An object that changes zones (e.g. sacrificed, then
later returned) becomes a new `Card` instance in Forge, and a loop can
concretely change which candidates exist on later passes (e.g. a card
that mills extra lands into a graveyard the loop is drawing from).

Key simplification: the macro layer never needs to reconstruct the
selection filter/predicate behind a choice. The same ability/trigger code
runs again on replay and recomputes its candidate list fresh from live
game state, exactly as it did originally. The macro layer's only job is
to pick an entry from whatever list is presented this time, using a
descriptor of what was chosen originally.

**v1 rule (deliberately minimal): descriptor = card name only.**

- Record the name of the object that was chosen.
- At replay, filter the freshly recomputed candidate list by that name.
  - Exactly one match → use it.
  - Zero matches, or more than one match → abort the remaining
    iterations and return control to the player at that exact decision
    point.

No deterministic tie-break among multiple same-named candidates is
attempted in v1. Any ambiguity degrades to "stop and let the player
finish manually" — never a silent guess.

### Worked example: ambiguity triggers an abort

Loop: play a land from the graveyard (triggering a landfall effect and a
mill effect that can dump more lands into the graveyard), tap it for
mana, sacrifice it to a mana-return effect, repeat. On the first pass
there is exactly one Forest in the graveyard, so "play the land named
Forest from the graveyard" is unambiguous. If a later pass mills a second
Forest into the graveyard before this decision point replays, the
candidate list now has two matches for "Forest" — the macro aborts there
rather than guessing; the player finishes that iteration, and any
remaining count, by hand.

### Worked example: a clean case

Thopter Foundry + Sword of the Meek. Thopter Foundry's sacrifice cost is
restricted to nontoken artifacts, so the Thopter tokens the loop creates
can never appear as sacrifice candidates. Sword of the Meek's return
trigger auto-attaches to whatever creature entered, so there's no
"attach to what" decision at all. Every iteration's only real choice is
"sacrifice Sword of the Meek" (matched by name, always unique) plus a
yes/no confirm on the return trigger — this combo never reaches the
ambiguity path under normal play.

## Multiplayer & AI Interaction

Because replay re-executes every action through the normal engine rather
than computing a net result, every opponent — AI or human — gets a
completely ordinary priority window and can respond at any point in any
iteration, exactly as if the recording player had played the sequence by
hand. If an opponent's response changes the board such that the next
recorded decision becomes ambiguous or illegal, that's handled by the
same identity-matching abort path described above. No separate
multiplayer-consent mechanism is needed.

## UI

Design goal: zero added UI footprint for the majority of players who
never use this feature.

- **Start**: one new entry in an existing context/options menu ("Record
  Actions..."). Adding one more item to a menu that already exists is
  invisible to anyone who never opens it.
- **Active state**: reuse the existing match prompt bar's status text
  (`VPrompt` on desktop) — prefix it with something like "● Recording (6
  actions)" instead of adding a new panel.
- **Stop & count**: re-selecting the same menu entry (now "Stop &
  Repeat...") opens a standard input dialog (the same pattern already
  used for save-name prompts) asking for the repeat count N.
- **Replay progress / abort**: reuse the same prompt-bar text slot for
  progress ("Replaying 4/10 — click to cancel"); report an early abort as
  a single game-log line naming the ambiguous decision and how many
  iterations completed, rather than a popup.
- Mobile needs the same four touchpoints with touch equivalents
  (long-press instead of right-click, the in-match pause/options menu
  instead of a desktop menu bar) but no new persistent screen real estate
  on either platform.

## Relationship to Existing `RepeatEffect`/`RepeatOptional`

This feature is unrelated to, and does not replace, `RepeatEffect`'s
`RepeatOptional` mechanism, which drives self-contained scripted repeat
effects via a single per-iteration confirm dialog. That mechanism
continues to work exactly as it does today; this feature addresses the
more common case of a player manually repeating a sequence of ordinary
game actions, often across more than one card.

## Implementation Surface (preview)

The recording/replay layer wraps `PlayerControllerHuman`'s
decision-returning methods; it does not modify ability-resolution code.
This keeps the feature purely additive — a human player who never starts
a recording sees no behavior change at all.

## Open Questions

- Exact enumeration of which `PlayerControllerHuman` methods need
  wrapping, and a concrete representation for heterogeneous recorded
  decision types.
- Where the recording/replay state should live (a field on
  `PlayerControllerHuman` vs. a decorator wrapping it).
- Concrete UI integration points for desktop (`forge-gui-desktop`) vs.
  mobile (`forge-gui-mobile`).
