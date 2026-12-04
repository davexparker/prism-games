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
import explicit.ConstructInducedModel;
import explicit.InducedStateMap;
import explicit.Model;
import prism.Evaluator;
import prism.PrismException;
import prism.PrismLog;
import prism.PrismNotSupportedException;

import java.util.BitSet;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

public abstract class CSGStrategy<Value> extends StrategyExplicit<Value>
{
	protected CSG<Value> model;
	protected List<List<List<Map<BitSet, Value>>>> csgchoices; // player -> iteration -> state -> indexes -> value

	public CSGStrategy(CSG<Value> model, List<List<List<Map<BitSet, Value>>>> csgchoices)
	{
		super(model);
		this.model = model;
		this.csgchoices = csgchoices;
	}

	@Override
	public boolean isRandomised()
	{
		return true;
	}

	@Override
	public CSG<Value> getModel()
	{
		return model;
	}

	@Override
	public Object getChoiceAction(int s, int m)
	{
		// TODO
		throw new UnsupportedOperationException();
	}

	@Override
	public int getChoiceIndex(int s, int m)
	{
		// TODO
		throw new UnsupportedOperationException();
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
	public Strategy<Value> restrictTo(BitSet players) throws PrismException
	{
		// (states are not owned by players in a CSG, so the turn-based version does not apply)
		coalitionsFor(players);
		if (players.equals(players())) {
			return this;
		}
		throw new PrismNotSupportedException("Taking part of a CSG strategy is not yet supported");
	}

	@Override
	public void exportActions(PrismLog out, StrategyExportOptions options) throws PrismException
	{
		throw new PrismNotSupportedException("CSG strategy export in this format not yet supported");
	}

	@Override
	public void exportIndices(PrismLog out, StrategyExportOptions options) throws PrismException
	{
		throw new PrismNotSupportedException("CSG strategy export in this format not yet supported");
	}

	public void localMixedProduct(Map<BitSet, Value> prods, BitSet prod, Value v, int k, int p, int s)
	{
		Evaluator<Value> eval = model.getEvaluator();
		if (p < csgchoices.size() - 1) {
			for (BitSet strat : csgchoices.get(p).get(k).get(s).keySet()) {
				BitSet newprod = new BitSet();
				Value newv = eval.multiply(v, csgchoices.get(p).get(k).get(s).get(strat));
				newprod.or(prod);
				newprod.or(strat);
				localMixedProduct(prods, newprod, newv, k, p + 1, s);
			}
		} else {
			for (BitSet strat : csgchoices.get(p).get(k).get(s).keySet()) {
				BitSet newprod = new BitSet();
				newprod.or(prod);
				newprod.or(strat);
				Value newv = eval.multiply(v, csgchoices.get(p).get(k).get(s).get(strat));
				prods.put(newprod, newv);
			}
		}
	}

	@Override
	public void clear() {
		// TODO Auto-generated method stub

	}
}
