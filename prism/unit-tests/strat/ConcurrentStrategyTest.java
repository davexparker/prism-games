package strat;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.Arrays;
import java.util.BitSet;
import java.util.Collections;

import org.junit.jupiter.api.Test;

import explicit.CSGSimple;
import explicit.Distribution;
import prism.Evaluator;
import prism.JointAction;
import prism.PrismDevNullLog;
import prism.PrismNotSupportedException;
import strat.StrategyInfo.Correlation;
import strat.StrategyInfo.UndefinedReason;

/**
 * Tests for memoryless strategies of concurrent games (CSGs): randomised ones whose decisions are over
 * joint actions of some of the players ({@link MRStrategy#setActionProbability(int, Object, Object)}),
 * correlation, and taking parts of strategies ({@link StrategyExplicit#restrictTo(BitSet)}).
 */
public class ConcurrentStrategyTest
{
	private static final Object OTHER = StrategyInfo.OTHER_PLAYER;

	/**
	 * CSG with two players: in state 0, p1 picks a or b and p2 picks c or d
	 * (joint actions [a,c] and [b,d] go to state 1, the others stay in 0);
	 * state 1 has a single (idle) self-loop.
	 */
	private CSGSimple<Double> buildCSG()
	{
		CSGSimple<Double> csg = new CSGSimple<>();
		csg.setPlayerNames(Arrays.asList("p1", "p2"));
		csg.addStates(2);
		csg.addInitialState(0);
		csg.addActionLabelledChoice(0, dirac(1), joint("a", "c"));
		csg.addActionLabelledChoice(0, dirac(0), joint("a", "d"));
		csg.addActionLabelledChoice(0, dirac(0), joint("b", "c"));
		csg.addActionLabelledChoice(0, dirac(1), joint("b", "d"));
		csg.addActionLabelledChoice(1, dirac(1), joint(JointAction.IDLE_ACTION, JointAction.IDLE_ACTION));
		return csg;
	}

	private static Distribution<Double> dirac(int s)
	{
		Distribution<Double> distr = new Distribution<>(Evaluator.forDouble());
		distr.add(s, 1.0);
		return distr;
	}

	private static JointAction joint(Object... acts)
	{
		JointAction joint = new JointAction();
		joint.addAll(Arrays.asList(acts));
		return joint;
	}

	private static BitSet players(int... ps)
	{
		BitSet bs = new BitSet();
		for (int p : ps) {
			bs.set(p);
		}
		return bs;
	}

	/** A strategy for p1 only: a or b with probability 1/2 each in state 0, undefined (satisfied) in state 1 */
	private MRStrategy<Double> buildCoalitionStrategy(CSGSimple<Double> csg)
	{
		MRStrategy<Double> strat = new MRStrategy<>(csg);
		strat.setPlayers(Collections.singletonList(players(0)));
		strat.setActionProbability(0, joint("a", OTHER), 0.5);
		strat.setActionProbability(0, joint("b", OTHER), 0.5);
		strat.setUndefinedReason(1, UndefinedReason.SATISFIED);
		return strat;
	}

	@Test
	public void testCoalitionDecisions()
	{
		CSGSimple<Double> csg = buildCSG();
		MRStrategy<Double> strat = buildCoalitionStrategy(csg);
		assertEquals("0.5:[a,*]+0.5:[b,*]", strat.getChoiceAction(0, -1).toString());
		// Probabilities of the model's (joint) actions: whatever p2 picks
		assertEquals(0.5, strat.getChoiceActionProbability(0, -1, joint("a", "c")), 1e-12);
		assertEquals(0.5, strat.getChoiceActionProbability(0, -1, joint("b", "c")), 1e-12);
		assertSame(StrategyInfo.UNDEFINED, strat.getChoiceAction(1, -1));
		assertEquals(UndefinedReason.SATISFIED, strat.whyUndefined(1, -1));
		assertNull(strat.whyUndefined(0, -1));
		// Setting an action again replaces its probability
		strat.setActionProbability(0, joint("a", OTHER), 0.25);
		strat.setActionProbability(0, joint("b", OTHER), 0.75);
		assertEquals("0.25:[a,*]+0.75:[b,*]", strat.getChoiceAction(0, -1).toString());
		// Decisions over actions and over choices cannot be mixed in a state
		assertThrows(IllegalStateException.class, () -> strat.setChoiceProbability(0, 0, 1.0));
		// Decisions over actions have no choice indices
		assertThrows(PrismNotSupportedException.class, () -> strat.exportIndices(new PrismDevNullLog(), new StrategyExportOptions()));
	}

	@Test
	public void testCorrelation() throws Exception
	{
		CSGSimple<Double> csg = buildCSG();
		// A coalition strategy is independent
		assertEquals(Correlation.INDEPENDENT, buildCoalitionStrategy(csg).correlation());
		// A randomised strategy for two coalitions is correlated, so it cannot be split
		MRStrategy<Double> corr = new MRStrategy<>(csg);
		corr.setPlayers(Arrays.asList(players(0), players(1)));
		corr.setActionProbability(0, joint("a", "c"), 0.5);
		corr.setActionProbability(0, joint("b", "d"), 0.5);
		assertEquals(Correlation.CORRELATED, corr.correlation());
		assertSame(corr, corr.restrictTo(players(0, 1)));
		assertThrows(PrismNotSupportedException.class, () -> corr.restrictTo(players(0)));
	}

	@Test
	public void testDeterministicPart() throws Exception
	{
		CSGSimple<Double> csg = buildCSG();
		// A deterministic strategy for two coalitions: picks [b,d] in state 0
		MDStrategyArray<Double> strat = new MDStrategyArray<>(csg, new int[] { 3, UndefinedReason.SATISFIED.getCode() });
		strat.setPlayers(Arrays.asList(players(0), players(1)));
		assertEquals(Correlation.INDEPENDENT, strat.correlation());
		assertEquals(joint("b", "d"), strat.getChoiceAction(0, -1));
		// Its parts are its decisions projected onto their players
		Strategy<Double> part1 = strat.restrictTo(players(0));
		Strategy<Double> part2 = strat.restrictTo(players(1));
		assertEquals(joint("b", OTHER), part1.getChoiceAction(0, -1));
		assertEquals(joint(OTHER, "d"), part2.getChoiceAction(0, -1));
		assertEquals(UndefinedReason.SATISFIED, part1.whyUndefined(1, -1));
		// The original is unchanged
		assertEquals(joint("b", "d"), strat.getChoiceAction(0, -1));
	}
}
