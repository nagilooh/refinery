"""Generate concrete Statechart CSV models and derive abstract models from them at several levels.

For every scenario and size, one concrete model is generated (seeded), written as
``statechart-<scenario>-concrete-<size>-*.csv``, and then abstracted at every level p (in percent)
into ``statechart-<scenario>-abstract<p>-<size>-*.csv``.

Concrete model (see PLAN-statechart-abstraction.md in the refinery-speedup repository):

* ``250 * size`` states and ``750 * size`` transitions, numbered sequentially (states first).
* A spanning cycle 0 -> 1 -> ... -> 0 makes the batch model strongly connected.
* Faults (inject/repair only), on disjoint sets of states:
  * self-loop: the state gets an extra transition to itself;
  * no outgoing transition: the state's cycle transition is not created (as if ``injectNoOutgoing``
    had deleted it), and it is never the source of a random transition.
* The remaining transitions get a random source (never a no-outgoing state) and a different random target.
  Every transition has exactly one source and one target.

Abstraction: p% of the eligible transitions become uncertain, each with exactly one kind:

* target: it leads to its target or to one other state;
* source: it leaves its source or one other state (never a no-outgoing state);
* direction: it goes source -> target or target -> source (both endpoints become independently uncertain,
  so self-loops are also possible);
* optional: the transition may not exist (``exists`` UNKNOWN, seeded as LONE by the loader).

Eligible transitions are the random ones: spanning-cycle transitions stay certain (so the simulation can
always move), and fault self-loops stay certain (so concrete and abstract models have the same faults).
"""

import argparse
import csv
import os
import random

DEFAULT_SIZES = [2**i for i in range(11)]  # 1 .. 1024
DEFAULT_LEVELS = [1, 5, 20]
SCENARIOS = ["batch", "inject", "repair"]
FAULT_PERCENTAGES = {
    # scenario: (self-loop %, no-outgoing %)
    "batch": (0, 0),
    "inject": (5, 3),
    "repair": (10, 6),
}
KINDS = ["target", "source", "direction", "optional"]


def generate_concrete(num_states, num_transitions, scenario, rng):
    """Returns the concrete model as a dict of states, transitions and edges."""
    if num_transitions < num_states:
        raise ValueError(
            "num_transitions must be at least num_states to guarantee"
            " reachability via a cycle."
        )
    loop_pct, no_outgoing_pct = FAULT_PERCENTAGES[scenario]
    states = list(range(num_states))

    loop_states = [s for s in states if rng.randrange(100) < loop_pct]
    loop_set = set(loop_states)
    no_outgoing = {
        s for s in states if s not in loop_set and rng.randrange(100) < no_outgoing_pct
    }

    # transition id -> (source, target, role); ids are assigned sequentially after the states.
    transitions = {}
    next_id = num_states

    def add(source, target, role):
        nonlocal next_id
        transitions[next_id] = (source, target, role)
        next_id += 1

    for s in states:
        if s not in no_outgoing:
            add(s, (s + 1) % num_states, "cycle")
    for s in loop_states:
        add(s, s, "loop")

    valid_sources = [s for s in states if s not in no_outgoing]
    while next_id < num_states + num_transitions:
        source = rng.choice(valid_sources)
        target = rng.choice(states)
        while target == source:
            target = rng.choice(states)
        add(source, target, "random")

    return {
        "states": states,
        "transitions": transitions,
        "loop_states": loop_states,
        "no_outgoing": no_outgoing,
        "valid_sources": valid_sources,
    }


def abstract(model, level, rng):
    """Returns (outgoing rows, incoming rows, exists rows, statistics) for one level."""
    states = model["states"]
    valid_sources = model["valid_sources"]
    no_outgoing = model["no_outgoing"]
    transitions = model["transitions"]

    eligible = sorted(t for t, (_, _, role) in transitions.items() if role == "random")
    chosen = rng.sample(eligible, round(len(eligible) * level / 100))
    kind_of = {}
    for t in sorted(chosen):
        source, target, _ = transitions[t]
        kinds = KINDS
        if target in no_outgoing:
            # A no-outgoing fault state must never become a possible source.
            kinds = [k for k in KINDS if k != "direction"]
        kind_of[t] = rng.choice(kinds)

    outgoing, incoming, exists = [], [], []
    for t, (source, target, _) in transitions.items():
        kind = kind_of.get(t)
        if kind == "target":
            other = rng.choice(states)
            while other == target:
                other = rng.choice(states)
            outgoing.append((source, t, "true"))
            incoming.append((target, t, "unknown"))
            incoming.append((other, t, "unknown"))
        elif kind == "source":
            other = rng.choice(valid_sources)
            while other == source:
                other = rng.choice(valid_sources)
            outgoing.append((source, t, "unknown"))
            outgoing.append((other, t, "unknown"))
            incoming.append((target, t, "true"))
        elif kind == "direction":
            outgoing.append((source, t, "unknown"))
            outgoing.append((target, t, "unknown"))
            incoming.append((target, t, "unknown"))
            incoming.append((source, t, "unknown"))
        else:
            outgoing.append((source, t, "true"))
            incoming.append((target, t, "true"))
            if kind == "optional":
                exists.append((t, "unknown"))

    stats = {
        "transitions": len(transitions),
        "eligible": len(eligible),
        "applied": len(chosen),
    }
    for kind in KINDS:
        stats[kind] = sum(1 for k in kind_of.values() if k == kind)
    return outgoing, incoming, exists, stats


def concrete_rows(model):
    outgoing, incoming = [], []
    for t, (source, target, _) in model["transitions"].items():
        outgoing.append((source, t, "true"))
        incoming.append((target, t, "true"))
    return outgoing, incoming


def write_model(prefix, model, outgoing, incoming, exists):
    def write(name, rows):
        with open(f"{prefix}-{name}.csv", "w", newline="", encoding="utf-8") as f:
            csv.writer(f).writerows(rows)

    write("State", ((s, "true") for s in model["states"]))
    write("Transition", ((t, "true") for t in model["transitions"]))
    write("outgoing", outgoing)
    write("incoming", incoming)
    # The loader always reads the exists file, so it is written even when empty.
    write("exists", exists)


def generate(size, scenario, levels, seed, folder):
    num_states = size * 1000 // 4
    num_transitions = num_states * 3
    model = generate_concrete(
        num_states, num_transitions, scenario, random.Random(f"{seed}:{scenario}:{size}")
    )
    os.makedirs(folder, exist_ok=True)

    prefix = os.path.join(folder, f"statechart-{scenario}-concrete-{size}")
    outgoing, incoming = concrete_rows(model)
    write_model(prefix, model, outgoing, incoming, [])
    print(f"statechart-{scenario}-concrete-{size}: {num_states} states, "
          f"{len(model['transitions'])} transitions, "
          f"{len(model['loop_states'])} self-loop / {len(model['no_outgoing'])} no-outgoing faults")

    for level in levels:
        rng = random.Random(f"{seed}:{scenario}:{size}:{level}")
        outgoing, incoming, exists, stats = abstract(model, level, rng)
        prefix = os.path.join(folder, f"statechart-{scenario}-abstract{level}-{size}")
        write_model(prefix, model, outgoing, incoming, exists)
        print(f"statechart-{scenario}-abstract{level}-{size}: "
              f"{stats['applied']}/{stats['eligible']} eligible transitions uncertain "
              + ", ".join(f"{kind}={stats[kind]}" for kind in KINDS))


def main():
    parser = argparse.ArgumentParser(
        description="Generate concrete Statechart models and derived abstract models."
    )
    parser.add_argument("--sizes", type=int, nargs="+", default=DEFAULT_SIZES,
                        help="model sizes (default: 1 2 4 ... 1024)")
    parser.add_argument("--scenarios", nargs="+", choices=SCENARIOS, default=SCENARIOS,
                        help="scenarios (default: batch inject repair)")
    parser.add_argument("--levels", type=int, nargs="+", default=DEFAULT_LEVELS,
                        help="uncertainty levels in percent of eligible transitions (default: 1 5 20)")
    parser.add_argument("--seed", type=int, default=1, help="random seed (default: 1)")
    parser.add_argument("--folder", default="models/statechart",
                        help="output folder (default: models/statechart)")
    args = parser.parse_args()
    if any(level < 0 or level > 100 for level in args.levels):
        parser.error("--levels must be between 0 and 100")

    for size in args.sizes:
        for scenario in args.scenarios:
            generate(size, scenario, args.levels, args.seed, args.folder)


if __name__ == "__main__":
    main()
