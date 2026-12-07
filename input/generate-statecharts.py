import csv
import random
import os




def generate_random_statechart(num_states=6, num_transitions=10, scenario='batch'):
    """Generates a random statechart model with strong connectivity

    and purely numerical, globally unique IDs, saving to four CSV files.
    """
    if num_transitions < num_states:
        raise ValueError(
                "num_transitions must be at least num_states to guarantee"
                " reachability via a cycle."
        )

    # Generate a sequence of globally unique, incrementing numerical IDs
    # (e.g., States: 0 to N-1, Transitions: N to N+M-1)
    state_ids = list(range(0, num_states))
    transition_ids = list(
            range(num_states, num_states + num_transitions)
    )

    transitions = []
    outgoing_transitions = []    # (state_id, transition_id)
    incoming_transitions = []    # (state_id, transition_id)

    loopErrorStates = []
    noOutgoingErrorStates = []

    # Step B: Add errors
    if scenario != 'batch':
        if scenario == 'inject':
            loopErrorPercentage = 5             # precentage of states that have a loop edge
            noOutgoingErrorPercentage = 3       # percentage of states that have no outgoing edge (other than a loop edge)
        elif scenario == 'repair':
            loopErrorPercentage = 10
            noOutgoingErrorPercentage = 6
        else:
            loopErrorPercentage = 0
            noOutgoingErrorPercentage = 0


        for i in range(num_states):
            if random.choice(range(100)) < loopErrorPercentage:
                loopErrorStates.append(i)
            if random.choice(range(100)) < noOutgoingErrorPercentage:
                noOutgoingErrorStates.append(i)

        for i in range(len(loopErrorStates)):
            t_id = num_states + i
            outgoing_transitions.append((loopErrorStates[i], t_id, 'true'))
            incoming_transitions.append((loopErrorStates[i], t_id, 'true'))

    # print(loopErrorStates)
    # print(noOutgoingErrorStates)

    # Step A: Guarantee strong connectivity by creating a cycle of transitions
    for i in range(num_states):
        t_id = transition_ids[i]
        transitions.append((t_id, 'true'))
        src_state = state_ids[i]
        if src_state not in noOutgoingErrorStates:
            tgt_state = state_ids[(i + 1) % num_states]    # points to the next state in a loop

            outgoing_transitions.append((src_state, t_id, 'true'))
            incoming_transitions.append((tgt_state, t_id, 'true'))


    # Step C: Add remaining transitions with random sources and targets
    for i in range(num_states + len(loopErrorStates), num_transitions):
        t_id = transition_ids[i]
        transitions.append((t_id, 'true'))
        src_state = random.choice(state_ids)
        tgt_state = random.choice(state_ids)
        while src_state in noOutgoingErrorStates:
            src_state = random.choice(state_ids)
        while src_state == tgt_state:
            tgt_state = random.choice(state_ids)

        outgoing_transitions.append((src_state, t_id, 'true'))
        incoming_transitions.append((tgt_state, t_id, 'true'))

    # 2. Save to CSV Files
    os.makedirs("models/statechart", exist_ok=True)
    model_size = num_states + num_transitions

    # File 1: List of state IDs
    with open(f"models/statechart/statechart-{scenario}-{model_size}-State.csv", "w", newline="", encoding="utf-8") as f:
        writer = csv.writer(f)
        for s_id in state_ids:
            writer.writerow([s_id, 'true'])

    # File 2: List of transition IDs
    with open(f"models/statechart/statechart-{scenario}-{model_size}-Transition.csv", "w", newline="", encoding="utf-8") as f:
        writer = csv.writer(f)
        for t_id in transition_ids:
            writer.writerow([t_id, 'true'])

    # File 3: outgoing_ransitions (state, transition)
    with open(f"models/statechart/statechart-{scenario}-{model_size}-outgoing.csv", "w", newline="", encoding="utf-8") as f:
        writer = csv.writer(f)
        writer.writerows(outgoing_transitions)

    # File 4: Targets (state, transition)
    with open(f"models/statechart/statechart-{scenario}-{model_size}-incoming.csv", "w", newline="", encoding="utf-8") as f:
        writer = csv.writer(f)
        writer.writerows(incoming_transitions)

    print(
            f"Successfully generated statechart with numerical IDs! Created"
            f" {num_states} states and {num_transitions} transitions."
    )


if __name__ == "__main__":
    for model_size in [20, 200, 2000, 20000, 200000, 2000000]:
        for scenario in ['batch', 'inject', 'repair']:
            generate_random_statechart(num_states=int(model_size/4), num_transitions=int(model_size/4*3), scenario=scenario)
