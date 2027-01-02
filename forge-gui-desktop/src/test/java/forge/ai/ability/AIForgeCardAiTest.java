package forge.ai.ability;

import java.util.HashMap;
import java.util.Map;

import org.testng.AssertJUnit;
import org.testng.annotations.Test;

import forge.ai.AITest;
import forge.ai.AiAbilityDecision;
import forge.ai.ComputerUtil;
import forge.ai.SpecialCardAi;
import forge.ai.SpellApiToAi;
import forge.game.Game;
import forge.game.ability.ApiType;
import forge.game.card.Card;
import forge.game.card.CardCollection;
import forge.game.phase.PhaseType;
import forge.game.player.Player;
import forge.game.spellability.SpellAbility;
import forge.game.zone.ZoneType;
import forge.model.FModel;

/** AI play of AIForge cube cards: Double Stroke, Entomb, Skullclamp, Broadside Bombardiers. */
public class AIForgeCardAiTest extends AITest {

    // ---------------- Double Stroke ----------------

    private Card createConspiracy(String name, Player p) {
        // conspiracies live in the variant card DB, not the common one AITest.createCard uses
        return Card.fromPaperCard(FModel.getMagicDb().getVariantCards().getCard(name), p);
    }

    private String doubleStrokeName(Player ai) {
        Card doubleStroke = createConspiracy("Double Stroke", ai);
        SpellAbility sa = new SpellAbility.EmptySa(doubleStroke);
        sa.putParam("AILogic", doubleStroke.getSVar("AgendaLogic"));
        return ai.getController().chooseCardName(sa, x -> true, "Card", "Name a card");
    }

    @Test
    public void testDoubleStrokeNamesHighestRankedNonCounterSpellInDeck() {
        Game game = initAndCreateGame();
        Player ai = game.getPlayers().get(1);
        addCardToZone("Flame Slash", ai, ZoneType.Library);
        addCardToZone("Time Walk", ai, ZoneType.Library);
        addCardToZone("Counterspell", ai, ZoneType.Library);
        addCardToZone("Grizzly Bears", ai, ZoneType.Library);
        Map<String, Double> ranks = new HashMap<>();
        ranks.put("Counterspell", 0.01); // best ranked, but a counterspell
        ranks.put("Time Walk", 0.02);
        ranks.put("Flame Slash", 0.30);
        game.getRules().setCubeDraftRankings(ranks);

        AssertJUnit.assertEquals("Time Walk", doubleStrokeName(ai));
    }

    @Test
    public void testDoubleStrokeNamesNothingWithoutInstantsOrSorceries() {
        Game game = initAndCreateGame();
        Player ai = game.getPlayers().get(1);
        addCardToZone("Grizzly Bears", ai, ZoneType.Library);
        addCardToZone("Counterspell", ai, ZoneType.Library);

        // blank name = the conspiracy is left out of the game (no "Morphling")
        AssertJUnit.assertEquals("", doubleStrokeName(ai));
    }

    @Test
    public void testDoubleStrokeCopyTriggerIsAccepted() {
        Game game = initAndCreateGame();
        Player ai = game.getPlayers().get(1);
        Card doubleStroke = createConspiracy("Double Stroke", ai);
        SpellAbility copy = doubleStroke.getTriggers().iterator().next().ensureAbility();
        copy.setActivatingPlayer(ai);
        AssertJUnit.assertTrue("AI should take the optional copy",
                SpellApiToAi.Converter.get(ApiType.CopySpellAbility).doTriggerNoCostWithSubs(ai, copy, false).willingToPlay());
    }

    // ---------------- Entomb ----------------

    private Card entombChoice(Player ai, CardCollection library) {
        Card entomb = addCardToZone("Entomb", ai, ZoneType.Hand);
        SpellAbility sa = entomb.getFirstSpellAbility();
        sa.setActivatingPlayer(ai);
        return ChangeZoneAi.chooseCardToHiddenOriginChangeZone(ZoneType.Graveyard,
                java.util.List.of(ZoneType.Library), sa, library, ai, ai);
    }

    @Test
    public void testEntombNeverPicksBlightsteel() {
        Game game = initAndCreateGame();
        Player ai = game.getPlayers().get(1);
        CardCollection library = new CardCollection();
        library.add(addCardToZone("Blightsteel Colossus", ai, ZoneType.Library));
        library.add(addCardToZone("Archon of Cruelty", ai, ZoneType.Library));
        addCards("Swamp", 4, ai);
        addCardToZone("Necromancy", ai, ZoneType.Hand); // even with instant reanimation: no window

        AssertJUnit.assertEquals("Archon of Cruelty", entombChoice(ai, library).getName());
    }

    @Test
    public void testEntombSkipsWorldspineWithoutInstantReanimation() {
        Game game = initAndCreateGame();
        Player ai = game.getPlayers().get(1);
        CardCollection library = new CardCollection();
        library.add(addCardToZone("Worldspine Wurm", ai, ZoneType.Library));
        library.add(addCardToZone("Archon of Cruelty", ai, ZoneType.Library));
        addCardToZone("Reanimate", ai, ZoneType.Hand); // sorcery: can't respond to the shuffle trigger

        AssertJUnit.assertEquals("Archon of Cruelty", entombChoice(ai, library).getName());
    }

    @Test
    public void testEntombPicksWorldspineWithAffordableNecromancy() {
        Game game = initAndCreateGame();
        Player ai = game.getPlayers().get(1);
        CardCollection library = new CardCollection();
        library.add(addCardToZone("Worldspine Wurm", ai, ZoneType.Library));
        library.add(addCardToZone("Archon of Cruelty", ai, ZoneType.Library));
        addCards("Swamp", 3, ai);
        addCardToZone("Necromancy", ai, ZoneType.Hand);

        AssertJUnit.assertEquals("Worldspine Wurm", entombChoice(ai, library).getName());
    }

    @Test
    public void testEntombPicksWorldspineWithShallowGraveBeforeCombat() {
        Game game = initAndCreateGame();
        Player ai = game.getPlayers().get(1);
        CardCollection library = new CardCollection();
        library.add(addCardToZone("Worldspine Wurm", ai, ZoneType.Library));
        library.add(addCardToZone("Archon of Cruelty", ai, ZoneType.Library));
        addCards("Swamp", 2, ai);
        addCardToZone("Shallow Grave", ai, ZoneType.Hand);
        game.getPhaseHandler().devModeSet(PhaseType.MAIN1, ai);

        AssertJUnit.assertEquals("Worldspine Wurm", entombChoice(ai, library).getName());
    }

    @Test
    public void testEntombPicksWorldspineWithShallowGraveInOpponentsEndStep() {
        // cast in the opponent's end step, the "exile at the next end step" waits for OUR end step
        Game game = initAndCreateGame();
        Player ai = game.getPlayers().get(1);
        CardCollection library = new CardCollection();
        library.add(addCardToZone("Worldspine Wurm", ai, ZoneType.Library));
        library.add(addCardToZone("Archon of Cruelty", ai, ZoneType.Library));
        addCards("Swamp", 2, ai);
        addCardToZone("Shallow Grave", ai, ZoneType.Hand);
        game.getPhaseHandler().devModeSet(PhaseType.END_OF_TURN, game.getPlayers().get(0));

        AssertJUnit.assertEquals("Worldspine Wurm", entombChoice(ai, library).getName());
    }

    @Test
    public void testEntombSkipsWorldspineWithShallowGraveInOpponentsMainPhase() {
        // Shallow Grave/Corpse Dance exile the creature at end of turn: here it would never attack
        Game game = initAndCreateGame();
        Player ai = game.getPlayers().get(1);
        CardCollection library = new CardCollection();
        library.add(addCardToZone("Worldspine Wurm", ai, ZoneType.Library));
        library.add(addCardToZone("Archon of Cruelty", ai, ZoneType.Library));
        addCards("Swamp", 2, ai);
        addCardToZone("Shallow Grave", ai, ZoneType.Hand);
        game.getPhaseHandler().devModeSet(PhaseType.MAIN2, game.getPlayers().get(0));

        AssertJUnit.assertEquals("Archon of Cruelty", entombChoice(ai, library).getName());
    }

    /** Puts Worldspine Wurm's shuffle trigger on the stack (as if Entomb just resolved); returns the AI's response. */
    private String respondToWorldspineTrigger(String reanimator, int swamps, PhaseType phase, boolean aiTurn) {
        Game game = initAndCreateGame();
        Player ai = game.getPlayers().get(1);
        addCards("Swamp", swamps, ai);
        addCardToZone(reanimator, ai, ZoneType.Hand);
        Card wurm = addCardToZone("Worldspine Wurm", ai, ZoneType.Library);
        game.getPhaseHandler().devModeSet(phase, aiTurn ? ai : game.getPlayers().get(0));

        game.getAction().moveToGraveyard(wurm, null);
        game.getTriggerHandler().runWaitingTriggers();
        game.getStack().addAllTriggeredAbilitiesToStack();
        AssertJUnit.assertFalse("shuffle trigger should be on the stack", game.getStack().isEmpty());

        java.util.List<SpellAbility> chosen = ((forge.ai.PlayerControllerAi) ai.getController()).getAi().chooseSpellAbilityToPlay();
        return chosen == null || chosen.isEmpty() ? null : chosen.get(0).getHostCard().getName();
    }

    @Test
    public void testNecromancyRespondsToWorldspineShuffleTrigger() {
        AssertJUnit.assertEquals("Necromancy", respondToWorldspineTrigger("Necromancy", 3, PhaseType.MAIN1, true));
    }

    @Test
    public void testShallowGraveRespondsToWorldspineShuffleTriggerBeforeCombat() {
        AssertJUnit.assertEquals("Shallow Grave", respondToWorldspineTrigger("Shallow Grave", 2, PhaseType.MAIN1, true));
    }

    @Test
    public void testCorpseDanceRespondsToWorldspineShuffleTriggerBeforeCombat() {
        AssertJUnit.assertEquals("Corpse Dance", respondToWorldspineTrigger("Corpse Dance", 3, PhaseType.MAIN1, true));
    }

    @Test
    public void testShallowGraveRespondsToWorldspineShuffleTriggerInOpponentsEndStep() {
        AssertJUnit.assertEquals("Shallow Grave", respondToWorldspineTrigger("Shallow Grave", 2, PhaseType.END_OF_TURN, false));
    }

    @Test
    public void testShallowGraveDoesNotWasteWorldspineInOpponentsMainPhase() {
        AssertJUnit.assertNull(respondToWorldspineTrigger("Shallow Grave", 2, PhaseType.MAIN2, false));
    }

    @Test
    public void testCorpseDanceDoesNotWasteWorldspineAfterOwnCombat() {
        AssertJUnit.assertNull(respondToWorldspineTrigger("Corpse Dance", 3, PhaseType.MAIN2, true));
    }

    // ---------------- Skullclamp ----------------

    @Test
    public void testSkullclampEquipsTokenItKills() {
        Game game = initAndCreateGame();
        Player ai = game.getPlayers().get(1);
        Card clamp = addCard("Skullclamp", ai);
        Card token = addToken("w_1_1_citizen", ai);
        addCard("Serra Angel", ai);
        addCards("Plains", 2, ai);
        game.getPhaseHandler().devModeSet(PhaseType.MAIN2, ai);
        game.getAction().checkStateEffects(true);

        SpellAbility equip = findSAWithPrefix(clamp, "Equip");
        equip.setActivatingPlayer(ai);
        AiAbilityDecision d = SpellApiToAi.Converter.get(ApiType.Attach).canPlayWithSubs(ai, equip);
        AssertJUnit.assertTrue("AI should equip Skullclamp", d.willingToPlay());
        AssertJUnit.assertEquals("onto the 1/1 token to draw two", token, equip.getTargetCard());
    }

    // ---------------- Broadside Bombardiers ----------------

    private SpellAbility boast(Card bombardiers, Player ai) {
        SpellAbility sa = bombardiers.getSpellAbilities().stream()
                .filter(s -> s.getApi() == ApiType.DealDamage).findFirst().orElseThrow();
        sa.setActivatingPlayer(ai);
        return sa;
    }

    @Test
    public void testBombardiersGoesFaceWhenLethal() {
        Game game = initAndCreateGame();
        Player ai = game.getPlayers().get(1);
        Player opp = game.getPlayers().get(0);
        opp.setLife(4, null);
        Card bombardiers = addCard("Broadside Bombardiers", ai);
        addToken("w_1_1_citizen", ai);              // 2 damage: not enough
        Card bears = addCard("Grizzly Bears", ai);   // 2 + 2 = 4: lethal
        game.getAction().checkStateEffects(true);

        SpellAbility sa = boast(bombardiers, ai);
        AssertJUnit.assertTrue(SpecialCardAi.BroadsideBombardiers.consider(ai, sa).willingToPlay());
        AssertJUnit.assertEquals(opp, sa.getTargets().getFirstTargetedPlayer());
        AssertJUnit.assertEquals(bears, ComputerUtil.getPlannedSacrifice(bombardiers));
    }

    @Test
    public void testBombardiersTradesTokenForBiggerCreature() {
        Game game = initAndCreateGame();
        Player ai = game.getPlayers().get(1);
        Player opp = game.getPlayers().get(0);
        Card bombardiers = addCard("Broadside Bombardiers", ai);
        Card token = addToken("w_1_1_citizen", ai);   // 2 damage
        Card bigBlocker = addCard("Grizzly Bears", opp); // 2/2, worth more than a 1/1 token
        game.getAction().checkStateEffects(true);

        SpellAbility sa = boast(bombardiers, ai);
        AssertJUnit.assertTrue(SpecialCardAi.BroadsideBombardiers.consider(ai, sa).willingToPlay());
        AssertJUnit.assertEquals(bigBlocker, sa.getTargetCard());
        AssertJUnit.assertEquals(token, ComputerUtil.getPlannedSacrifice(bombardiers));
        // and the actual cost payment sacrifices that token
        CardCollection paid = ComputerUtil.chooseSacrificeType(ai, "Artifact.Other;Creature.Other", sa, null, false, 1, null);
        AssertJUnit.assertEquals(token, paid.getFirst());
    }

    @Test
    public void testBombardiersNeverSacrificesManaRockForATrade() {
        Game game = initAndCreateGame();
        Player ai = game.getPlayers().get(1);
        Player opp = game.getPlayers().get(0);
        Card bombardiers = addCard("Broadside Bombardiers", ai);
        addCard("Sol Ring", ai);
        addCard("Grizzly Bears", opp);
        game.getAction().checkStateEffects(true);

        AssertJUnit.assertFalse(SpecialCardAi.BroadsideBombardiers.consider(ai, boast(bombardiers, ai)).willingToPlay());
    }

    // ---------------- Toxic Deluge / Fire Covenant (pay X life) ----------------

    /** AI's main phase 1 with the given hand card and lands; plays until combat; returns the game. */
    private Game castInMain1(String spell, String[] lands, String[] aiCreatures, String[] oppCreatures, int aiLife) {
        Game game = initAndCreateGame();
        Player human = game.getPlayers().get(0);
        Player ai = game.getPlayers().get(1);
        ai.setLife(aiLife, null);
        for (String l : lands) {
            addCard(l, ai);
        }
        for (String c : aiCreatures) {
            addCard(c, ai).setSickness(false);
        }
        for (String c : oppCreatures) {
            addCard(c, human);
        }
        addCardToZone(spell, ai, ZoneType.Hand);
        game.getPhaseHandler().devModeSet(PhaseType.MAIN1, ai);
        game.getAction().checkStateEffects(true);
        playUntilPhase(game, PhaseType.COMBAT_BEGIN);
        return game;
    }

    private static final String[] SWAMPS = {"Swamp", "Swamp", "Swamp"};

    @Test
    public void testToxicDelugeWipesTwoCreaturesPayingJustEnough() {
        Game game = castInMain1("Toxic Deluge", SWAMPS, new String[0],
                new String[] {"Grizzly Bears", "Grizzly Bears"}, 20);
        Player ai = game.getPlayers().get(1);
        AssertJUnit.assertEquals(0, game.getPlayers().get(0).getCreaturesInPlay().size());
        AssertJUnit.assertEquals("paid X = 2", 18, ai.getLife());
    }

    @Test
    public void testToxicDelugeNotOnOneSmallCreature() {
        Game game = castInMain1("Toxic Deluge", SWAMPS, new String[0], new String[] {"Grizzly Bears"}, 20);
        AssertJUnit.assertEquals(1, game.getPlayers().get(0).getCreaturesInPlay().size());
        AssertJUnit.assertEquals(1, game.getPlayers().get(1).getCardsIn(ZoneType.Hand).size());
    }

    @Test
    public void testToxicDelugeOnOneSmallCreatureAtLowLife() {
        Game game = castInMain1("Toxic Deluge", SWAMPS, new String[0], new String[] {"Grizzly Bears"}, 6);
        AssertJUnit.assertEquals(0, game.getPlayers().get(0).getCreaturesInPlay().size());
    }

    @Test
    public void testToxicDelugeDoesntWipeOurOwnBiggerBoard() {
        Game game = castInMain1("Toxic Deluge", SWAMPS, new String[] {"Grizzly Bears", "Grizzly Bears", "Grizzly Bears"},
                new String[] {"Grizzly Bears", "Grizzly Bears"}, 20);
        AssertJUnit.assertEquals(3, game.getPlayers().get(1).getCreaturesInPlay().size());
    }

    @Test
    public void testFireCovenantSplitsDamageToKillTwo() {
        Game game = castInMain1("Fire Covenant", new String[] {"Swamp", "Mountain", "Mountain"}, new String[0],
                new String[] {"Grizzly Bears", "Llanowar Elves"}, 20);
        AssertJUnit.assertEquals(0, game.getPlayers().get(0).getCreaturesInPlay().size());
        AssertJUnit.assertEquals("paid X = 2 + 1", 17, game.getPlayers().get(1).getLife());
    }

    @Test
    public void testFireCovenantNotOnOneSmallCreature() {
        Game game = castInMain1("Fire Covenant", new String[] {"Swamp", "Mountain", "Mountain"}, new String[0],
                new String[] {"Llanowar Elves"}, 20);
        AssertJUnit.assertEquals(1, game.getPlayers().get(0).getCreaturesInPlay().size());
    }

    // ---------------- The One Ring ----------------

    @Test
    public void testOneRingIsCast() {
        Game game = castInMain1("The One Ring", new String[] {"Island", "Island", "Island", "Island"}, new String[0],
                new String[0], 20);
        playUntilPhase(game, PhaseType.END_OF_TURN);
        AssertJUnit.assertEquals(1, countCardsWithName(game, "The One Ring", ZoneType.Battlefield));
    }

    // ---------------- Mox Poison ----------------

    private Game moxPoisonGame(int poison, boolean withIsland) {
        Game game = initAndCreateGame();
        Player ai = game.getPlayers().get(1);
        ai.setPoisonCounters(poison, game.getPlayers().get(0));
        addCard("Mox Poison", ai);
        if (withIsland) {
            addCard("Island", ai);
        }
        addCardToZone(withIsland ? "Fugitive Wizard" : "Savannah Lions", ai, ZoneType.Hand);
        game.getPhaseHandler().devModeSet(PhaseType.MAIN1, ai);
        game.getAction().checkStateEffects(true);
        playUntilPhase(game, PhaseType.END_OF_TURN);
        return game;
    }

    @Test
    public void testMoxPoisonNeverGivesTheTenthPoison() {
        Game game = moxPoisonGame(8, false);
        Player ai = game.getPlayers().get(1);
        AssertJUnit.assertFalse(game.isGameOver());
        AssertJUnit.assertEquals(8, ai.getPoisonCounters());
        AssertJUnit.assertEquals(0, countCardsWithName(game, "Savannah Lions", ZoneType.Battlefield));
    }

    @Test
    public void testMoxPoisonUsedAfterOtherSources() {
        Game game = moxPoisonGame(0, true);
        Player ai = game.getPlayers().get(1);
        // a blue one-drop is paid with the Island, not the Mox
        AssertJUnit.assertEquals(1, countCardsWithName(game, "Fugitive Wizard", ZoneType.Battlefield));
        AssertJUnit.assertEquals(0, ai.getPoisonCounters());
    }

    // ---------------- Blocking Blightsteel Colossus (11/11 trample infect) ----------------

    /** The AI (with `poison` poison and `bears` untapped 2/2s) blocks an attacking Blightsteel; returns its blockers. */
    private int blightsteelBlockers(int poison, int bears) {
        Game game = initAndCreateGame();
        Player opp = game.getPlayers().get(0);
        Player ai = game.getPlayers().get(1);
        ai.setPoisonCounters(poison, opp);
        Card colossus = addCard("Blightsteel Colossus", opp);
        colossus.setSickness(false);
        for (int i = 0; i < bears; i++) {
            addCard("Grizzly Bears", ai).setSickness(false);
        }
        game.getPhaseHandler().devModeSet(PhaseType.COMBAT_DECLARE_ATTACKERS, opp);
        forge.game.combat.Combat combat = new forge.game.combat.Combat(opp);
        combat.addAttacker(colossus, ai);
        new forge.ai.AiBlockController(ai, false).assignBlockersForCombat(combat);
        return combat.getBlockers(colossus).size();
    }

    @Test
    public void testBlightsteelChumpedByOneBearAtNoPoison() {
        // 11 infect - 2 absorbed = 9 poison: alive, and only one creature lost
        AssertJUnit.assertEquals(1, blightsteelBlockers(0, 5));
    }

    @Test
    public void testBlightsteelBlockedByJustEnoughAtFivePoison() {
        // at 5 poison, 4 more is the most we can take: blockers must soak 7, so four 2/2s
        AssertJUnit.assertEquals(4, blightsteelBlockers(5, 6));
    }

    // ---------------- Group 1: quick behaviour checks ----------------

    private Game aiMain1(String[] aiBattlefield, String[] aiHand, String[] oppBattlefield) {
        return aiMain1(aiBattlefield, aiHand, oppBattlefield, null);
    }

    /** setup runs before state-based actions (put the loyalty / +1/+1 counters on here) */
    private Game aiMain1(String[] aiBattlefield, String[] aiHand, String[] oppBattlefield,
            java.util.function.Consumer<Game> setup) {
        Game game = initAndCreateGame();
        Player human = game.getPlayers().get(0);
        Player ai = game.getPlayers().get(1);
        for (String c : aiBattlefield) {
            Card card = addCard(c, ai);
            card.setSickness(false);
        }
        for (String c : aiHand) {
            addCardToZone(c, ai, ZoneType.Hand);
        }
        for (String c : oppBattlefield) {
            addCard(c, human).setSickness(false);
        }
        fillLibrary(ai, 20);
        fillLibrary(human, 20);
        game.getPhaseHandler().devModeSet(PhaseType.MAIN1, ai);
        if (setup != null) {
            setup.accept(game);
        }
        game.getAction().checkStateEffects(true);
        return game;
    }

    private static String[] lands(String land, int n) {
        String[] a = new String[n];
        java.util.Arrays.fill(a, land);
        return a;
    }

    private static String[] concat(String[] a, String... b) {
        String[] r = java.util.Arrays.copyOf(a, a.length + b.length);
        System.arraycopy(b, 0, r, a.length, b.length);
        return r;
    }

    @Test
    public void testOuroboroidCastBeforeCombat() {
        Game game = aiMain1(lands("Forest", 4), new String[] {"Ouroboroid"}, new String[0]);
        playUntilPhase(game, PhaseType.COMBAT_BEGIN);
        AssertJUnit.assertEquals(1, countCardsWithName(game, "Ouroboroid", ZoneType.Battlefield));
    }

    @Test
    public void testSamutCastBeforeCombat() {
        Game game = aiMain1(concat(lands("Mountain", 3), "Plains", "Plains"), new String[] {"Samut, Hazoret's Champion"},
                new String[0]);
        playUntilPhase(game, PhaseType.COMBAT_BEGIN);
        AssertJUnit.assertEquals(1, countCardsWithName(game, "Samut, Hazoret's Champion", ZoneType.Battlefield));
    }

    @Test
    public void testCreatureCastBeforeCombatWithSamutOut() {
        Game game = aiMain1(concat(lands("Forest", 2), "Samut, Hazoret's Champion"), new String[] {"Grizzly Bears"},
                new String[0]);
        playUntilPhase(game, PhaseType.COMBAT_BEGIN);
        AssertJUnit.assertEquals(1, countCardsWithName(game, "Grizzly Bears", ZoneType.Battlefield));
    }

    @Test
    public void testOnceUponATimeCastFirstInMain1() {
        Game game = aiMain1(lands("Forest", 1), new String[] {"Once Upon a Time"}, new String[0]);
        playUntilPhase(game, PhaseType.COMBAT_BEGIN);
        AssertJUnit.assertEquals(1, countCardsWithName(game, "Once Upon a Time", ZoneType.Graveyard));
    }

    @Test
    public void testGitaxianProbeCastPayingLife() {
        Game game = aiMain1(new String[0], new String[] {"Gitaxian Probe"}, new String[0]);
        playUntilPhase(game, PhaseType.END_OF_TURN);
        AssertJUnit.assertEquals(1, countCardsWithName(game, "Gitaxian Probe", ZoneType.Graveyard));
        AssertJUnit.assertEquals(18, game.getPlayers().get(1).getLife());
    }

    @Test
    public void testHeadlinerScarlettTargetsTheOpponent() {
        Game game = aiMain1(lands("Mountain", 4), new String[] {"Headliner Scarlett"}, new String[] {"Grizzly Bears"});
        playUntilPhase(game, PhaseType.COMBAT_BEGIN);
        Player human = game.getPlayers().get(0);
        AssertJUnit.assertEquals(1, countCardsWithName(game, "Headliner Scarlett", ZoneType.Battlefield));
        // the bears can't block this turn
        Card bears = findCardWithName(game, "Grizzly Bears");
        AssertJUnit.assertFalse(forge.game.combat.CombatUtil.canBlock(bears));
        AssertJUnit.assertNotNull(human);
    }

    @Test
    public void testMinscAndBooPlusOneOverSacrificingBoo() {
        Game game = aiMain1(new String[] {"Minsc & Boo, Timeless Heroes"}, new String[0], new String[] {"Grizzly Bears"},
                g -> findCardWithName(g, "Minsc & Boo, Timeless Heroes").setCounters(forge.game.card.CounterEnumType.LOYALTY, 3));
        Card minsc = findCardWithName(game, "Minsc & Boo, Timeless Heroes");
        Card boo = addToken("boo", game.getPlayers().get(1));
        if (boo != null) {
            boo.setSickness(false);
        }
        playUntilPhase(game, PhaseType.COMBAT_BEGIN);
        AssertJUnit.assertEquals("used +1", 4, minsc.getCounters(forge.game.card.CounterEnumType.LOYALTY));
    }

    @Test
    public void testWalkingBallistaDoesntChipAPlaneswalker() {
        Game game = aiMain1(new String[] {"Walking Ballista"}, new String[0], new String[] {"Jace, the Mind Sculptor"}, g -> {
            findCardWithName(g, "Walking Ballista").setCounters(forge.game.card.CounterEnumType.P1P1, 1);
            findCardWithName(g, "Jace, the Mind Sculptor").setCounters(forge.game.card.CounterEnumType.LOYALTY, 3);
        });
        Card jace = findCardWithName(game, "Jace, the Mind Sculptor");
        playUntilPhase(game, PhaseType.COMBAT_BEGIN);
        AssertJUnit.assertEquals(3, jace.getCounters(forge.game.card.CounterEnumType.LOYALTY));
    }

    @Test
    public void testEmperorOfBonesDoesntAdaptWithNothingExiled() {
        Game game = aiMain1(concat(lands("Swamp", 2), "Emperor of Bones"), new String[0], new String[0]);
        playUntilPhase(game, PhaseType.END_OF_TURN);
        Card emperor = findCardWithName(game, "Emperor of Bones");
        AssertJUnit.assertEquals(0, emperor.getCounters(forge.game.card.CounterEnumType.P1P1));
    }

    @Test
    public void testPestInfestationForTokensWithNoTargets() {
        Game game = aiMain1(lands("Forest", 6), new String[] {"Pest Infestation"}, new String[0]);
        playUntilPhase(game, PhaseType.END_OF_TURN);
        AssertJUnit.assertTrue("made pests", game.getPlayers().get(1).getCreaturesInPlay().size() >= 4);
    }

    /** Plunderer's upkeep: returns whether the AI made a Treasure. */
    private boolean plundererMakesTreasure(String[] aiBattlefield, String[] aiHand, int oppLife, int turn) {
        Game game = initAndCreateGame();
        Player opp = game.getPlayers().get(0);
        Player ai = game.getPlayers().get(1);
        opp.setLife(oppLife, null);
        addCard("Generous Plunderer", ai).setSickness(false);
        for (String c : aiBattlefield) {
            addCard(c, ai).setSickness(false);
        }
        for (String c : aiHand) {
            addCardToZone(c, ai, ZoneType.Hand);
        }
        fillLibrary(ai, 10);
        game.getPhaseHandler().devModeSet(PhaseType.UNTAP, ai);
        try {
            java.lang.reflect.Field f = forge.game.phase.PhaseHandler.class.getDeclaredField("turn");
            f.setAccessible(true);
            f.setInt(game.getPhaseHandler(), turn);
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
        playUntilPhase(game, PhaseType.MAIN1);
        return ai.getCardsIn(ZoneType.Battlefield).stream().anyMatch(c -> c.getType().hasSubtype("Treasure"));
    }

    @Test
    public void testGenerousPlundererTreasureForLethal() {
        // Plunderer 2/2 menace + Bears 2, plus 1 for their new Treasure = 5
        AssertJUnit.assertTrue(plundererMakesTreasure(new String[] {"Grizzly Bears"}, new String[0], 5, 3));
    }

    @Test
    public void testGenerousPlundererTreasureToCastASpell() {
        AssertJUnit.assertTrue(plundererMakesTreasure(new String[] {"Mountain"}, new String[] {"Grizzly Bears"}, 20, 3));
    }

    @Test
    public void testGenerousPlundererTreasureLateInTheGame() {
        AssertJUnit.assertTrue(plundererMakesTreasure(new String[0], new String[0], 20, 14));
    }

    @Test
    public void testGenerousPlundererNoTreasureOtherwise() {
        AssertJUnit.assertFalse(plundererMakesTreasure(new String[] {"Mountain"}, new String[] {"Shock"}, 20, 3));
    }

    // ---------------- Group 1, part 2 ----------------

    @Test
    public void testQuestingBeastAttacksThePlayerNotThePlaneswalker() {
        // its damage to the player is dealt to their planeswalker too
        Game game = aiMain1(new String[] {"Questing Beast"}, new String[0], new String[] {"Jace, the Mind Sculptor"},
                g -> findCardWithName(g, "Jace, the Mind Sculptor").setCounters(forge.game.card.CounterEnumType.LOYALTY, 3));
        playUntilPhase(game, PhaseType.COMBAT_DECLARE_BLOCKERS);
        Card beast = findCardWithName(game, "Questing Beast");
        AssertJUnit.assertNotNull("attacking", game.getCombat());
        AssertJUnit.assertEquals(game.getPlayers().get(0), game.getCombat().getDefenderByAttacker(beast));
    }

    @Test
    public void testRagavanDashedWhenItConnects() {
        // later in the game, with nothing to block: dash for the haste attack (it stays safe in hand)
        Game game = aiMain1(lands("Mountain", 2), new String[] {"Ragavan, Nimble Pilferer"}, new String[0],
                g -> setTurn(g, 5));
        playUntilPhase(game, PhaseType.MAIN2);
        Player ai = game.getPlayers().get(1);
        AssertJUnit.assertTrue("got a Treasure from attacking",
                ai.getCardsIn(ZoneType.Battlefield).stream().anyMatch(c -> c.getType().hasSubtype("Treasure")));
    }

    @Test
    public void testSolitudeHardCastWithTheMana() {
        Game game = aiMain1(lands("Plains", 5), new String[] {"Solitude", "Swords to Plowshares"},
                new String[] {"Tarmogoyf"});
        playUntilPhase(game, PhaseType.END_OF_TURN);
        AssertJUnit.assertEquals("hard cast, not evoked", 1, countCardsWithName(game, "Solitude", ZoneType.Battlefield));
    }

    @Test
    public void testFuryHardCastWithTheMana() {
        Game game = aiMain1(lands("Mountain", 5), new String[] {"Fury", "Inferno Titan"},
                new String[] {"Tarmogoyf", "Grizzly Bears"});
        playUntilPhase(game, PhaseType.END_OF_TURN);
        AssertJUnit.assertEquals("hard cast, not evoked", 1, countCardsWithName(game, "Fury", ZoneType.Battlefield));
    }

    @Test
    public void testDeathGreeterBacksUpAnotherAttacker() {
        Game game = aiMain1(concat(lands("Mountain", 3), "Grizzly Bears"), new String[] {"Death-Greeter's Champion"},
                new String[0]);
        playUntilPhase(game, PhaseType.COMBAT_DECLARE_BLOCKERS);
        Card bears = findCardWithName(game, "Grizzly Bears");
        AssertJUnit.assertEquals("the +1/+1 counter went on the attacker", 1,
                bears.getCounters(forge.game.card.CounterEnumType.P1P1));
    }

    @Test
    public void testCoriSteelCutterCastBeforeTheOtherSpell() {
        // Cutter first, so the cheap spell is the second spell and makes a Monk
        Game game = aiMain1(lands("Mountain", 3), new String[] {"Cori-Steel Cutter", "Goblin Guide"}, new String[0]);
        playUntilPhase(game, PhaseType.END_OF_TURN);
        Player ai = game.getPlayers().get(1);
        AssertJUnit.assertTrue("made a Monk",
                ai.getCreaturesInPlay().stream().anyMatch(c -> c.getType().hasCreatureType("Monk")));
    }

    @Test
    public void testMishrasWorkshopNotPlayedInACreatureDeck() {
        Game game = aiMain1(new String[0], new String[] {"Mishra's Workshop", "Plains", "Savannah Lions",
                "Thalia, Guardian of Thraben"}, new String[0]);
        playUntilPhase(game, PhaseType.END_OF_TURN);
        AssertJUnit.assertEquals(1, countCardsWithName(game, "Plains", ZoneType.Battlefield));
        AssertJUnit.assertEquals(0, countCardsWithName(game, "Mishra's Workshop", ZoneType.Battlefield));
    }

    @Test
    public void testSurveilLandPlayedOnTurnOne() {
        Game game = aiMain1(new String[0], new String[] {"Meticulous Archive", "Island", "Phantom Warrior"}, new String[0]);
        playUntilPhase(game, PhaseType.END_OF_TURN);
        AssertJUnit.assertEquals(1, countCardsWithName(game, "Meticulous Archive", ZoneType.Battlefield));
    }

    @Test
    public void testLutriStaysOutWhenThereIsSomethingToCast() {
        Game game = aiMain1(lands("Island", 3), new String[] {"Phantom Warrior"}, new String[0], g -> {
            Player ai = g.getPlayers().get(1);
            Card lutri = createCard("Lutri, the Spellchaser", ai);
            ai.getZone(ZoneType.Command).add(lutri);
            ai.getZone(ZoneType.Command).add(Player.createCompanionEffect(lutri));
        });
        playUntilPhase(game, PhaseType.END_OF_TURN);
        AssertJUnit.assertEquals("Lutri still in the command zone", 1,
                countCardsWithName(game, "Lutri, the Spellchaser", ZoneType.Command));
    }

    private static void setTurn(Game game, int turn) {
        try {
            java.lang.reflect.Field f = forge.game.phase.PhaseHandler.class.getDeclaredField("turn");
            f.setAccessible(true);
            f.setInt(game.getPhaseHandler(), turn);
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
    }

    @Test
    public void testLutriPutIntoHandWhenNothingElseToCast() {
        Game game = aiMain1(lands("Island", 3), new String[0], new String[0], g -> {
            Player ai = g.getPlayers().get(1);
            Card lutri = createCard("Lutri, the Spellchaser", ai);
            ai.getZone(ZoneType.Command).add(lutri);
            ai.getZone(ZoneType.Command).add(Player.createCompanionEffect(lutri));
        });
        playUntilPhase(game, PhaseType.END_OF_TURN);
        AssertJUnit.assertEquals(0, countCardsWithName(game, "Lutri, the Spellchaser", ZoneType.Command));
    }

    @Test
    public void testFetchForTheSurveilLandAtTheOpponentsEndStep() {
        // nothing to spend mana on: crack the fetch in the opponent's end step for the tapped surveil land
        Game game = initAndCreateGame();
        Player human = game.getPlayers().get(0);
        Player ai = game.getPlayers().get(1);
        addCard("Polluted Delta", ai);
        addCard("Island", ai);
        fillLibrary(ai, 10);
        addCardToZone("Undercity Sewers", ai, ZoneType.Library);
        addCardToZone("Island", ai, ZoneType.Library);
        game.getPhaseHandler().devModeSet(PhaseType.MAIN2, human);
        game.getAction().checkStateEffects(true);
        playUntilPhase(game, PhaseType.CLEANUP);
        AssertJUnit.assertEquals("cracked at the end step", 1, countCardsWithName(game, "Polluted Delta", ZoneType.Graveyard));
        AssertJUnit.assertEquals("for the surveil land", 1, countCardsWithName(game, "Undercity Sewers", ZoneType.Battlefield));
    }

    @Test
    public void testSolitudeHardCastWithFlashOnTheOpponentsTurn() {
        Game game = initAndCreateGame();
        Player human = game.getPlayers().get(0);
        Player ai = game.getPlayers().get(1);
        addCards("Plains", 5, ai);
        addCardToZone("Solitude", ai, ZoneType.Hand);
        addCardToZone("Elesh Norn, Grand Cenobite", ai, ZoneType.Hand); // white pitch card it can't cast
        Card goyf = addCard("Tarmogoyf", human);
        goyf.setSickness(false);
        addCard("Craw Wurm", human).setSickness(false);
        fillLibrary(ai, 10);
        fillLibrary(human, 10);
        game.getPhaseHandler().devModeSet(PhaseType.MAIN1, human);
        game.getAction().checkStateEffects(true);
        playUntilPhase(game, PhaseType.END_OF_TURN);
        System.out.println("SOLSTATE " + gameStateToString(game));
        AssertJUnit.assertEquals("Elesh Norn not pitched", 1, countCardsWithName(game, "Elesh Norn, Grand Cenobite", ZoneType.Hand));
        AssertJUnit.assertEquals("Solitude hard cast", 1, countCardsWithName(game, "Solitude", ZoneType.Battlefield));
    }

    // ---------------- Psychic Frog ----------------

    /** The opponent's Psychic Frog (with `oppHand` cards in their hand) attacks; returns the AI's blockers of it. */
    private java.util.List<String> frogBlockers(int oppHand, String... aiCreatures) {
        Game game = initAndCreateGame();
        Player opp = game.getPlayers().get(0);
        Player ai = game.getPlayers().get(1);
        Card frog = addCard("Psychic Frog", opp);
        frog.setSickness(false);
        for (int i = 0; i < oppHand; i++) {
            addCardToZone("Island", opp, ZoneType.Hand);
        }
        for (String c : aiCreatures) {
            addCard(c, ai).setSickness(false);
        }
        game.getPhaseHandler().devModeSet(PhaseType.COMBAT_DECLARE_ATTACKERS, opp);
        forge.game.combat.Combat combat = new forge.game.combat.Combat(opp);
        combat.addAttacker(frog, ai);
        new forge.ai.AiBlockController(ai, false).assignBlockersForCombat(combat);
        java.util.List<String> names = new java.util.ArrayList<>();
        for (Card b : combat.getBlockers(frog)) {
            names.add(b.getName());
        }
        return names;
    }

    @Test
    public void testFrogNotBlockedByAThreeThreeIntoAFullHand() {
        // with three cards to discard the Frog grows to 4/5 and eats the 3/3
        AssertJUnit.assertFalse(frogBlockers(3, "Centaur Courser").contains("Centaur Courser"));
    }

    @Test
    public void testFrogChumpedByAOneOneToStopTheDraw() {
        AssertJUnit.assertEquals(java.util.List.of("Memnite"), frogBlockers(3, "Centaur Courser", "Memnite"));
    }

    @Test
    public void testNoBoltOnAFrogThatCanDiscardOutOfIt() {
        Game game = aiMain1(new String[] {"Mountain"}, new String[] {"Lightning Bolt"}, new String[] {"Psychic Frog"},
                g -> {
                    for (int i = 0; i < 2; i++) {
                        addCardToZone("Island", g.getPlayers().get(0), ZoneType.Hand);
                    }
                });
        playUntilPhase(game, PhaseType.END_OF_TURN);
        AssertJUnit.assertEquals(0, countCardsWithName(game, "Psychic Frog", ZoneType.Graveyard));
        AssertJUnit.assertEquals("Bolt kept", 1, countCardsWithName(game, "Lightning Bolt", ZoneType.Hand));
    }

    @Test
    public void testBoltOnAFrogWithNothingToDiscard() {
        Game game = aiMain1(new String[] {"Mountain"}, new String[] {"Lightning Bolt"}, new String[] {"Psychic Frog"});
        playUntilPhase(game, PhaseType.END_OF_TURN);
        AssertJUnit.assertEquals(1, countCardsWithName(game, "Psychic Frog", ZoneType.Graveyard));
    }

    @Test
    public void testFrogFliesOverABlockerToDraw() {
        Game game = aiMain1(new String[] {"Psychic Frog"}, new String[0], new String[] {"Centaur Courser"}, g -> {
            Player ai = g.getPlayers().get(1);
            for (int i = 0; i < 3; i++) {
                addCardToZone("Runeclaw Bear", ai, ZoneType.Graveyard);
            }
        });
        int handBefore = game.getPlayers().get(1).getCardsIn(ZoneType.Hand).size();
        playUntilPhase(game, PhaseType.MAIN2);
        AssertJUnit.assertEquals("hit for 1", 19, game.getPlayers().get(0).getLife());
        AssertJUnit.assertEquals("and drew", handBefore + 1, game.getPlayers().get(1).getCardsIn(ZoneType.Hand).size());
    }

    @Test
    public void testOwnFrogDoesntDieAttackingIntoAThreeThree() {
        // it may attack counting on its discards, but then it has to make them
        Game game = aiMain1(new String[] {"Psychic Frog"}, new String[] {"Island", "Island", "Island"},
                new String[] {"Centaur Courser"});
        playUntilPhase(game, PhaseType.MAIN2);
        AssertJUnit.assertEquals("Frog alive", 1, countCardsWithName(game, "Psychic Frog", ZoneType.Battlefield));
    }
}
