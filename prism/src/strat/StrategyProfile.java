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
import java.util.function.Consumer;

import explicit.ConstructInducedModel;
import explicit.InducedStateMap;
import explicit.Model;
import parser.State;
import prism.PrismException;
import prism.PrismLog;
import prism.PrismNotSupportedException;

/**
 * A strategy profile for a concurrent game made of independent (memoryless) strategies,
 * one for each of its coalitions, e.g., a Nash equilibrium, where each coalition randomises separately.
 * A decision is a {@link JointDecision} of the decisions of the strategies (or just that of one,
 * if there is only one); it is undefined if any of them is. Its parts (see {@link #restrictTo(BitSet)})
 * are the profiles of the strategies for the coalitions given.
 * (For a turn-based game, where one coalition decides in each state, a single strategy
 * for several coalitions can be used instead.)
 */
public class StrategyProfile<Value> extends StrategyExplicit<Value>
{
	/** The strategies for each coalition, in the order of {@link #coalitions()} */
	protected List<Strategy<Value>> strategies;

	/**
	 * Create a profile from (memoryless) strategies, each for a single coalition
	 * (see {@link #coalitions()}), for the same model, which partition the players.
	 * @param strategies The strategies, in the order of the profile's coalitions
	 */
	public StrategyProfile(List<? extends Strategy<Value>> strategies)
	{
		super((explicit.NondetModel<Value>) strategies.get(0).getModel());
		if (!isConcurrent()) {
			throw new IllegalArgumentException("Profiles of independent strategies are for concurrent games");
		}
		this.strategies = new ArrayList<>(strategies);
		List<BitSet> coalitions = new ArrayList<>();
		for (Strategy<Value> strat : strategies) {
			if (strat.hasMemory()) {
				throw new IllegalArgumentException("Strategies in a profile must be memoryless");
			}
			if (strat.coalitions().size() != 1) {
				throw new IllegalArgumentException("Strategies in a profile must each be for a single coalition");
			}
			coalitions.add(strat.players());
		}
		setPlayers(coalitions);
	}

	/**
	 * Get the strategy for coalition c (indexed as in {@link #coalitions()}).
	 */
	public Strategy<Value> getStrategy(int c)
	{
		return strategies.get(c);
	}

	@Override
	public boolean isRandomised()
	{
		return strategies.stream().anyMatch(Strategy::isRandomised);
	}

	@Override
	public Correlation correlation()
	{
		return Correlation.INDEPENDENT;
	}

	@Override
	public Object getChoiceAction(int s, int m)
	{
		if (strategies.size() == 1) {
			return strategies.get(0).getChoiceAction(s, -1);
		}
		List<Object> decisions = new ArrayList<>();
		for (Strategy<Value> strat : strategies) {
			Object decision = strat.getChoiceAction(s, -1);
			if (decision == UNDEFINED) {
				return UNDEFINED;
			}
			decisions.add(decision);
		}
		return new JointDecision(decisions);
	}

	@Override
	public int getChoiceIndex(int s, int m)
	{
		// N/A in general (a joint decision does not pick a choice)
		return strategies.size() == 1 ? strategies.get(0).getChoiceIndex(s, -1) : -1;
	}

	@Override
	public UndefinedReason whyUndefined(int s, int m)
	{
		return whyUndefinedCombined(s, m);
	}

	@Override
	public UndefinedReason whyUndefined(int s, int m, int c)
	{
		return strategies.get(c).whyUndefined(s, -1);
	}

	@Override
	public Strategy<Value> restrictTo(BitSet players) throws PrismException
	{
		List<BitSet> parts = coalitionsFor(players);
		if (players.equals(players())) {
			return this;
		}
		List<BitSet> coalitions = coalitions();
		List<Strategy<Value>> partStrategies = new ArrayList<>();
		for (BitSet part : parts) {
			partStrategies.add(strategies.get(coalitions.indexOf(part)));
		}
		return partStrategies.size() == 1 ? partStrategies.get(0) : new StrategyProfile<>(partStrategies);
	}

	@Override
	public Model<Value> constructInducedModel(StrategyExportOptions options, Consumer<InducedStateMap> stateMapConsumer) throws PrismException
	{
		ConstructInducedModel cim = new ConstructInducedModel(options);
		cim.setStoreStateMap(stateMapConsumer != null);
		Model<Value> inducedModel = cim.constructInducedModel(model, this);
		if (stateMapConsumer != null) {
			stateMapConsumer.accept(cim.getStateMap());
		}
		return inducedModel;
	}

	@Override
	public void exportActions(PrismLog out, StrategyExportOptions options) throws PrismException
	{
		List<State> states = model.getStatesList();
		boolean showStates = options.getShowStates() && states != null;
		int n = getNumStates();
		for (int s = 0; s < n; s++) {
			Object decision = getChoiceAction(s, -1);
			if (decision != UNDEFINED && decision != OTHER_PLAYER) {
				out.println((showStates ? states.get(s) : s) + "=" + decision);
			} else if (options.getShowUndefined()) {
				out.println((showStates ? states.get(s) : s) + "=" + getUndefinedChoiceString(s, -1));
			}
		}
	}

	@Override
	public void exportIndices(PrismLog out, StrategyExportOptions options) throws PrismException
	{
		throw new PrismNotSupportedException("Strategy export as choice indices is not supported for a profile of independent strategies");
	}

	@Override
	public void clear()
	{
		for (Strategy<Value> strat : strategies) {
			strat.clear();
		}
	}
}
