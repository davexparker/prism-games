package strat;

import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.ArrayList;

import org.junit.jupiter.api.Test;

import explicit.CSGSimple;
import prism.PrismNotSupportedException;

/**
 * Tests for {@link CSGStrategyMultiEquilibria}, whose choices are not yet available.
 */
public class CSGStrategyMultiEquilibriaTest
{
	@Test
	public void testInducedModelNotSupported()
	{
		CSGStrategyMultiEquilibria strat = new CSGStrategyMultiEquilibria(new CSGSimple<>(), new ArrayList<>(), null, 3, CSGStrategyMultiEquilibria.CSGStrategyMultiEquilibriaType.EQUILIBRIA_M);
		assertThrows(PrismNotSupportedException.class, () -> strat.constructInducedModel(new StrategyExportOptions()));
	}
}
