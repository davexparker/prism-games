package strat;

import static org.junit.jupiter.api.Assertions.*;

import java.util.Arrays;
import java.util.BitSet;
import java.util.List;

import org.junit.jupiter.api.Test;

import explicit.Distribution;
import explicit.SMGSimple;
import prism.Evaluator;
import prism.PrismException;

/**
 * Tests for {@link Strategy#restrictTo(BitSet)}: taking part of a game strategy.
 */
public class StrategyRestrictToTest
{
	/**
	 * SMG with three players: state s (for s = 0, 1, 2) is owned by player s and has
	 * choices "a" (to state 3) and "b" (a self-loop); state 3 is owned by no player
	 * and has a single choice "c" (a self-loop).
	 */
	private SMGSimple<Double> buildSMG()
	{
		SMGSimple<Double> smg = new SMGSimple<>(4);
		smg.addInitialState(0);
		for (int s = 0; s < 3; s++) {
			smg.addActionLabelledChoice(s, dirac(3), "a");
			smg.addActionLabelledChoice(s, dirac(s), "b");
			smg.setPlayer(s, s);
		}
		smg.addActionLabelledChoice(3, dirac(3), "c");
		smg.setPlayer(3, -1);
		smg.getPlayerInfo().setPlayerNames(Arrays.asList("p1", "p2", "p3"));
		return smg;
	}

	private Distribution<Double> dirac(int s)
	{
		Distribution<Double> distr = new Distribution<>(Evaluator.forDouble());
		distr.add(s, 1.0);
		return distr;
	}

	private static BitSet players(int... ps)
	{
		BitSet bs = new BitSet();
		for (int p : ps) {
			bs.set(p);
		}
		return bs;
	}

	/**
	 * A profile, as for a zero-sum property with coalition {p1}: coalitions [{p1}, {p2,p3}].
	 * Picks "a" in state 0, "b" in states 1 and 2, and "c" in state 3.
	 */
	private MDStrategyArray<Double> buildProfile()
	{
		MDStrategyArray<Double> strat = new MDStrategyArray<>(buildSMG(), new int[] { 0, 1, 1, 0 });
		strat.setPlayers(Arrays.asList(players(0), players(1, 2)));
		return strat;
	}

	@Test
	public void testRestrictToCoalition() throws PrismException
	{
		MDStrategyArray<Double> profile = buildProfile();
		Strategy<Double> part = profile.restrictTo(players(0));
		assertEquals(players(0), part.players());
		assertEquals(List.of(players(0)), part.coalitions());
		assertFalse(part.isProfile());
		assertEquals("a", part.getChoiceAction(0, -1));
		assertEquals(0, part.getChoiceIndex(0, -1));
		for (int s = 1; s < 3; s++) {
			assertSame(StrategyInfo.OTHER_PLAYER, part.getChoiceAction(s, -1));
			assertEquals(StrategyInfo.OTHER_PLAYER_INDEX, part.getChoiceIndex(s, -1));
			assertFalse(part.decidesFor(s, -1));
		}
		// States owned by no player keep their decisions
		assertEquals("c", part.getChoiceAction(3, -1));
		assertEquals(StrategyInfo.Memory.NONE, part.memory());
	}

	@Test
	public void testRestrictToOpponents() throws PrismException
	{
		MDStrategyArray<Double> profile = buildProfile();
		Strategy<Double> part = profile.restrictTo(players(1, 2));
		assertEquals(players(1, 2), part.players());
		assertEquals(List.of(players(1, 2)), part.coalitions());
		assertEquals(List.of("p2", "p3"), part.playerNames());
		assertSame(StrategyInfo.OTHER_PLAYER, part.getChoiceAction(0, -1));
		assertEquals("b", part.getChoiceAction(1, -1));
		assertEquals("b", part.getChoiceAction(2, -1));
		assertEquals("c", part.getChoiceAction(3, -1));
	}

	@Test
	public void testRestrictDoesNotChangeOriginal() throws PrismException
	{
		MDStrategyArray<Double> profile = buildProfile();
		profile.restrictTo(players(0));
		profile.restrictTo(players(1, 2));
		assertEquals(players(0, 1, 2), profile.players());
		assertEquals(List.of(players(0), players(1, 2)), profile.coalitions());
		assertTrue(profile.isProfile());
		assertEquals("a", profile.getChoiceAction(0, -1));
		assertEquals("b", profile.getChoiceAction(1, -1));
		assertEquals("b", profile.getChoiceAction(2, -1));
	}

	@Test
	public void testPartsMakeUpProfile() throws PrismException
	{
		// Each state is decided by exactly one of the parts, as in the profile
		// (or by both, for states owned by no player)
		MDStrategyArray<Double> profile = buildProfile();
		Strategy<Double> partA = profile.restrictTo(players(0));
		Strategy<Double> partB = profile.restrictTo(players(1, 2));
		for (int s = 0; s < 4; s++) {
			Object decision = partA.decidesFor(s, -1) ? partA.getChoiceAction(s, -1) : partB.getChoiceAction(s, -1);
			assertEquals(profile.getChoiceAction(s, -1), decision);
			assertTrue(partA.decidesFor(s, -1) || partB.decidesFor(s, -1));
		}
	}

	@Test
	public void testRestrictToAllPlayers() throws PrismException
	{
		MDStrategyArray<Double> profile = buildProfile();
		assertSame(profile, profile.restrictTo(players(0, 1, 2)));
	}

	@Test
	public void testRestrictTwice() throws PrismException
	{
		MDStrategyArray<Double> profile = buildProfile();
		Strategy<Double> part = profile.restrictTo(players(1, 2));
		assertSame(part, part.restrictTo(players(1, 2)));
		// The part no longer decides for p1
		assertThrows(PrismException.class, () -> part.restrictTo(players(0)));
	}

	@Test
	public void testRestrictErrors()
	{
		MDStrategyArray<Double> profile = buildProfile();
		// Splitting a coalition
		assertThrows(PrismException.class, () -> profile.restrictTo(players(1)));
		assertThrows(PrismException.class, () -> profile.restrictTo(players(0, 2)));
		// No players
		assertThrows(PrismException.class, () -> profile.restrictTo(players()));
		// A player not in the model
		assertThrows(PrismException.class, () -> profile.restrictTo(players(3)));
	}

	@Test
	public void testRestrictCoalitionStrategy() throws PrismException
	{
		// A strategy for one coalition, {p1,p2}, can only be restricted to all of it
		MDStrategyArray<Double> strat = new MDStrategyArray<>(buildSMG(), new int[] { 0, 1, 1, 0 });
		strat.setPlayers(Arrays.asList(players(0, 1)));
		assertSame(strat, strat.restrictTo(players(0, 1)));
		assertThrows(PrismException.class, () -> strat.restrictTo(players(0)));
	}

	@Test
	public void testRestrictRandomised() throws PrismException
	{
		MRStrategy<Double> strat = new MRStrategy<>(buildSMG());
		for (int s = 0; s < 3; s++) {
			strat.setChoiceProbability(s, 0, 0.5);
			strat.setChoiceProbability(s, 1, 0.5);
		}
		strat.setChoiceProbability(3, 0, 1.0);
		strat.setPlayers(Arrays.asList(players(0), players(1, 2)));
		Strategy<Double> part = strat.restrictTo(players(1, 2));
		assertSame(StrategyInfo.OTHER_PLAYER, part.getChoiceAction(0, -1));
		assertEquals(0.5, part.getChoiceActionProbability(1, -1, "a"), 1e-12);
		assertEquals(0.5, strat.getChoiceActionProbability(0, -1, "a"), 1e-12);
	}
}
