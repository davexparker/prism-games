package strat;

import explicit.ConstructInducedModel;
import explicit.Distribution;
import explicit.DistributionOver;
import explicit.InducedStateMap;
import explicit.Model;
import explicit.NondetModel;
import parser.State;
import prism.PrismException;
import prism.PrismLog;
import prism.PrismNotSupportedException;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

/**
 * Class to store a memoryless randomised (MR) strategy
 * associated with an explicit engine model.
 * <br><br>
 * Usually, a decision is a distribution over the choices of a state (see {@link #setChoiceProbability(int, int, Object)}).
 * In a concurrent game, a strategy for some of the players cannot pick choices, which are joint actions
 * of all players, so its decision is instead a distribution over joint actions of its players
 * (see {@link #setActionProbability(int, Object, Object)}), with {@link #OTHER_PLAYER} for the other players.
 */
public class MRStrategy<Value> extends StrategyExplicit<Value>
{
	// Probability of selecting choice indices in each state
	// (or, for states with actions in choiceActions, indices into those)
	protected List<Distribution<Value>> choiceProbs;

	/** For each state, the actions that a decision is over, if not the model's choices (null if none, or for a state with none) */
	protected List<List<Object>> choiceActions = null;

	/** Reasons why choices are undefined, for states with no choice probabilities (null if none set) */
	private UndefinedReason[] undefinedReasons = null;

	/**
	 * Create a blank MRStrategy for a specified model.
	 */
	public MRStrategy(NondetModel<Value> model)
	{
		super(model);
		int numStates = model.getNumStates();
		choiceProbs = new ArrayList<>(numStates);
		for (int i = 0; i < numStates; i++) {
			choiceProbs.add(new Distribution<>(model.getEvaluator()));
		}
	}

	/**
	 * Set the probability of selecting choice index i in state s to p
	 */
	public void setChoiceProbability(int s, int i, Value p)
	{
		if (choiceActions != null && choiceActions.get(s) != null) {
			throw new IllegalStateException("Decision in state " + s + " is over actions, not choices");
		}
		choiceProbs.get(s).set(i, p);
	}

	/**
	 * Set the probability of picking action {@code act} in state s to p,
	 * for a decision over actions that are not the model's choices, e.g., in a concurrent game,
	 * joint actions of the players of this strategy, with {@link #OTHER_PLAYER} for the others.
	 * Actions are kept in the order they are first set. In each state, a decision is either
	 * over choices (see {@link #setChoiceProbability(int, int, Object)}) or over actions.
	 */
	public void setActionProbability(int s, Object act, Value p)
	{
		if (choiceActions == null) {
			choiceActions = new ArrayList<>(getNumStates());
			for (int i = 0; i < getNumStates(); i++) {
				choiceActions.add(null);
			}
		}
		List<Object> acts = choiceActions.get(s);
		if (acts == null) {
			if (!choiceProbs.get(s).isEmpty()) {
				throw new IllegalStateException("Decision in state " + s + " is over choices, not actions");
			}
			acts = new ArrayList<>();
			choiceActions.set(s, acts);
		}
		int i = acts.indexOf(act);
		if (i < 0) {
			i = acts.size();
			acts.add(act);
		}
		choiceProbs.get(s).set(i, p);
	}

	/**
	 * Is the decision in state s over actions rather than the model's choices (see {@link #setActionProbability(int, Object, Object)})?
	 */
	private boolean isOverActions(int s)
	{
		return choiceActions != null && choiceActions.get(s) != null;
	}

	/**
	 * Set the reason why the choice in state s is undefined
	 * (i.e., if no choice probabilities are set for it).
	 * If not set, the reason is UNKNOWN.
	 */
	public void setUndefinedReason(int s, UndefinedReason reason)
	{
		if (undefinedReasons == null) {
			undefinedReasons = new UndefinedReason[getNumStates()];
		}
		undefinedReasons[s] = reason;
	}

	@Override
	public UndefinedReason whyUndefined(int s, int m)
	{
		if (!isPlayerState(s) || !choiceProbs.get(s).isEmpty()) {
			return null;
		}
		UndefinedReason reason = undefinedReasons == null ? null : undefinedReasons[s];
		return reason == null ? UndefinedReason.UNKNOWN : reason;
	}

	@Override
	public boolean isRandomised()
	{
		return true;
	}

	@Override
	public Object getChoiceAction(int s, int m)
	{
		if (!isPlayerState(s)) {
			return OTHER_PLAYER;
		}
		Distribution<Value> probs = choiceProbs.get(s);
		if (probs.isEmpty()) {
			return Strategy.UNDEFINED;
		}
		if (isOverActions(s)) {
			List<Object> acts = choiceActions.get(s);
			return DistributionOver.create(probs, acts::get);
		}
		return DistributionOver.create(probs, i -> model.getAction(s, i));
	}

	@Override
	public int getChoiceIndex(int s, int m)
	{
		// N/A for randomised strategy
		return isPlayerState(s) ? -1 : OTHER_PLAYER_INDEX;
	}

	@Override
	public explicit.Model<Value> constructInducedModel(StrategyExportOptions options, Consumer<InducedStateMap> stateMapConsumer) throws PrismException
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
			Object probs = getChoiceAction(s, -1);
			if (probs != UNDEFINED && probs != OTHER_PLAYER) {
				out.println((showStates ? states.get(s) : s) + "=" + probs);
			} else if (options.getShowUndefined()) {
				out.println((showStates ? states.get(s) : s) + "=" + getUndefinedChoiceString(s, -1));
			}
		}
	}

	@Override
	public void exportIndices(PrismLog out, StrategyExportOptions options) throws PrismException
	{
		if (choiceActions != null) {
			throw new PrismNotSupportedException("Strategy export as choice indices is not supported when decisions are not over the model's choices");
		}
		List<State> states = model.getStatesList();
		boolean showStates = options.getShowStates() && states != null;
		int n = getNumStates();
		for (int s = 0; s < n; s++) {
			Distribution<Value> probs = choiceProbs.get(s);
			if (isPlayerState(s) && !probs.isEmpty()) {
				out.println((showStates ? states.get(s) : s) + "=" + probs);
			} else if (options.getShowUndefined()) {
				out.println((showStates ? states.get(s) : s) + "=" + getUndefinedChoiceString(s, -1));
			}
		}
	}

	@Override
	public String getChoiceIndexString(int s, int m) throws PrismException
	{
		if (choiceActions != null) {
			throw new PrismNotSupportedException("Strategy export as choice indices is not supported when decisions are not over the model's choices");
		}
		return choiceProbs.get(s).toString();
	}

	@Override
	public void clear()
	{
		choiceProbs = null;
		choiceActions = null;
	}

	@Override
	public String toString()
	{
		return "[" + IntStream.range(0, getNumStates())
				.mapToObj(s -> s + "=" + getChoiceActionString(s, -1))
				.collect(Collectors.joining(",")) + "]";
	}
}
