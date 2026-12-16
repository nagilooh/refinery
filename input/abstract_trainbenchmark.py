"""Derive abstract TrainBenchmark CSV models from concrete ones, at several uncertainty levels.

For every concrete model ``railway-<scenario>-concrete-<size>-*.csv`` and every level p (in percent),
this writes ``railway-<scenario>-abstract<p>-<size>-*.csv``.

Recipe (see PLAN-simulate.md §6 in the refinery-speedup repository). For each abstraction, round(p% of
its eligible candidates) candidates are chosen at random:

* A1 track shortcut: ``connectsTo(a, b)`` and ``connectsTo(a, next(b))`` become UNKNOWN ("it is not known
  whether b lies between a and its successor"). The middle element b must not carry a semaphore.
* A2 lost switch detection: ``currentPosition(sw, actual)`` and ``currentPosition(sw, other)`` become UNKNOWN.
  This replaces the earlier abstraction of the required position (``position``).
* A3 sensor assignment: ``monitoredBy(sw, sensor)`` and ``monitoredBy(sw, sensor of an adjacent segment)``
  become UNKNOWN.

Fault protection, so that concrete and abstract models start with the same certain violations:

* A1 skips edges inside a chain of six segments monitored by one sensor (``connectedSegments``).
* A2 skips switches whose current position differs from a required position (``switchSet``).
"""

from __future__ import annotations

import argparse
import csv
import random
import re
import shutil
from collections import defaultdict
from pathlib import Path
from typing import Dict, Tuple


ROOT = Path(__file__).resolve().parent.parent
DEFAULT_INPUT_DIR = ROOT / "input" / "models" / "trainbenchmark"
DEFAULT_OUTPUT_DIR = ROOT / "output" / "trainbenchmark_transitions"
DEFAULT_LEVELS = (1, 5, 20)
MODEL_FILE_PATTERN = re.compile(
    r"^railway-(?P<scenario>batch|inject|repair)-concrete-"
    r"(?P<size>\d+)-(?P<relation>.+)\.csv$"
)
POSITION_ENUMS = (
    "Position::FAILURE",
    "Position::STRAIGHT",
    "Position::DIVERGING",
)
TRUE = "true"
UNKNOWN = "UNKNOWN"
# connectedSegments matches 6 segments, i.e. 5 consecutive connectsTo edges.
CONNECTED_SEGMENTS_EDGES = 5

Relation = Dict[Tuple[str, ...], str]  # typing alias: works on Python < 3.9 too


def read_relation(path: Path, arity: int) -> Relation:
    relation = {}
    with path.open(encoding="utf-8-sig", newline="") as file:
        for line_number, row in enumerate(csv.reader(file), start=1):
            if len(row) != arity + 1:
                raise ValueError(
                    f"{path}:{line_number}: expected {arity + 1} columns, "
                    f"found {len(row)}"
                )
            value = row[-1].casefold()
            if value not in {"true", "false", "unknown"}:
                raise ValueError(f"{path}:{line_number}: invalid truth value {row[-1]!r}")
            relation[tuple(row[:-1])] = row[-1]
    return relation


def read_class_ids(path: Path) -> set[str]:
    return {
        object_id
        for (object_id,), value in read_relation(path, 1).items()
        if value.casefold() == TRUE
    }


def true_binary_index(relation: Relation) -> dict[str, set[str]]:
    index: dict[str, set[str]] = defaultdict(set)
    for (source, target), value in relation.items():
        if value.casefold() == TRUE:
            index[source].add(target)
    return index


def true_pairs(relation: Relation) -> list[tuple[str, str]]:
    return [key for key, value in relation.items() if value.casefold() == TRUE]


def choose(candidates: list, level: int, rng: random.Random) -> list:
    """Choose round(level% of the candidates) of them, uniformly at random."""
    count = round(len(candidates) * level / 100)
    return rng.sample(candidates, count)


# --- Fault detection (for protection) -------------------------------------------------------


def connected_segments_edges(
    connects_to: Relation,
    monitored_by: Relation,
    segments: set[str],
    sensors: set[str],
) -> set[tuple[str, str]]:
    """Edges that lie on a path of at least 5 edges whose 6 segments share one sensor."""
    segments_of_sensor: dict[str, set[str]] = defaultdict(set)
    for element, sensor in true_pairs(monitored_by):
        if element in segments and sensor in sensors:
            segments_of_sensor[sensor].add(element)
    successors = true_binary_index(connects_to)
    predecessors: dict[str, set[str]] = defaultdict(set)
    for source, targets in successors.items():
        for target in targets:
            predecessors[target].add(source)

    def longest(start: str, members: set[str], neighbours: dict[str, set[str]]) -> int:
        # Longest simple path from start inside members, capped at the length we need.
        best = 0
        stack = [(start, 0, frozenset((start,)))]
        while stack and best < CONNECTED_SEGMENTS_EDGES:
            node, length, visited = stack.pop()
            best = max(best, length)
            for neighbour in neighbours.get(node, ()):
                if neighbour in members and neighbour not in visited:
                    stack.append((neighbour, length + 1, visited | {neighbour}))
        return min(best, CONNECTED_SEGMENTS_EDGES)

    protected: set[tuple[str, str]] = set()
    for members in segments_of_sensor.values():
        if len(members) <= CONNECTED_SEGMENTS_EDGES:
            continue
        forward = {node: longest(node, members, successors) for node in members}
        backward = {node: longest(node, members, predecessors) for node in members}
        for source in members:
            for target in successors.get(source, ()):
                if target in members and (
                    backward[source] + 1 + forward[target] >= CONNECTED_SEGMENTS_EDGES
                ):
                    protected.add((source, target))
    return protected


def faulty_switches(
    current_position: Relation,
    position: Relation,
    target: Relation,
) -> set[str]:
    """Switches whose current position differs from a position some route requires."""
    required: dict[str, set[str]] = defaultdict(set)
    swp_position = true_binary_index(position)
    for switch_position, switch in true_pairs(target):
        required[switch].update(swp_position.get(switch_position, ()))
    current = true_binary_index(current_position)
    return {
        switch
        for switch, positions in required.items()
        if any(pos not in current.get(switch, ()) for pos in positions)
    }


# --- Abstractions --------------------------------------------------------------------------


def apply_shortcuts(
    connects_to: Relation,
    track_elements: set[str],
    semaphore_segments: set[str],
    protected_edges: set[tuple[str, str]],
    level: int,
    rng: random.Random,
) -> dict[str, int]:
    """A1: a -> b becomes "a -> b or a -> next(b)"."""
    successors = true_binary_index(connects_to)
    candidates = sorted(
        (source, middle)
        for source, middle in true_pairs(connects_to)
        if source in track_elements
        and middle in track_elements
        and middle not in semaphore_segments
        and any(target in track_elements for target in successors.get(middle, ()))
    )
    eligible = [edge for edge in candidates if edge not in protected_edges]
    chosen = choose(eligible, level, rng)
    for source, middle in chosen:
        target = rng.choice(
            sorted(t for t in successors[middle] if t in track_elements)
        )
        connects_to[(source, middle)] = UNKNOWN
        connects_to[(source, target)] = UNKNOWN
    return {
        "candidates": len(candidates),
        "protected": len(candidates) - len(eligible),
        "eligible": len(eligible),
        "applied": len(chosen),
    }


def apply_current_position(
    current_position: Relation,
    switches: set[str],
    protected_switches: set[str],
    level: int,
    rng: random.Random,
) -> dict[str, int]:
    """A2: the detected position of a switch is its actual one or one other position."""
    candidates = sorted(
        (switch, pos)
        for switch, pos in true_pairs(current_position)
        if switch in switches and pos in POSITION_ENUMS
    )
    eligible = [pair for pair in candidates if pair[0] not in protected_switches]
    chosen = choose(eligible, level, rng)
    for switch, pos in chosen:
        other = rng.choice([candidate for candidate in POSITION_ENUMS if candidate != pos])
        current_position[(switch, pos)] = UNKNOWN
        current_position[(switch, other)] = UNKNOWN
    return {
        "candidates": len(candidates),
        "protected": len(candidates) - len(eligible),
        "eligible": len(eligible),
        "applied": len(chosen),
    }


def apply_monitored_by(
    monitored_by: Relation,
    connects_to: Relation,
    switches: set[str],
    segments: set[str],
    sensors: set[str],
    level: int,
    rng: random.Random,
) -> dict[str, int]:
    """A3: a switch is monitored by its sensor or by the sensor of an adjacent segment."""
    monitored_by_source = true_binary_index(monitored_by)
    connects_to_source = true_binary_index(connects_to)
    candidates = []
    for switch, sensor in sorted(true_pairs(monitored_by)):
        if switch not in switches or sensor not in sensors:
            continue
        others = sorted(
            {
                candidate
                for segment in connects_to_source.get(switch, ())
                if segment in segments
                for candidate in monitored_by_source.get(segment, ())
                if candidate in sensors and candidate != sensor
            }
        )
        if others:
            candidates.append((switch, sensor, others))
    chosen = choose(candidates, level, rng)
    for switch, sensor, others in chosen:
        monitored_by[(switch, sensor)] = UNKNOWN
        monitored_by[(switch, rng.choice(others))] = UNKNOWN
    return {
        "candidates": len(candidates),
        "protected": 0,
        "eligible": len(candidates),
        "applied": len(chosen),
    }


# --- Driver --------------------------------------------------------------------------------


def write_relation(path: Path, relation: Relation) -> None:
    with path.open("w", encoding="utf-8", newline="") as file:
        writer = csv.writer(file, lineterminator="\n")
        for key, value in relation.items():
            writer.writerow((*key, value))


def find_models(
    input_dir: Path,
    scenario: str,
    size: int | None,
) -> dict[tuple[str, int], dict[str, Path]]:
    models: dict[tuple[str, int], dict[str, Path]] = defaultdict(dict)
    for path in input_dir.iterdir():
        match = MODEL_FILE_PATTERN.match(path.name)
        if not path.is_file() or match is None:
            continue
        model_scenario = match["scenario"]
        model_size = int(match["size"])
        if scenario != "all" and model_scenario != scenario:
            continue
        if size is not None and model_size != size:
            continue
        models[(model_scenario, model_size)][match["relation"]] = path
    return dict(sorted(models.items()))


REQUIRED_RELATIONS = {
    "connectsTo": 2,
    "monitoredBy": 2,
    "currentPosition": 2,
    "position": 2,
    "target": 2,
    "semaphores": 2,
}
REQUIRED_CLASSES = ("Switch", "Segment", "Sensor")
MODIFIED_RELATIONS = ("connectsTo", "monitoredBy", "currentPosition")


def transform_model(
    scenario: str,
    size: int,
    files: dict[str, Path],
    level: int,
    seed: int,
) -> tuple[dict[str, Relation], dict[str, dict[str, int]]]:
    for name in (*REQUIRED_RELATIONS, *REQUIRED_CLASSES):
        if name not in files:
            raise ValueError(f"railway-{scenario}-concrete-{size} is missing {name}.csv")

    relations = {
        name: read_relation(files[name], arity) for name, arity in REQUIRED_RELATIONS.items()
    }
    class_ids = {name: read_class_ids(files[name]) for name in REQUIRED_CLASSES}
    track_elements = class_ids["Segment"] | class_ids["Switch"]
    semaphore_segments = {segment for segment, _ in true_pairs(relations["semaphores"])}

    # Faults and candidates are computed on the concrete model, before any abstraction.
    protected_edges = connected_segments_edges(
        relations["connectsTo"], relations["monitoredBy"],
        class_ids["Segment"], class_ids["Sensor"],
    )
    protected_switches = faulty_switches(
        relations["currentPosition"], relations["position"], relations["target"]
    )
    concrete_connects_to = dict(relations["connectsTo"])

    def rng(kind: str) -> random.Random:
        # One generator per abstraction, independent of which other models are processed.
        return random.Random(f"{seed}:{scenario}:{size}:{level}:{kind}")

    stats = {
        "shortcut": apply_shortcuts(
            relations["connectsTo"], track_elements, semaphore_segments,
            protected_edges, level, rng("shortcut"),
        ),
        "currentPosition": apply_current_position(
            relations["currentPosition"], class_ids["Switch"], protected_switches,
            level, rng("currentPosition"),
        ),
        "monitoredBy": apply_monitored_by(
            relations["monitoredBy"], concrete_connects_to, class_ids["Switch"],
            class_ids["Segment"], class_ids["Sensor"], level, rng("monitoredBy"),
        ),
    }
    return {name: relations[name] for name in MODIFIED_RELATIONS}, stats


def main() -> None:
    parser = argparse.ArgumentParser(
        description=(
            "Derive abstract TrainBenchmark CSV models (track shortcuts, lost switch detection, "
            "uncertain sensor assignment) from concrete ones at several uncertainty levels."
        )
    )
    parser.add_argument(
        "--input-dir", type=Path, default=DEFAULT_INPUT_DIR,
        help=f"directory containing railway CSV files (default: {DEFAULT_INPUT_DIR})",
    )
    parser.add_argument(
        "--output-dir", type=Path, default=DEFAULT_OUTPUT_DIR,
        help=f"directory for the abstract CSV files (default: {DEFAULT_OUTPUT_DIR})",
    )
    parser.add_argument(
        "--scenario",
        choices=("all", "simulate", "batch", "inject", "repair"),
        default="all",
        help="scenario(s) to process; simulate is an alias for batch (default: all)",
    )
    parser.add_argument(
        "--size", type=int,
        help="model size to process; by default process every discovered size",
    )
    parser.add_argument(
        "--levels", type=int, nargs="+", default=list(DEFAULT_LEVELS),
        help="uncertainty levels in percent of eligible candidates (default: 1 5 20)",
    )
    parser.add_argument(
        "--seed", type=int, default=1,
        help="random seed; each model, level and abstraction derives its own generator (default: 1)",
    )
    args = parser.parse_args()

    if args.size is not None and args.size < 0:
        parser.error("--size must be non-negative")
    if any(level < 0 or level > 100 for level in args.levels):
        parser.error("--levels must be between 0 and 100")

    input_dir = args.input_dir.resolve()
    output_dir = args.output_dir.resolve()
    if not input_dir.is_dir():
        parser.error(f"input directory does not exist: {input_dir}")
    if output_dir == input_dir or input_dir in output_dir.parents:
        parser.error("output directory must not be the input directory or inside it")

    scenario = "batch" if args.scenario == "simulate" else args.scenario
    models = find_models(input_dir, scenario, args.size)
    if not models:
        parser.error("no matching railway CSV models found")

    output_dir.mkdir(parents=True, exist_ok=True)
    for (model_scenario, size), files in models.items():
        for level in args.levels:
            relations, stats = transform_model(model_scenario, size, files, level, args.seed)
            infix = f"-abstract{level}-"
            for relation_name, path in files.items():
                destination = output_dir / path.name.replace("-concrete-", infix, 1)
                if relation_name in relations:
                    write_relation(destination, relations[relation_name])
                else:
                    shutil.copy2(path, destination)
            summary = ", ".join(
                f"{kind}={values['applied']}/{values['eligible']}"
                f" (protected {values['protected']})"
                for kind, values in stats.items()
            )
            print(f"railway-{model_scenario}{infix}{size}: {summary}")


if __name__ == "__main__":
    main()
