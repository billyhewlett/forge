package forge.ai.ability;

import forge.ai.AiAbilityDecision;
import forge.ai.AiPlayDecision;
import forge.game.player.Player;
import forge.game.spellability.SpellAbility;

public class RevealHandAi extends RevealAiBase {

    /* (non-Javadoc)
     * @see forge.card.abilityfactory.SpellAiLogic#canPlayAI(forge.game.player.Player, java.util.Map, forge.card.spellability.SpellAbility)
     */
    @Override
    protected AiAbilityDecision checkApiLogic(final Player ai, final SpellAbility sa) {
        // a cantrip (Gitaxian Probe) is worth casting for the card even into an empty hand
        final boolean cantrip = sa.getSubAbility() != null && sa.getSubAbility().getApi() == forge.game.ability.ApiType.Draw;
        if (cantrip && sa.usesTargeting()) {
            sa.resetTargets();
            final forge.game.player.PlayerCollection opps =
                    ai.getOpponents().filter(forge.game.player.PlayerPredicates.isTargetableBy(sa));
            if (!opps.isEmpty()) {
                sa.getTargets().add(opps.max(forge.game.player.PlayerPredicates.compareByZoneSize(forge.game.zone.ZoneType.Hand)));
                return new AiAbilityDecision(100, AiPlayDecision.WillPlay);
            }
        }
        if (!revealHandTargetAI(ai, sa, false)) {
            return new AiAbilityDecision(0, AiPlayDecision.TargetingFailed);
        }

        if (playReusable(ai, sa)) {
            return new AiAbilityDecision(100, AiPlayDecision.WillPlay);
        }

        return super.checkApiLogic(ai, sa);
    }

    @Override
    protected AiAbilityDecision doTriggerNoCost(Player ai, SpellAbility sa, boolean mandatory) {
        if (revealHandTargetAI(ai, sa, mandatory)) {
            return new AiAbilityDecision(100, AiPlayDecision.WillPlay);
        } else {
            return new AiAbilityDecision(0, AiPlayDecision.CantPlayAi);
        }
    }
}
