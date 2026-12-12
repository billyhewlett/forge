package forge.gamemodes.limited;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BiFunction;

import org.testng.AssertJUnit;
import org.testng.annotations.Test;

import forge.ai.AITest;
import forge.deck.CardPool;
import forge.deck.DeckSection;
import forge.item.PaperCard;

/** Recording a cube draft and replaying it: same packs + same human picks give the same AI picks. */
public class DraftReplayTest extends AITest {

    private static final String CUBE = "AIForge";

    /** Drives a draft like the UI does; chooser(pack cards, pick number) returns the human's pick. */
    private static List<String> runDraft(BoosterDraft d, BiFunction<List<PaperCard>, Integer, PaperCard> chooser) {
        List<String> humanPicks = new ArrayList<>();
        int pickNo = 0;
        while (d.hasNextChoice()) {
            CardPool pool = d.nextChoice();
            if (pool == null) {
                break;
            }
            if (d.getHumanPlayer().shouldSkipThisPick()) {
                d.skipChoice();
                continue;
            }
            PaperCard pick = chooser.apply(pool.toFlatList(), pickNo++);
            humanPicks.add(pick.getName());
            d.setChoice(pick, DeckSection.Sideboard);
        }
        return humanPicks;
    }

    private static PaperCard named(List<PaperCard> pack, String name) {
        return pack.stream().filter(c -> c.getName().equals(name)).findFirst().orElseThrow();
    }

    private static List<String> aiPools(BoosterDraft d) {
        List<String> pools = new ArrayList<>();
        for (LimitedPlayer ai : d.getOpposingPlayers()) {
            List<String> names = new ArrayList<>();
            for (PaperCard pc : ai.getDeck().getOrCreate(DeckSection.Sideboard).toFlatList()) {
                names.add(pc.getName());
            }
            names.sort(String::compareTo);
            pools.add(String.join(";", names));
        }
        return pools;
    }

    private static DraftRecord saveAndLoad(BoosterDraft d) throws Exception {
        File f = File.createTempFile("draftreplay", ".txt");
        f.deleteOnExit();
        d.getRecord().save(f);
        return DraftRecord.load(f);
    }

    /** Draft, redraft (diverging at pick 12), save, then redraft that redraft again: each step replays exactly. */
    private void draftRedraftRedraftAgain(forge.card.DraftOptions.DoublePick rule) throws Exception {
        BoosterDraft original = BoosterDraft.createCubeDraft(CUBE);
        if (rule != null) {
            original.setDoublePick(rule);
        }
        List<String> picks = runDraft(original, (pack, n) -> pack.get(pack.size() - 1));
        DraftRecord rec = saveAndLoad(original);
        AssertJUnit.assertEquals(rule == null ? null : rule.name(), rec.getPickRule());

        BoosterDraft redraft = BoosterDraft.createReplay(rec);
        List<String> redrafted = runDraft(redraft, (pack, n) -> {
            DraftRecord.Pick last = redraft.getReplayPick();
            if (n < 12) {
                AssertJUnit.assertNotNull("pick " + n + " offered", last);
                return named(pack, last.cardName);
            }
            return pack.get(0);
        });
        AssertJUnit.assertEquals(picks.subList(0, 12), redrafted.subList(0, 12));
        List<String> redraftAi = aiPools(redraft);

        DraftRecord rec2 = saveAndLoad(redraft);
        BoosterDraft again = BoosterDraft.createReplay(rec2);
        List<String> againPicks = runDraft(again, (pack, n) -> {
            DraftRecord.Pick last = again.getReplayPick();
            AssertJUnit.assertNotNull("pick " + n + " offered when following exactly", last);
            return named(pack, last.cardName);
        });
        AssertJUnit.assertEquals(redrafted, againPicks);
        AssertJUnit.assertEquals("AI picks replay identically", redraftAi, aiPools(again));
    }

    @Test
    public void testDraftRedraftSaveRedraftAgain() throws Exception {
        draftRedraftRedraftAgain(null);
    }

    @Test
    public void testDraftRedraftSaveRedraftAgainWithTwoPicks() throws Exception {
        draftRedraftRedraftAgain(forge.card.DraftOptions.DoublePick.ALWAYS);
    }

    @Test
    public void testReplayReproducesDraftAndTakeOverGoesLive() throws Exception {
        BoosterDraft original = BoosterDraft.createCubeDraft(CUBE);
        AssertJUnit.assertNotNull("cube " + CUBE + " not found", original);
        // human takes the last card of each pack: not what the AI would take, so passing matters
        List<String> picks = runDraft(original, (pack, n) -> pack.get(pack.size() - 1));
        List<String> originalAi = aiPools(original);
        AssertJUnit.assertTrue(picks.size() >= 40);

        // round-trip through the file format
        File f = File.createTempFile("draftreplay", ".txt");
        f.deleteOnExit();
        original.getRecord().save(f);
        DraftRecord rec = DraftRecord.load(f);
        AssertJUnit.assertNotNull(rec);
        AssertJUnit.assertEquals(picks.size(), rec.getPicks().size());

        // full replay: same human picks -> identical AI pools
        BoosterDraft replay = BoosterDraft.createReplay(rec);
        List<String> replayed = runDraft(replay, (pack, n) -> named(pack, replay.getReplayPick().cardName));
        AssertJUnit.assertEquals(picks, replayed);
        AssertJUnit.assertEquals("AI picks must replay identically", originalAi, aiPools(replay));

        // a replay's own recording is a normal recording: same 18 packs, and it replays identically too
        DraftRecord again = replay.getRecord();
        AssertJUnit.assertEquals(rec.getPacks().size(), again.getPacks().size());
        BoosterDraft replay2 = BoosterDraft.createReplay(again);
        AssertJUnit.assertEquals(picks, runDraft(replay2, (pack, n) -> named(pack, replay2.getReplayPick().cardName)));
        AssertJUnit.assertEquals(originalAi, aiPools(replay2));

        // pick something else at pick 10: the next pack still comes from a seat our different pick
        // hasn't reached yet, so it's the same pack as last time and last time's pick is still offered;
        // whenever it's offered, it's in the pack
        BoosterDraft redo = BoosterDraft.createReplay(rec);
        List<Boolean> offered = new ArrayList<>();
        List<String> redone = runDraft(redo, (pack, n) -> {
            DraftRecord.Pick last = redo.getReplayPick();
            offered.add(last != null);
            if (last != null) {
                AssertJUnit.assertEquals(picks.get(n), last.cardName);
                AssertJUnit.assertTrue(pack.stream().anyMatch(c -> c.getName().equals(last.cardName)));
            }
            if (n < 10) {
                return named(pack, last.cardName);
            }
            if (n == 10) {
                return pack.stream().filter(c -> !c.getName().equals(last.cardName)).findFirst().orElse(pack.get(0));
            }
            return pack.get(0);
        });
        AssertJUnit.assertEquals(picks.subList(0, 10), redone.subList(0, 10));
        AssertJUnit.assertTrue("same pack right after a different pick", offered.get(11));
        // (the redo may have a different number of picks: e.g. who drafts Lore Seeker can change)
        // the redo has its own recording, which can be replayed in turn
        AssertJUnit.assertEquals(redone.size(), redo.getRecord().getPicks().size());
    }

    private static boolean inCube(String name) {
        forge.deck.Deck cube = forge.model.FModel.getDecks().getCubes().get(CUBE);
        return cube.getMain().countByName(name) > 0
                || (cube.has(DeckSection.Conspiracy) && cube.get(DeckSection.Conspiracy).countByName(name) > 0);
    }

    @Test
    public void testLoreSeekerPackAlwaysComesFromTheCube() {
        BoosterDraft d = BoosterDraft.createCubeDraft(CUBE);
        // drain the unopened surplus, then keep asking: still cube cards, never another set
        for (int i = 0; i < 5; i++) {
            DraftPack pack = d.addBooster();
            AssertJUnit.assertNotNull(pack);
            AssertJUnit.assertEquals(15, pack.size());
            for (PaperCard pc : pack) {
                AssertJUnit.assertTrue(pc.getName() + " isn't from the cube",
                        inCube(pc.getName()));
            }
        }
    }
}
