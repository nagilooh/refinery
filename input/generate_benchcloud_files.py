"""Generate BenchExec configuration files for the model datasets."""

from __future__ import annotations

import re
from collections import defaultdict
from dataclasses import dataclass, field
from pathlib import Path


ROOT = Path(__file__).resolve().parent
MODELS_DIR = ROOT / "models"
INPUT_DIR = ROOT
XML_PATH = ROOT / "xmls" / "transitions.xml"

CSV_PATTERN = re.compile(
    r"^(?P<model_domain>.+?)-(?P<file_scenario>batch|inject|repair)-"
    r"(?:(?P<abstraction>abstract\d+|concrete)-)?(?P<size>\d+)-(?P<suffix>.+)\.csv$"
)
SCENARIO_ORDER = {"simulate": 0, "inject": 1, "repair": 2}


def abstraction_order(abstraction: str) -> int:
    return 0 if abstraction == "concrete" else 1 + int(abstraction[len("abstract"):])


def abstraction_option(abstraction: str) -> str:
    return abstraction if abstraction == "concrete" else "abstract_" + abstraction[len("abstract"):]


def reasoning_modes(abstraction: str) -> list[str]:
    return ["full", "partial", "concrete"] if abstraction == "concrete" else ["full", "partial"]


@dataclass
class Configuration:
    folder: Path
    stem: str
    domain: str
    scenario: str
    abstraction: str
    size: int
    input_files: list[Path] = field(default_factory=list)

    @property
    def set_name(self) -> str:
        return f"{self.domain}-{self.scenario}-{self.abstraction}.set"

def configuration_from_csv(path: Path) -> Configuration:
    match = CSV_PATTERN.match(path.name)
    if match is None:
        raise ValueError(f"Unrecognized model input filename: {path}")

    model_domain = match["model_domain"]
    domain = "trainbenchmark" if model_domain == "railway" else model_domain
    scenario = "simulate" if match["file_scenario"] == "batch" else match["file_scenario"]
    abstraction = match["abstraction"] or "concrete"
    stem = f"{model_domain}-{match['file_scenario']}-"
    stem += f"{abstraction}-{match['size']}"

    return Configuration(
        folder=path.parent,
        stem=stem,
        domain=domain,
        scenario=scenario,
        abstraction=abstraction,
        size=int(match["size"]),
    )


def discover_configurations() -> list[Configuration]:
    grouped: dict[tuple[Path, str], Configuration] = {}
    for path in sorted(MODELS_DIR.rglob("*.csv")):
        configuration = configuration_from_csv(path)
        key = (configuration.folder, configuration.stem)
        existing = grouped.setdefault(key, configuration)
        existing.input_files.append(path)

    if not grouped:
        raise ValueError(f"No model CSV files found under {MODELS_DIR}")

    configurations = list(grouped.values())
    for configuration in configurations:
        configuration.input_files.sort(
            key=lambda path: (
                path.stem[len(configuration.stem) + 1 :][0].isupper(),
                path.name.casefold(),
            )
        )

    return configurations


def write_if_changed(path: Path, contents: str) -> None:
    path.parent.mkdir(parents=True, exist_ok=True)
    if not path.exists() or path.read_text(encoding="utf-8") != contents:
        with path.open("w", encoding="utf-8", newline="\n") as file:
            file.write(contents)


def write_yaml(configuration: Configuration) -> None:
    file_list = "\n".join(
        f"  - '{path.name}'" for path in configuration.input_files
    )
    contents = (
        "format_version: '2.0'\n\n"
        "input_files:\n"
        f"{file_list}\n\n"
        "options:\n"
        f"  size: {configuration.size}\n"
    )
    write_if_changed(configuration.folder / f"{configuration.stem}.yml", contents)


def write_sets(configurations: list[Configuration]) -> dict[str, str]:
    grouped: dict[tuple[str, str, str], list[Configuration]] = defaultdict(list)
    for configuration in configurations:
        grouped[
            (configuration.domain, configuration.scenario, configuration.abstraction)
        ].append(configuration)

    set_files: dict[tuple[str, str, str], str] = {}
    for (domain, scenario, abstraction), group in sorted(
        grouped.items(),
        key=lambda item: (
            item[0][0],
            SCENARIO_ORDER[item[0][1]],
            abstraction_order(item[0][2]),
        ),
    ):
        set_name = group[0].set_name
        group.sort(key=lambda config: (config.size, config.stem))
        lines = [
            (Path("models") / config.folder.relative_to(MODELS_DIR) / f"{config.stem}.yml")
            .as_posix()
            for config in group
        ]
        write_if_changed(INPUT_DIR / set_name, "\n".join(lines) + "\n")
        set_files[(domain, scenario, abstraction)] = set_name

    for domain, scenario, abstraction in grouped:
        if scenario == "simulate":
            legacy_set = INPUT_DIR / f"{domain}-{abstraction}.set"
            if legacy_set.exists():
                legacy_set.unlink()

    return set_files


def write_benchmark_xml(set_files: dict[tuple[str, str, str], str]) -> int:
    run_definitions = []

    for domain, scenario, abstraction in sorted(
        set_files,
        key=lambda key: (key[0], SCENARIO_ORDER[key[1]], abstraction_order(key[2])),
    ):
        set_name = set_files[(domain, scenario, abstraction)]
        for reasoning_mode in reasoning_modes(abstraction):
            run_name = f"{domain}-{scenario}-{abstraction}-{reasoning_mode}"
            run_definitions.append(
                f'''  <rundefinition name="{run_name}">
    <option name="-domain">{domain}</option>
    <option name="-scenario">{scenario}</option>
    <option name="-abstraction">{abstraction_option(abstraction)}</option>
    <option name="-reasoning">{reasoning_mode}</option>
    <tasks name="{run_name}">
      <includesfile>../input/{set_name}</includesfile>
    </tasks>
  </rundefinition>'''
            )

    contents = f'''<?xml version="1.0"?>
<!DOCTYPE benchmark PUBLIC "+//IDN sosy-lab.org//DTD BenchExec benchmark 3.30//EN" "https://www.sosy-lab.org/benchexec/benchmark-3.30.dtd">
<benchmark tool="refinery" displayName="Refinery" walltimelimit="30 min" memlimit="30 GB" cpuCores="2">
  <option>measure-transition</option>
  <option name="-output">output</option>
  <option name="-runs">10</option>
  <option name="-steps">10</option>

{chr(10).join(run_definitions)}
</benchmark>
'''
    write_if_changed(XML_PATH, contents)
    return len(run_definitions)


def main() -> None:
    configurations = discover_configurations()
    for configuration in configurations:
        write_yaml(configuration)
    set_files = write_sets(configurations)
    run_count = write_benchmark_xml(set_files)
    print(
        f"Generated {len(configurations)} YAML configurations, "
        f"{len(set_files)} set files, and {XML_PATH.relative_to(ROOT)} "
        f"with {run_count} run definitions."
    )


if __name__ == "__main__":
    main()
