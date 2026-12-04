//==============================================================================
//
//	Copyright (c) 2002-
//	Authors:
//	* Dave Parker <david.parker@cs.ox.ac.uk> (University of Oxford)
//	* Gabriel Santos <gabriel.santos@cs.ox.ac.uk> (University of Oxford)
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

import explicit.CSG;
import explicit.Distribution;
import explicit.InducedStateMap;
import explicit.MDPSimple;
import explicit.Model;
import parser.State;
import prism.PrismException;
import prism.PrismLog;
import prism.PrismNotSupportedException;

import java.util.ArrayList;
import java.util.BitSet;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

public class CSGStrategyMultiEquilibria extends CSGStrategy<Double>
{
	public enum CSGStrategyMultiEquilibriaType {
		EQUILIBRIA_M, EQUILIBRIA_CE_M;
	}

	protected CSGStrategyMultiEquilibriaType type;
	protected Map<BitSet, BitSet> subgames;
	protected int numCoalitions;

	public CSGStrategyMultiEquilibria(CSG<Double> model, List<List<List<Map<BitSet, Double>>>> csgchoices, Map<BitSet, BitSet> subgames, int numCoalitions, CSGStrategyMultiEquilibriaType type)
	{
		super(model, csgchoices);
		this.subgames = subgames;
		this.numCoalitions = numCoalitions;
		this.type = type;
	}

	@Override
	public Memory memory()
	{
		// Not yet determined (strategies are not yet available via the Strategy interface)
		throw new UnsupportedOperationException();
	}

	@Override
	public Model<Double> constructInducedModel(StrategyExportOptions options, Consumer<InducedStateMap> stateMapConsumer) throws PrismException
	{
		// (choices are not yet available via the Strategy interface, as needed for this)
		throw new PrismNotSupportedException("Induced models for equilibria strategies are not yet supported");
	}

	@Override
	public void exportDotFile(PrismLog out, StrategyExportOptions options) throws PrismException
	{
		switch (type) {
			case EQUILIBRIA_M:
				exportMultiEquilibriaStrategy(out);
				break;
			case EQUILIBRIA_CE_M:
				exportMultiEquilibriaStrategy(out);
				break;
		}
	}

	public void exportMultiEquilibriaStrategy(PrismLog out) throws PrismException
	{
		MDPSimple mdp = new MDPSimple();
		Map<Integer, Integer> onmap = new HashMap<Integer, Integer>();
		List<State> statelist = new ArrayList<State>();
		State initial;
		BitSet explored =  new BitSet();
		int n, s;
		s = model.getFirstInitialState();
		initial = model.getStatesList().get(s);
		n = mdp.addState();
		mdp.addInitialState(n);
		mdp.setVarList(model.getVarList());
		statelist.add(n, initial);
		onmap.put(s, n);
		generateMDPMultiEquilibria(mdp, onmap, statelist, explored, 0, s);
		mdp.setStatesList(statelist);
		mdp.exportToDotFile(out, null, true);
		out.print("\n/*");
		out.print("\n -- Transitions --  \n");
		mdp.exportToPrismExplicitTra(out);
		out.print("\n -- States --  \n");
		mdp.exportStates(0, mdp.getVarList(), out);
		out.print("*/\n");
	}

	public void generateMDPMultiEquilibria(MDPSimple mdp, Map<Integer, Integer> onmap, List<State> statelist, BitSet explored, int k, int s)
	{
		Distribution d;
		Map<BitSet, Double> prods = new HashMap<BitSet, Double>();
		BitSet tmp = new BitSet();
		BitSet sat = new BitSet();
		String[] action = new String[csgchoices.size()];
		String joint = null;
		String label = null;
		String lsubg = "";
		int c, i, m, n, q, p, t;
		boolean chck = true;
		boolean loop = false;
		explored.set(s);
		n = onmap.get(s);
		//System.out.println(subgames);
		for (BitSet subgame : subgames.keySet()) {
			if (subgames.get(subgame).get(s)) {
				sat.or(subgame);
			}
		}
		for (p = 0; p < numCoalitions; p++) {
			if (sat.get(p)) {
				lsubg += "Sat(" + p + ")";
			} else {
				lsubg += "Unsat(" + p + ")";
			}
			if (p < numCoalitions - 1)
				lsubg += " -- ";
		}
		if (sat.cardinality() == numCoalitions) {
			d = new Distribution();
			d.add(n, 1.0);
			mdp.addActionLabelledChoice(n, d, lsubg);
		} else {
			for (p = 0; p < numCoalitions; p++) {
				chck = chck && csgchoices.get(p).get(k).get(s) != null;
				action[p] = "";
			}
			if (chck) {
				localMixedProduct(prods, new BitSet(), 1.0, 0, 0, s);
				d = new Distribution();
				for (t = 0; t < model.getNumChoices(s); t++) {
					tmp.clear();
					for (q = 0; q < model.getIndexes(s, t).length; q++) {
						i = model.getIndexes(s, t)[q];
						tmp.set((i > 0) ? i : model.getIdles()[q]);
					}
					if (prods.containsKey(tmp)) {
						for (Iterator<Map.Entry<Integer, Double>> iter = model.getTransitionsIterator(s, t); iter.hasNext(); ) {
							Map.Entry<Integer, Double> e = iter.next();
							int u = e.getKey();
							if (!onmap.containsKey(u)) {
								m = mdp.addState();
								onmap.put(u, m);
								statelist.add(m, model.getStatesList().get(u));
								if (!explored.get(u))
									generateMDPMultiEquilibria(mdp, onmap, statelist, explored, k, u);
							} else {
								m = onmap.get(u);
								if (m == n && model.getNumChoices(s) == 1 && model.getNumTransitions(s, t) == 1)
									loop = true;
							}
							d.add(m, e.getValue() * prods.get(tmp));
						}
					}
				}
				if (loop) {
					mdp.addActionLabelledChoice(n, d, lsubg);
				} else if (!d.isEmpty()) {
					label = "CSG: ";
					for (p = 0; p < numCoalitions; p++) {
						c = csgchoices.get(p).get(k).get(s).keySet().size();
						for (BitSet act : csgchoices.get(p).get(k).get(s).keySet()) {
							joint = "";
							for (i = act.nextSetBit(0); i >= 0; i = act.nextSetBit(i + 1)) {
								joint += "[" + model.getActions().get(i - 1) + "]";
							}
							c--;
							action[p] += csgchoices.get(p).get(k).get(s).get(act) + ": " + joint + ((c > 0) ? " + " : "");
						}
						label += (p + 1 < csgchoices.size()) ? action[p] + " -- " : action[p];
					}
					mdp.addActionLabelledChoice(n, d, label);
				}
			}
		}
	}

	public void generateMDPMultiCorrelatedEquilibria(MDPSimple mdp, Map<Integer, Integer> onmap, List<State> statelist, BitSet explored, int k, int s)
	{
		Distribution d;
		Map<BitSet, Double> prods = new HashMap<BitSet, Double>();
		BitSet tmp = new BitSet();
		BitSet sat = new BitSet();
		String joint = null;
		String label = null;
		String lsubg = "";
		String prob = "";
		int c, i, m, n, q, p, t;
		boolean loop = false;
		explored.set(s);
		n = onmap.get(s);
		for (BitSet subgame : subgames.keySet()) {
			if (subgames.get(subgame).get(s)) {
				sat.or(subgame);
			}
		}
		for (p = 0; p < numCoalitions; p++) {
			if (sat.get(p)) {
				lsubg += "Sat(" + p + ")";
			} else {
				lsubg += "Unsat(" + p + ")";
			}
			if (p < numCoalitions - 1)
				lsubg += " -- ";
		}
		if (sat.cardinality() == numCoalitions) {
			d = new Distribution();
			d.add(n, 1.0);
			mdp.addActionLabelledChoice(n, d, lsubg);
		} else {
			prods = csgchoices.get(0).get(k).get(s);
			d = new Distribution();
			for (t = 0; t < model.getNumChoices(s); t++) {
				tmp.clear();
				for (q = 0; q < model.getIndexes(s, t).length; q++) {
					i = model.getIndexes(s, t)[q];
					tmp.set((i > 0) ? i : model.getIdles()[q]);
				}
				if (prods.containsKey(tmp)) {
					for (int u : model.getChoice(s, t).getSupport()) {
						if (!onmap.containsKey(u)) {
							m = mdp.addState();
							onmap.put(u, m);
							statelist.add(m, model.getStatesList().get(u));
							if (!explored.get(u))
								generateMDPMultiCorrelatedEquilibria(mdp, onmap, statelist, explored, k, u);
						} else {
							m = onmap.get(u);
							if (m == n && model.getChoice(s, t).getSupport().size() == 1 && model.getNumChoices(s) == 1)
								loop = true;
						}
						d.add(m, model.getChoice(s, t).get(u) * prods.get(tmp));
					}
				}
			}
			if (loop) {
				mdp.addActionLabelledChoice(n, d, lsubg);
			} else if (!d.isEmpty()) {
				label = "CSG: ";
				c = csgchoices.get(0).get(k).get(s).keySet().size();
				for (BitSet act : csgchoices.get(0).get(k).get(s).keySet()) {
					prob += csgchoices.get(0).get(k).get(s).get(act) + ": ";
					joint = "";
					for (i = act.nextSetBit(0); i >= 0; i = act.nextSetBit(i + 1)) {
						joint += "[" + model.getActions().get(i - 1) + "]";
					}
					c--;
					prob += joint + ((c > 0) ? " + " : "");
				}
				label += prob;
				mdp.addActionLabelledChoice(n, d, label);
			}
		}
	}

	@Override
	public String toString()
	{
		String[] action;
		String joint, label;
		int c, i, k, p, s;
		boolean chck;
		label = "CSG:";
		k = 0;
		if (csgchoices != null) {
			/*
			for (List<List<Map<BitSet, Double>>> entry : csgchoices) {
				s += entry.toString();
				s += "\n";
			}
			*/
			for (s = 0; s < model.getNumStates(); s++) {
				action = new String[csgchoices.size()];
				chck = true;
				for (p = 0; p < numCoalitions; p++) {
					chck = chck && csgchoices.get(p).get(k).get(s) != null;
					action[p] = "";
				}
				label += " $ s:" + s + " -> ";
				for (p = 0; p < numCoalitions; p++) {
					if (csgchoices.get(p).get(k).get(s) != null) {
						c = csgchoices.get(p).get(k).get(s).keySet().size();
						for (BitSet act : csgchoices.get(p).get(k).get(s).keySet()) {
							joint = "";
							for (i = act.nextSetBit(0); i >= 0; i = act.nextSetBit(i + 1)) {
								joint += "[" + model.getActions().get(i - 1) + "]";
							}
							c--;
							action[p] += csgchoices.get(p).get(k).get(s).get(act) + ": " + joint + ((c > 0) ? " + " : "");
						}
						label += (p + 1 < csgchoices.size()) ? action[p] + " -- " : action[p];
					}
				}
			}
			return label;
		} else
			return label;
	}
}
