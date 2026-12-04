package strat;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.BitSet;
import java.util.Collections;
import java.util.List;

import org.junit.jupiter.api.Test;

import explicit.CSGSimple;
import explicit.Distribution;
import prism.Evaluator;
import prism.JointAction;
import prism.PrismException;
import prism.PrismNotSupportedException;
import strat.StrategyInfo.Correlation;
import strat.StrategyInfo.UndefinedReason;

/**
 * Tests for strategies that switch between memoryless strategies according to their memory
 * ({@link FMStrategySwitching}) and decide for several coalitions, here with memory recording the status of objectives
 * ({@link ObjectiveStatusMemory}) and the strategies built as for an equilibrium of a CSG:
 * the equilibrium while both objectives are open (a {@link StrategyProfile} for Nash, a single
 * randomised strategy for correlated), a deterministic strategy while one is, and none after that.
 * Also, {@link StrategyProfile}.
 */
public class FMStrategySwitchingCoalitionsTest
{
	private static final Object OTHER = StrategyInfo.OTHER_PLAYER;

	/**
	 * CSG with two players and states 0-3, in each of which p1 picks a or b and p2 picks c or d
	 * (all choices are self-loops: only decisions are tested here).
	 */
	private CSGSimple<Double> buildCSG()
	{
		CSGSimple<Double> csg = new CSGSimple<>();
		csg.setPlayerNames(Arrays.asList("p1", "p2"));
		csg.addStates(4);
		csg.addInitialState(0);
		for (int s = 0; s < 4; s++) {
			Distribution<Double> loop = new Distribution<>(Evaluator.forDouble());
			loop.add(s, 1.0);
			for (String a : new String[] { "a", "b" }) {
				for (String b : new String[] { "c", "d" }) {
					csg.addActionLabelledChoice(s, loop, joint(a, b));
				}
			}
		}
		return csg;
	}

	private static JointAction joint(Object... acts)
	{
		JointAction joint = new JointAction();
		joint.addAll(Arrays.asList(acts));
		return joint;
	}

	private static BitSet set(int... elems)
	{
		BitSet bs = new BitSet();
		for (int e : elems) {
			bs.set(e);
		}
		return bs;
	}

	private static final List<BitSet> COALITIONS = Arrays.asList(set(0), set(1));

	/**
	 * Memory for objectives with targets {1} and {2}, where the second is an until with "remain" states {0,1,2}.
	 */
	private static ObjectiveStatusMemory buildMemory()
	{
		return new ObjectiveStatusMemory(new BitSet[] { set(1), set(2) }, new BitSet[] { null, set(0, 1, 2) });
	}

	/**
	 * A strategy as for an equilibrium: while both objectives are open, p1 picks a or b (1/2 each)
	 * and p2 picks c (independently, or, if correlated, [a,c] or [b,c] with 1/2 each); while only
	 * the first one is, [b,d]; while only the second one is, [a,d]; afterwards, undefined.
	 */
	private FMStrategySwitching<Double> buildStrategy(boolean correlated) throws PrismException
	{
		CSGSimple<Double> csg = buildCSG();
		ObjectiveStatusMemory memory = buildMemory();
		StrategyExplicit<Double> allOpen;
		if (correlated) {
			MRStrategy<Double> corr = new MRStrategy<>(csg);
			corr.setPlayers(COALITIONS);
			for (int s = 0; s < 4; s++) {
				corr.setActionProbability(s, joint("a", "c"), 0.5);
				corr.setActionProbability(s, joint("b", "c"), 0.5);
			}
			allOpen = corr;
		} else {
			MRStrategy<Double> p1 = new MRStrategy<>(csg);
			p1.setPlayers(Collections.singletonList(set(0)));
			MRStrategy<Double> p2 = new MRStrategy<>(csg);
			p2.setPlayers(Collections.singletonList(set(1)));
			for (int s = 0; s < 4; s++) {
				p1.setActionProbability(s, joint("a", OTHER), 0.5);
				p1.setActionProbability(s, joint("b", OTHER), 0.5);
				p2.setActionProbability(s, joint(OTHER, "c"), 1.0);
			}
			allOpen = new StrategyProfile<>(Arrays.asList(p1, p2));
		}
		// Deterministic strategies for when one objective is open ([b,d] is choice 3, [a,d] choice 1)
		List<StrategyExplicit<Double>> oneOpen = new ArrayList<>();
		for (int choice : new int[] { 3, 1 }) {
			int[] choices = new int[4];
			Arrays.fill(choices, choice);
			MDStrategyArray<Double> md = new MDStrategyArray<>(csg, choices);
			md.setPlayers(COALITIONS);
			oneOpen.add(correlated ? md : new StrategyProfile<>(Arrays.asList(md.restrictTo(set(0)), md.restrictTo(set(1)))));
		}
		List<StrategyExplicit<Double>> strategies = new ArrayList<>();
		for (int m = 0; m < memory.size(); m++) {
			List<Integer> open = memory.getOpen(m);
			strategies.add(open.size() == 2 ? allOpen : open.size() == 1 ? oneOpen.get(open.get(0)) : null);
		}
		return new FMStrategySwitching<>(csg, COALITIONS, memory, strategies);
	}

	@Test
	public void testMemory() throws PrismException
	{
		FMStrategySwitching<Double> strat = buildStrategy(false);
		assertEquals(Correlation.INDEPENDENT, strat.correlation());
		assertEquals(StrategyInfo.Memory.FINITE, strat.memory());
		assertEquals(9, strat.getMemorySize());
		// Memory: status of objective 1 + 3 * status of objective 2 (0 open, 1 satisfied, 2 unsatisfiable)
		int m0 = strat.getInitialMemory(0);
		assertEquals(0, m0);
		assertEquals("(open,open)", strat.getMemoryString(m0));
		int m1 = strat.getUpdatedMemory(m0, null, 1);
		assertEquals("(sat,open)", strat.getMemoryString(m1));
		assertEquals("(sat,sat)", strat.getMemoryString(strat.getUpdatedMemory(m1, null, 2)));
		// Leaving the "remain" states (not via the target): the second objective fails
		int m3 = strat.getUpdatedMemory(m1, null, 3);
		assertEquals("(sat,unsat)", strat.getMemoryString(m3));
		// Once decided, the status stays the same (e.g., back in a remain state, or the other's target)
		assertEquals(m3, strat.getUpdatedMemory(m3, null, 0));
		assertEquals(m3, strat.getUpdatedMemory(m3, null, 2));
		// An initial state can be a target already
		assertEquals("(sat,open)", strat.getMemoryString(strat.getInitialMemory(1)));
		assertEquals(Arrays.asList(1), buildMemory().getOpen(m1));
	}

	@Test
	public void testDecisions() throws PrismException
	{
		FMStrategySwitching<Double> strat = buildStrategy(false);
		int mOpen = strat.getInitialMemory(0);
		int mSatOpen = strat.getUpdatedMemory(mOpen, null, 1);
		int mOpenSat = strat.getUpdatedMemory(mOpen, null, 2);
		// Both open: the equilibrium, as independent decisions for each coalition
		Object decision = strat.getChoiceAction(0, mOpen);
		assertEquals("(0.5:[a,*]+0.5:[b,*]; 1.0:[*,c])", decision.toString());
		assertEquals(0.5, strat.getChoiceActionProbability(0, mOpen, joint("b", "c")), 1e-12);
		assertEquals(0.0, strat.getChoiceActionProbability(0, mOpen, joint("b", "d")), 1e-12);
		// One open: the deterministic strategy for it, as the decisions of each coalition
		assertEquals("([b,*]; [*,d])", strat.getChoiceAction(1, mOpenSat).toString());
		assertEquals("([a,*]; [*,d])", strat.getChoiceAction(1, mSatOpen).toString());
		assertEquals(1.0, strat.getChoiceActionProbability(1, mSatOpen, joint("a", "d")), 1e-12);
		// Memory not known: no decision
		assertSame(StrategyInfo.UNDEFINED, strat.getChoiceAction(0, -1));
	}

	@Test
	public void testUndefined() throws PrismException
	{
		FMStrategySwitching<Double> strat = buildStrategy(false);
		int mSatSat = strat.getUpdatedMemory(strat.getUpdatedMemory(0, null, 1), null, 2);
		int mSatUnsat = strat.getUpdatedMemory(strat.getUpdatedMemory(0, null, 1), null, 3);
		// No objectives open: undefined, with a reason per coalition (combined if they differ)
		assertSame(StrategyInfo.UNDEFINED, strat.getChoiceAction(2, mSatSat));
		assertEquals(UndefinedReason.SATISFIED, strat.whyUndefined(2, mSatSat));
		assertSame(StrategyInfo.UNDEFINED, strat.getChoiceAction(3, mSatUnsat));
		assertEquals(UndefinedReason.SATISFIED, strat.whyUndefined(3, mSatUnsat, 0));
		assertEquals(UndefinedReason.UNSATISFIABLE, strat.whyUndefined(3, mSatUnsat, 1));
		assertEquals(UndefinedReason.ARBITRARY, strat.whyUndefined(3, mSatUnsat));
		assertEquals("?arbitrary", strat.getUndefinedChoiceString(3, mSatUnsat));
	}

	@Test
	public void testRestrictTo() throws PrismException
	{
		FMStrategySwitching<Double> strat = buildStrategy(false);
		assertSame(strat, strat.restrictTo(set(0, 1)));
		Strategy<Double> part = strat.restrictTo(set(1));
		assertEquals(set(1), part.players());
		assertEquals(Arrays.asList(set(1)), part.coalitions());
		assertEquals(9, part.getMemorySize());
		// The part's decisions and reasons are those of its coalition (the second one of the profile)
		int mOpen = strat.getInitialMemory(0);
		int mSatOpen = strat.getUpdatedMemory(mOpen, null, 1);
		int mSatUnsat = strat.getUpdatedMemory(mSatOpen, null, 3);
		assertEquals("1.0:[*,c]", part.getChoiceAction(0, mOpen).toString());
		assertEquals(joint(OTHER, "d"), part.getChoiceAction(1, mSatOpen));
		assertEquals(UndefinedReason.UNSATISFIABLE, part.whyUndefined(3, mSatUnsat));
		// The profile is unchanged
		assertEquals(set(0, 1), strat.players());
		assertEquals("([a,*]; [*,d])", strat.getChoiceAction(1, mSatOpen).toString());
	}

	@Test
	public void testCorrelated() throws PrismException
	{
		FMStrategySwitching<Double> strat = buildStrategy(true);
		assertEquals(Correlation.CORRELATED, strat.correlation());
		assertEquals("0.5:[a,c]+0.5:[b,c]", strat.getChoiceAction(0, 0).toString());
		int mSatOpen = strat.getUpdatedMemory(0, null, 1);
		assertEquals(joint("a", "d"), strat.getChoiceAction(1, mSatOpen));
		assertSame(strat, strat.restrictTo(set(0, 1)));
		assertThrows(PrismNotSupportedException.class, () -> strat.restrictTo(set(0)));
	}

	@Test
	public void testProfile() throws PrismException
	{
		CSGSimple<Double> csg = buildCSG();
		MRStrategy<Double> p1 = new MRStrategy<>(csg);
		p1.setPlayers(Collections.singletonList(set(0)));
		p1.setActionProbability(0, joint("a", OTHER), 1.0);
		p1.setUndefinedReason(1, UndefinedReason.SATISFIED);
		MRStrategy<Double> p2 = new MRStrategy<>(csg);
		p2.setPlayers(Collections.singletonList(set(1)));
		p2.setActionProbability(0, joint(OTHER, "c"), 1.0);
		p2.setActionProbability(1, joint(OTHER, "d"), 1.0);
		StrategyProfile<Double> profile = new StrategyProfile<>(Arrays.asList(p1, p2));
		assertEquals(COALITIONS, profile.coalitions());
		assertEquals(Correlation.INDEPENDENT, profile.correlation());
		assertEquals("(1.0:[a,*]; 1.0:[*,c])", profile.getChoiceAction(0, -1).toString());
		// Undefined if any part is, with the reasons of each part
		assertSame(StrategyInfo.UNDEFINED, profile.getChoiceAction(1, -1));
		// (the profile's reason is that of the undefined part)
		assertEquals(UndefinedReason.SATISFIED, profile.whyUndefined(1, -1, 0));
		assertEquals(UndefinedReason.SATISFIED, profile.whyUndefined(1, -1));
		// Parts are the strategies of the coalitions
		assertSame(p2, profile.restrictTo(set(1)));
		// Strategies in a profile are each for one coalition
		assertThrows(IllegalArgumentException.class, () -> new StrategyProfile<>(Arrays.asList(profile)));
	}
}
