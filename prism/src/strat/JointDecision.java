//==============================================================================
//
//	Copyright (c) 2002-
//	Authors:
//	* Dave Parker <david.parker@cs.ox.ac.uk> (University of Oxford)
//
//------------------------------------------------------------------------------
//
//	This file is part of PRISM.
//
//	PRISM is free software; you can redistribute it and/or modify
//	it under the terms of the GNU General Public License as published by
//	the Free Software Foundation; either version 2 of the License, or
//	(at your option) any later version.
//
//	PRISM is distributed in the hope that it will be useful,
//	but WITHOUT ANY WARRANTY; without even the implied warranty of
//	MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
//	GNU General Public License for more details.
//
//	You should have received a copy of the GNU General Public License
//	along with PRISM; if not, write to the Free Software Foundation,
//	Inc., 59 Temple Place, Suite 330, Boston, MA  02111-1307  USA
//
//==============================================================================

package strat;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

/**
 * A decision of a strategy in a state of a concurrent game, for a strategy whose players
 * are partitioned into several coalitions that choose independently (e.g., a Nash equilibrium):
 * one decision per coalition, in the same order as {@link StrategyInfo#coalitions()}.
 * Each of these is a coalition decision, as for a strategy with one coalition:
 * a full-length {@link prism.JointAction} (one position per player of the model,
 * with {@link StrategyInfo#OTHER_PLAYER} for players outside the coalition),
 * or a distribution over these. The probability of a joint action of the model is
 * the product of the probabilities given to it by each coalition's decision.
 * <br><br>
 * The decisions of correlated coalitions (e.g., a correlated equilibrium) cannot be split
 * in this way: they are a single distribution over joint actions instead.
 */
public class JointDecision extends ArrayList<Object>
{
	/**
	 * Construct a joint decision from the decisions of each coalition.
	 */
	public JointDecision(List<?> decisions)
	{
		super(decisions);
	}

	@Override
	public String toString()
	{
		return stream().map(String::valueOf).collect(Collectors.joining("; ", "(", ")"));
	}
}
