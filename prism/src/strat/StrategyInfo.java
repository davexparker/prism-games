//==============================================================================
//	
//	Copyright (c) 2022-
//	Authors:
//	* Dave Parker <d.a.parker@cs.bham.ac.uk> (University of Birmingham)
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
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

import explicit.DistributionOver;
import prism.Evaluator;
import prism.JointAction;
import prism.ModelType;
import prism.PrismException;
import prism.PrismNotSupportedException;
import simulator.RandomNumberGenerator;
import strat.StrategyExportOptions.InducedModelMode;

/**
 * Super-interface for Strategy and StrategyGenerator interfaces.
 * Constants, enums and methods for basic information about strategies. 
 * This is a generic class where {@code Value} is the type of
 * probabilities when the strategy is randomised.
 * <br><br>
 * Strategy decisions are action-based: a decision is an action label
 * (or, for a randomised strategy, a distribution over action labels),
 * and the choices of a model that a decision picks are those whose
 * action labels match it (see {@link #isActionChosen(Object, Object)}).
 * This allows strategies to be applied to representations of a model
 * other than the one from which they were generated (e.g., in the simulator),
 * where choices may be ordered differently. It assumes that, in each state
 * where a decision is made, the actions picked identify choices uniquely,
 * i.e., that no two (different) choices in the state have the same action label.
 * Where this is not the case, the decision is ambiguous and should be reported
 * as such by code that applies the strategy, rather than resolved arbitrarily.
 */
public interface StrategyInfo<Value>
{
	// Constants / enums
	
	/** Strategy classes in terms of memory used */
	public enum Memory {
		NONE, FINITE, INFINITE;
	};
	
	/**
	 * For a strategy whose players are partitioned into several coalitions (see {@link #coalitions()}),
	 * whether the coalitions choose independently (e.g., a Nash equilibrium, where each coalition's
	 * randomisation is separate, and a decision in a concurrent game is a {@link JointDecision})
	 * or not (e.g., a correlated equilibrium, where a decision is a single distribution over
	 * joint actions, which cannot be split into parts for each coalition).
	 */
	public enum Correlation {
		INDEPENDENT, CORRELATED;
	};
	
	/** Action returned when choice is undefined by strategy */
	public static final Object UNDEFINED = "?";
	
	/**
	 * Decision returned, for a game, in a state where the choice is made by a player
	 * that this strategy does not decide for (see {@link #players()}).
	 * The strategy does not restrict the choices in such a state.
	 */
	public static final Object OTHER_PLAYER = "*";
	
	/**
	 * Choice index used to represent {@link #OTHER_PLAYER}, e.g. as returned by
	 * {@code Strategy.getChoiceIndex()}, or when choices are stored in an array.
	 * This is distinct from the codes used for undefined choices (see {@link UndefinedReason}).
	 */
	public static final int OTHER_PLAYER_INDEX = -10;
	
	/**
	 * For a game, which players a strategy should be generated for, requested before
	 * model checking, since the cost of generating a strategy for some players depends
	 * on the solution method (e.g., it is free for the opponents in turn-based zero-sum
	 * games, but needs extra work for concurrent games, or is not possible at all).
	 * For a model with one player (e.g., an MDP), this has no effect.
	 */
	public enum StrategyPlayers {
		/** The players in the coalition of the property (e.g., C in {@code <<C>>}) */
		COALITION,
		/** The players not in the coalition of the property */
		OPPONENTS,
		/** All players, i.e., a strategy profile */
		ALL;

		/**
		 * Get a description of this request, e.g. for error messages.
		 */
		public String description()
		{
			switch (this) {
			case COALITION:
				return "the coalition";
			case OPPONENTS:
				return "the opponents of the coalition";
			case ALL:
				return "all players";
			default:
				return this.toString();
			}
		}
	};
	
	/**
	 * Possible reasons for a choice being undefined by a strategy.
	 * When strategy choices are stored as (non-negative) choice indices in an array,
	 * these are represented by the negative integers given by {@link #getCode()}.
	 */
	public enum UndefinedReason {
		/** No information is available about the choice (in a state where it matters, this indicates an issue) */
		UNKNOWN(-1),
		/** Any choice is fine: all are equally good (but the objective is not yet decided) */
		ARBITRARY(-2),
		/** The state (and memory, if applicable) cannot be reached under the strategy */
		UNREACHABLE(-3),
		/** The objective has been satisfied (e.g., a target has been reached), so later choices do not matter */
		SATISFIED(-4),
		/** The objective can no longer be satisfied, so later choices do not matter */
		UNSATISFIABLE(-5),
		/** The step bound of the objective has been passed, so later choices do not matter */
		HORIZON(-6);

		private final int code;

		private UndefinedReason(int code)
		{
			this.code = code;
		}

		/**
		 * Get the (negative) integer used to represent this reason
		 * when strategy choice indices are stored in an array.
		 */
		public int getCode()
		{
			return code;
		}

		/**
		 * Get the reason represented by a strategy choice index stored in an array,
		 * if it is negative (UNKNOWN if not recognised), or null if it is non-negative.
		 */
		public static UndefinedReason fromCode(int choice)
		{
			if (choice >= 0) {
				return null;
			}
			for (UndefinedReason reason : values()) {
				if (reason.code == choice) {
					return reason;
				}
			}
			return UNKNOWN;
		}
	};
	
	// Methods
	
	/**
	 * Strategy class in terms of memory use
	 */
	public default Memory memory()
	{
		// Default to memoryless; override for other cases
		return Memory.NONE;
	}
	
	/**
	 * Does the strategy use memory?
	 */
	public default boolean hasMemory()
	{
		return memory() != Memory.NONE;
	}
	
	/**
	 * Does the strategy use randomisation for action selection?
	 */
	public default boolean isRandomised()
	{
		// Default to deterministic
		return false;
	}

	/**
	 * How many players does this provide actions for?
	 */
	public default int numPlayers()
	{
		return players().cardinality();
	}

	/**
	 * Which players does this strategy decide for (i.e., provide actions for)?
	 * Returns a set of 0-indexed player indices, stored as a BitSet.
	 * In states where the choice is made by another player, the strategy's decision
	 * is {@link #OTHER_PLAYER}. A strategy contains decisions only for these players.
	 * For a model with one player (e.g., an MDP), this is just player 1 (index 0).
	 * The set returned is a new copy, which the caller can modify.
	 */
	public default BitSet players()
	{
		// Default to one player: player 1 (index 0)
		BitSet onePlayer = new BitSet(1);
		onePlayer.set(0);
		return onePlayer;
	}

	/**
	 * Get the coalitions of players that this strategy decides for,
	 * i.e., a partition of {@link #players()}, which also records where it came from.
	 * For a strategy generated for a zero-sum game with a coalition C, this is [C] if
	 * the strategy is just for C, [P \ C] if it is just for the other players (P \ C),
	 * or [C, P \ C] if it is for all players. For an equilibrium, it is one coalition per
	 * coalition of the property. By default, this is a single coalition, {@link #players()}.
	 * The list and sets returned are new copies, which the caller can modify.
	 */
	public default List<BitSet> coalitions()
	{
		return new ArrayList<>(Collections.singletonList(players()));
	}

	/**
	 * Do the coalitions of this strategy (see {@link #coalitions()}) choose independently,
	 * or are their choices correlated? By default, they are independent.
	 */
	public default Correlation correlation()
	{
		return Correlation.INDEPENDENT;
	}

	/**
	 * Get the coalitions of this strategy (see {@link #coalitions()}) whose union is
	 * the given set of players, e.g. for taking part of the strategy (see
	 * {@code Strategy.restrictTo(BitSet)}). Throws an exception if the set is empty, contains
	 * players that this strategy does not decide for, or splits one of its coalitions.
	 * @param players The players (0-indexed)
	 */
	public default List<BitSet> coalitionsFor(BitSet players) throws PrismException
	{
		if (players.isEmpty()) {
			throw new PrismException("No players given");
		}
		BitSet notOurs = (BitSet) players.clone();
		notOurs.andNot(players());
		if (!notOurs.isEmpty()) {
			throw new PrismException("Strategy does not decide for player(s) " + playerIndicesString(notOurs));
		}
		List<BitSet> parts = new ArrayList<>();
		for (BitSet coalition : coalitions()) {
			if (players.intersects(coalition)) {
				if (!coalition.stream().allMatch(players::get)) {
					throw new PrismException("Players " + playerIndicesString(players) + " split the strategy's coalition " + playerIndicesString(coalition));
				}
				parts.add(coalition);
			}
		}
		return parts;
	}

	/**
	 * Get a string for a set of (0-indexed) players, as 1-indexed players, e.g. "{1,3}".
	 */
	public static String playerIndicesString(BitSet players)
	{
		return players.stream().mapToObj(p -> Integer.toString(p + 1)).collect(Collectors.joining(",", "{", "}"));
	}

	/**
	 * Get the probability with which an action is chosen by the strategy,
	 * extracting this information from a decision taken by the strategy,
	 * as returned by getChoiceAction().
	 * Returns null if the choice is made by another player ({@link #OTHER_PLAYER}),
	 * since the probabilities are then not determined by the strategy.
	 * For a randomised decision, this is the probability of the element of its support
	 * that picks the action, as determined by {@link #isActionChosen(Object, Object)}
	 * (for a joint action in a concurrent game, there is at most one).
	 * For a {@link JointDecision}, it is the product of the probabilities for each coalition.
	 * @param decision The decision taken by the strategy
	 * @param act The action to check
	 */
	@SuppressWarnings("unchecked")
	public default Value getChoiceActionProbability(Object decision, Object act)
	{
		if (decision == OTHER_PLAYER) {
			return null;
		}
		if (decision instanceof JointDecision) {
			// Independent coalitions: product of their probabilities
			Value prob = getEvaluator().one();
			for (Object coalitionDecision : (JointDecision) decision) {
				prob = getEvaluator().multiply(prob, getChoiceActionProbability(coalitionDecision, act));
			}
			return prob;
		}
		if (decision instanceof DistributionOver) {
			for (Map.Entry<Object, Value> e : (DistributionOver<Value, Object>) decision) {
				if (isActionChosen(e.getKey(), act)) {
					return e.getValue();
				}
			}
			return getEvaluator().zero();
		} else {
			return isActionChosen(decision, act) ? getEvaluator().one() : getEvaluator().zero();
		}
	}
	
	/**
	 * Is an action chosen by the strategy,
	 * extracting this information from a decision taken by the strategy,
	 * as returned by getChoiceAction()?
	 * For a randomised strategy: is the action chosen with positive probability?
	 * If the choice is made by another player ({@link #OTHER_PLAYER}), any action can be chosen.
	 * For a concurrent game, the decision is a joint action with one position per player
	 * of the model (or a distribution over these), with {@link #OTHER_PLAYER} for the players
	 * that this strategy does not decide for, and it picks a joint action (of the model)
	 * if they match for all other positions. A {@link JointDecision} (one decision
	 * per coalition) picks a joint action if each coalition's decision picks it.
	 * @param decision The decision taken by the strategy
	 * @param act The action to check
	 */
	@SuppressWarnings("unchecked")
	public default boolean isActionChosen(Object decision, Object act)
	{
		if (decision == OTHER_PLAYER) {
			return true;
		}
		if (decision instanceof JointDecision) {
			// Independent coalitions: each must pick it
			for (Object coalitionDecision : (JointDecision) decision) {
				if (!isActionChosen(coalitionDecision, act)) {
					return false;
				}
			}
			return true;
		}
		if (decision instanceof DistributionOver) {
			// Randomised strategy: an element of the support with positive probability picks it
			for (Map.Entry<Object, Value> e : (DistributionOver<Value, Object>) decision) {
				if (getEvaluator().gt(e.getValue(), getEvaluator().zero()) && isActionChosen(e.getKey(), act)) {
					return true;
				}
			}
			return false;
		} else if (decision instanceof JointAction) {
			// Joint action (concurrent game): match each position, other than other players'
			if (!(act instanceof JointAction) || ((JointAction) act).size() != ((JointAction) decision).size()) {
				return false;
			}
			JointAction jointDecision = (JointAction) decision;
			JointAction jointAct = (JointAction) act;
			for (int p = 0; p < jointDecision.size(); p++) {
				if (jointDecision.get(p) != OTHER_PLAYER && !Objects.equals(jointDecision.get(p), jointAct.get(p))) {
					return false;
				}
			}
			return true;
		} else {
			// Deterministic strategy: check equality (including nulls)
			return Objects.equals(act, decision);
		}
	}
	
	/**
	 * Sample an action chosen by the strategy,
	 * extracting this information from a decision taken by the strategy,
	 * as returned by getChoiceAction().
	 * For a deterministic strategy, this returns the (unique) chosen action;
	 * for a randomised strategy, an action is sampled according to the strategy's distribution.
	 * For a {@link JointDecision}, a joint action is sampled for each coalition (independently),
	 * and these are combined into one joint action.
	 * Returns {@link StrategyInfo#UNDEFINED} if undefined.
	 * @param decision The decision taken by the strategy
	 * @param rng Random number generator
	 */
	@SuppressWarnings("unchecked")
	public default Object sampleChoiceAction(Object decision, RandomNumberGenerator rng)
	{
		if (decision == UNDEFINED) {
			return decision;
		}
		if (decision instanceof JointDecision) {
			// Independent coalitions: sample for each, then combine the positions they decide
			JointAction joint = null;
			for (Object coalitionDecision : (JointDecision) decision) {
				Object sampled = sampleChoiceAction(coalitionDecision, rng);
				if (!(sampled instanceof JointAction)) {
					return UNDEFINED;
				}
				JointAction coalitionJoint = (JointAction) sampled;
				if (joint == null) {
					joint = new JointAction(coalitionJoint);
				} else {
					for (int p = 0; p < coalitionJoint.size(); p++) {
						if (coalitionJoint.get(p) != OTHER_PLAYER) {
							joint.set(p, coalitionJoint.get(p));
						}
					}
				}
			}
			return joint == null ? UNDEFINED : joint;
		}
		if (decision instanceof DistributionOver) {
			// Randomised strategy: sample from distribution
			return ((DistributionOver<Value,Object>) decision).sample(rng);
		} else {
			// Deterministic strategy: return unique action choice
			return decision;
		}
	}

	/**
	 * Project an action of the model to which this strategy is applied onto the part of it
	 * that is decided by this strategy. By default, this is the identity, but it can be overridden,
	 * e.g., for a strategy that only decides the actions of some players in a concurrent game,
	 * where actions are joint actions.
	 * <br><br>
	 * This is used when the strategy is undefined in a state but the first choice is to be used
	 * (see {@link UndefinedChoicePolicy.Resolution#FIRST}): the projected action of the first choice
	 * is then treated as the strategy's decision, leaving any parts of the action that are not
	 * decided by the strategy (e.g., other players' actions) undecided.
	 * @param act An action of the model
	 */
	public default Object projectAction(Object act)
	{
		// Joint actions (concurrent games): keep the positions of the players of this strategy,
		// with OTHER_PLAYER for the others, as in the strategy's decisions
		if (act instanceof JointAction) {
			JointAction joint = new JointAction((JointAction) act);
			BitSet players = players();
			for (int p = 0; p < joint.size(); p++) {
				if (!players.get(p)) {
					joint.set(p, OTHER_PLAYER);
				}
			}
			return joint;
		}
		return act;
	}

	/**
	 * Get the action label for a choice in the model induced by this strategy,
	 * given the action of a choice in the original model and the decision taken by
	 * this strategy (which picks that choice, with at least some probability).
	 * When building an induced model that remains nondeterministic,
	 * the choices picked by a decision in a state are grouped by this label:
	 * picked choices with the same label are merged into one choice of the induced model.
	 * <br><br>
	 * For a deterministic strategy, the label is unchanged.
	 * For a randomised strategy, the label combines the actions in the support
	 * of the decision, in the order of the model's choices, e.g., "a_b"
	 * (a decision whose support is a single action keeps that action).
	 * Strategies that only decide part of an action (e.g., for some players of a game)
	 * can override this, e.g., to give one induced choice per action of the remaining players.
	 * @param decision The decision taken by the strategy
	 * @param act The action of the choice in the original model
	 * @param mode Mode of induced model construction ("restrict" or "reduce")
	 */
	public default Object getInducedChoiceAction(Object decision, Object act, InducedModelMode mode)
	{
		if (decision == UNDEFINED) {
			return null;
		}
		// Choice made by another player: the action is unchanged
		if (decision == OTHER_PLAYER) {
			return act;
		}
		// Joint actions (concurrent games)
		if (act instanceof JointAction) {
			return getInducedJointAction(decision, (JointAction) act, mode);
		}
		if (decision instanceof DistributionOver) {
			return combineActionSupport(((DistributionOver<?, ?>) decision).getSupport());
		} else {
			return decision;
		}
	}

	/**
	 * Get the action label for a choice in the model induced by this strategy
	 * for a joint action in a concurrent game (see {@link #getInducedChoiceAction}).
	 * <ul>
	 * <li> For "reduce" mode (where the players of this strategy are removed),
	 * the joint action is projected onto the remaining players
	 * (or, if there is only one, it is that player's action).
	 * <li> For "restrict" mode (same model type, choices are removed),
	 * the joint action is unchanged, except that, for a randomised decision,
	 * each player's action is replaced by the combined actions of its support, e.g., "a_b"
	 * (for a {@link JointDecision}, this is done for each coalition's decision).
	 * </ul>
	 * @param decision The decision taken by the strategy
	 * @param act The joint action of the choice in the original model
	 * @param mode Mode of induced model construction ("restrict" or "reduce")
	 */
	@SuppressWarnings("unchecked")
	private Object getInducedJointAction(Object decision, JointAction act, InducedModelMode mode)
	{
		try {
			if (mode == InducedModelMode.REDUCE) {
				int numPlayersInduced = act.size() - numPlayers();
				if (numPlayersInduced > 1) {
					return act.projectComplement(players());
				} else if (numPlayersInduced == 1) {
					return act.get(players().nextClearBit(0));
				} else {
					// No players left (the induced model has no nondeterminism): unchanged
					return act;
				}
			} else {
				JointAction jointNew = new JointAction(act);
				List<?> coalitionDecisions = decision instanceof JointDecision ? (JointDecision) decision : Collections.singletonList(decision);
				for (Object coalitionDecision : coalitionDecisions) {
					if (coalitionDecision instanceof DistributionOver) {
						DistributionOver<?, JointAction> jointDecision = (DistributionOver<?, JointAction>) coalitionDecision;
						for (int p = 0; p < act.size(); p++) {
							// Combine the support, at player p's position (e.g., "a_b"), for player p's action
							// (unless p is not decided by this decision)
							int finalP = p;
							Set<Object> actsP = jointDecision.getSupportMapped(j -> j.get(finalP));
							if (!actsP.contains(OTHER_PLAYER)) {
								jointNew.set(p, combineActionSupport(actsP));
							}
						}
					}
				}
				return jointNew;
			}
		} catch (ClassCastException | IndexOutOfBoundsException e) {
			throw new IllegalArgumentException("Error processing decision " + decision + " for action " + act, e);
		}
	}

	/**
	 * Convert the support of a randomised decision (a set of actions) into a single action:
	 * either the action itself, for a singleton support,
	 * or the actions converted to strings, joined with "_", e.g., "a_b".
	 */
	public static Object combineActionSupport(Set<?> actionSupport)
	{
		if (actionSupport.size() == 1) {
			return actionSupport.iterator().next();
		} else {
			return actionSupport.stream().map(a -> Objects.toString(a, "")).collect(Collectors.joining("_"));
		}
	}

	/**
	 * Get the action label for a choice in the model induced by this strategy.
	 * @deprecated Use {@link #getInducedChoiceAction(Object, Object, InducedModelMode)}.
	 */
	@Deprecated
	public default Object getInducedAction(Object decision, Object act)
	{
		return getInducedChoiceAction(decision, act, InducedModelMode.RESTRICT);
	}

	/**
	 * For a strategy with memory, get a description of a given memory value.
	 * By default, this is a just the integer value of the memory as a string,
	 * but some strategies will provide a more meaningful representation.
	 * Returns "?" if memory is not applicable (or unknown).
	 * @param m Memory value to look up
	 */
    public default String getMemoryString(int m)
    {
		return m == -1 ? "?" : Integer.toString(m);
    }

	/**
	 * Get the type of model induced by this strategy when applied to a type of model.
	 * Returns null if the model type cannot be deduced.
	 * @param modelType The type of model to which the strategy will be applied
	 * @param numPlayers The number of players in the model (if relevant)
	 * @param mode Mode of induced model construction ("restrict" or "reduce")
	 */
	public default ModelType getInducedModelType(ModelType modelType, int numPlayers, InducedModelMode mode)
	{
		ModelType inducedModelType = null;
		if (mode == InducedModelMode.REDUCE) {
			switch (modelType) {
				case MDP:
				case POMDP:
					inducedModelType = ModelType.DTMC;
					break;
				case STPG:
				case SMG:
				case CSG:
					// The players of this strategy are removed
					int numPlayersInduced = numPlayers - numPlayers();
					if (numPlayersInduced > 1) {
						inducedModelType = modelType;
					} else if (numPlayersInduced == 1) {
						inducedModelType = ModelType.MDP;
					} else {
						inducedModelType = ModelType.DTMC;
					}
					break;
				case IMDP:
					inducedModelType = ModelType.IDTMC;
					break;
			}
		} else {
			inducedModelType = modelType;
		}
		return inducedModelType;
	}

	/**
	 * Get a list of names of the players for the model induced by this strategy
	 * based on a list of player names for the model on which this strategy is defined.
	 */
	public default List<String> getInducedPlayerNames(List<String> playerNames, InducedModelMode mode)
	{
		if (mode == InducedModelMode.REDUCE) {
			// Reduce list by removing indices in player bitset
			List<String> newPlayerNames = new ArrayList<>();
			for (int p = 0; p < playerNames.size(); p++) {
				if (!players().get(p)) {
					newPlayerNames.add(playerNames.get(p));
				}
			}
			return newPlayerNames;
		} else {
			// Unchanged for "restrict" mode
			return playerNames;
		}
	}

	/**
	 * Get an Evaluator for the probability values returned when this strategy is randomised.
	 * By default, this is an evaluator for the (usual) case when Value is Double.
	 */
	@SuppressWarnings("unchecked")
	public default Evaluator<Value> getEvaluator()
	{
		return (Evaluator<Value>) Evaluator.forDouble();
	}	
}
