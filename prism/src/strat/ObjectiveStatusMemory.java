//==============================================================================
//	
//	Copyright (c) 2026-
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
import java.util.BitSet;
import java.util.List;
import java.util.stream.Collectors;

import strat.StrategyInfo.UndefinedReason;

/**
 * Strategy memory recording the status of several reachability (or until) objectives,
 * one per coalition: whether each is still open, has been satisfied (its target was reached)
 * or can no longer be (for an until, the path left its "remain" states first).
 * The status is updated on entering a state (including the initial one). A memory value
 * encodes the statuses as a number in base 3 (objective 0 the least significant).
 */
public class ObjectiveStatusMemory implements StrategyMemory
{
	/** Status of an objective, as recorded in the memory */
	public static final int OPEN = 0;
	public static final int SATISFIED = 1;
	public static final int UNSATISFIABLE = 2;
	private static final int NUM_STATUSES = 3;
	private static final String[] STATUS_STRINGS = { "open", "sat", "unsat" };

	/** For each objective, its target states */
	protected BitSet[] targets;
	/** For each objective, its "remain" states (until), or null if there are none (all states) */
	protected BitSet[] remain;

	/**
	 * Create the memory for some objectives.
	 * @param targets For each objective, its target states
	 * @param remain For each objective, its "remain" states (until), or null if there are none (or null for all objectives)
	 */
	public ObjectiveStatusMemory(BitSet[] targets, BitSet[] remain)
	{
		this.targets = targets;
		this.remain = remain;
	}

	/**
	 * Get the number of objectives.
	 */
	public int getNumObjectives()
	{
		return targets.length;
	}

	/**
	 * Get the status of objective i ({@link #OPEN}, {@link #SATISFIED} or {@link #UNSATISFIABLE}) in memory value m.
	 */
	public int getStatus(int m, int i)
	{
		for (int j = 0; j < i; j++) {
			m /= NUM_STATUSES;
		}
		return m % NUM_STATUSES;
	}

	/**
	 * Get the objectives that are open in memory value m.
	 */
	public List<Integer> getOpen(int m)
	{
		List<Integer> open = new ArrayList<>();
		for (int i = 0; i < getNumObjectives(); i++) {
			if (getStatus(m, i) == OPEN) {
				open.add(i);
			}
		}
		return open;
	}

	@Override
	public int size()
	{
		int size = 1;
		for (int i = 0; i < getNumObjectives(); i++) {
			size *= NUM_STATUSES;
		}
		return size;
	}

	@Override
	public int initial(int sInit)
	{
		// All objectives open, then updated for the initial state
		return update(0, sInit);
	}

	@Override
	public int update(int m, Object action, int sNext)
	{
		return update(m, sNext);
	}

	/**
	 * Get the memory value after moving to state s, from memory value m:
	 * an objective that was open is satisfied if s is a target,
	 * and can no longer be satisfied if s is not one of its "remain" states.
	 */
	private int update(int m, int s)
	{
		int mNew = 0;
		int mult = 1;
		for (int i = 0; i < getNumObjectives(); i++) {
			int status = getStatus(m, i);
			if (status == OPEN) {
				if (targets[i].get(s)) {
					status = SATISFIED;
				} else if (remain != null && remain[i] != null && !remain[i].get(s)) {
					status = UNSATISFIABLE;
				}
			}
			mNew += status * mult;
			mult *= NUM_STATUSES;
		}
		return mNew;
	}

	@Override
	public String toString(int m)
	{
		List<String> strings = new ArrayList<>();
		for (int i = 0; i < getNumObjectives(); i++) {
			strings.add(STATUS_STRINGS[getStatus(m, i)]);
		}
		return strings.stream().collect(Collectors.joining(",", "(", ")"));
	}

	@Override
	public UndefinedReason whyUndefined(int m, int c)
	{
		switch (getStatus(m, c)) {
		case SATISFIED:
			return UndefinedReason.SATISFIED;
		case UNSATISFIABLE:
			return UndefinedReason.UNSATISFIABLE;
		default:
			return null;
		}
	}
}
