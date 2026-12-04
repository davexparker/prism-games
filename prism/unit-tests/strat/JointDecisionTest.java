package strat;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.Test;

import explicit.Distribution;
import explicit.DistributionOver;
import prism.Evaluator;
import prism.JointAction;
import simulator.RandomNumberGenerator;
import strat.StrategyExportOptions.InducedModelMode;

/**
 * Tests for the {@link StrategyInfo} helpers on {@link JointDecision}s,
 * i.e., decisions of independent coalitions in a concurrent game (e.g., Nash equilibria),
 * here for a model with 3 players, partitioned into coalitions {1} and {2,3}.
 */
public class JointDecisionTest
{
	private static final Object OTHER = StrategyInfo.OTHER_PLAYER;

	/** A strategy info for all 3 players, which only needs an evaluator here */
	private final StrategyInfo<Double> info = new StrategyInfo<Double>()
	{
		@Override
		public Evaluator<Double> getEvaluator()
		{
			return Evaluator.forDouble();
		}
	};

	private static JointAction joint(Object... acts)
	{
		JointAction joint = new JointAction();
		joint.addAll(Arrays.asList(acts));
		return joint;
	}

	private static DistributionOver<Double, JointAction> distr(List<JointAction> acts, double... probs)
	{
		Distribution<Double> d = new Distribution<>(Evaluator.forDouble());
		for (int i = 0; i < probs.length; i++) {
			d.set(i, probs[i]);
		}
		return DistributionOver.create(d, acts::get);
	}

	/** Player 1 randomises between a and b; players 2 and 3 pick (c,e) */
	private JointDecision decision()
	{
		Object d1 = distr(Arrays.asList(joint("a", OTHER, OTHER), joint("b", OTHER, OTHER)), 0.25, 0.75);
		Object d23 = joint(OTHER, "c", "e");
		return new JointDecision(Arrays.asList(d1, d23));
	}

	@Test
	public void testIsActionChosen()
	{
		JointDecision d = decision();
		assertTrue(info.isActionChosen(d, joint("a", "c", "e")));
		assertTrue(info.isActionChosen(d, joint("b", "c", "e")));
		assertFalse(info.isActionChosen(d, joint("a", "d", "e")));
		assertFalse(info.isActionChosen(d, joint("x", "c", "e")));
	}

	@Test
	public void testProbability()
	{
		JointDecision d = decision();
		assertEquals(0.25, info.getChoiceActionProbability(d, joint("a", "c", "e")), 1e-12);
		assertEquals(0.75, info.getChoiceActionProbability(d, joint("b", "c", "e")), 1e-12);
		assertEquals(0.0, info.getChoiceActionProbability(d, joint("a", "d", "e")), 1e-12);
		// Both coalitions randomising: product
		Object d1 = distr(Arrays.asList(joint("a", OTHER, OTHER), joint("b", OTHER, OTHER)), 0.25, 0.75);
		Object d23 = distr(Arrays.asList(joint(OTHER, "c", "e"), joint(OTHER, "d", "e")), 0.4, 0.6);
		JointDecision d2 = new JointDecision(Arrays.asList(d1, d23));
		assertEquals(0.75 * 0.6, info.getChoiceActionProbability(d2, joint("b", "d", "e")), 1e-12);
	}

	@Test
	public void testSample()
	{
		JointDecision d = decision();
		RandomNumberGenerator rng = new RandomNumberGenerator(1);
		boolean seenA = false, seenB = false;
		for (int i = 0; i < 100; i++) {
			Object sampled = info.sampleChoiceAction(d, rng);
			assertTrue(sampled.equals(joint("a", "c", "e")) || sampled.equals(joint("b", "c", "e")), "sampled " + sampled);
			seenA |= sampled.equals(joint("a", "c", "e"));
			seenB |= sampled.equals(joint("b", "c", "e"));
		}
		assertTrue(seenA && seenB);
	}

	@Test
	public void testInducedAction()
	{
		JointDecision d = decision();
		// Restrict mode: the randomised coalition's action becomes the combined support
		assertEquals(joint("a_b", "c", "e"), info.getInducedChoiceAction(d, joint("a", "c", "e"), InducedModelMode.RESTRICT));
	}

	@Test
	public void testToString()
	{
		assertEquals("(0.25:[a,*,*]+0.75:[b,*,*]; [*,c,e])", decision().toString());
	}
}
