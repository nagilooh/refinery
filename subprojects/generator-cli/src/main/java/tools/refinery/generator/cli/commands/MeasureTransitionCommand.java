/*
 * SPDX-FileCopyrightText: 2023-2024 The Refinery Authors <https://refinery.tools/>
 *
 * SPDX-License-Identifier: EPL-2.0
 */
package tools.refinery.generator.cli.commands;

import com.beust.jcommander.Parameter;
import com.beust.jcommander.Parameters;
import com.google.inject.Injector;
import tools.refinery.generator.cli.RefineryCli;
import tools.refinery.language.ProblemStandaloneSetup;
import tools.refinery.measurement.*;

import java.io.File;
import java.io.FileWriter;
import java.io.IOException;
import java.lang.management.ManagementFactory;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.TimeUnit;

@Parameters(commandDescription = "Measure the generation of a model from a partial model")
public class MeasureTransitionCommand implements Command {
	String VERSION = "v2026-12-20-20-38";

	DateTimeFormatter formatter = DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss");

	private int runs = 1;
	private int warmupTime = 0;
	private int warmupIterations = 5;
	private int warmupSize = 0;
	private int steps = 1;
	private int size = 2;

	private String outputFolder;
	private MeasurementDomain domain;
	private MeasurementScenario scenario;
	private Abstraction abstraction;
	private boolean concreteReasoning = false;
	private boolean transitionsOnly = false;

	private Injector injector;

	private final List<String> initializationHeader = new ArrayList<>(Arrays.asList(
			"timestamp",
			"measurement-type",
			"domain",
			"scenario",
			"abstraction",
			"concreteReasoning",
			"transitionsOnly",
			"size",
			"steps",
			"actualSteps",
			"iteration",
			"initializationTime",
			"heapUsedAfterGcBeforeRun"
	));

	private final List<String> transitionsHeader = new ArrayList<>(Arrays.asList(
			"timestamp",
			"measurement-type",
			"domain",
			"scenario",
			"abstraction",
			"concreteReasoning",
			"transitionsOnly",
			"size",
			"steps",
			"actualSteps",
			"iteration",
			"transitionName",
			"modelSize",
			"activationCountBefore",
			"activationCountAfter",
			"changeSize",
			"transitionTime",
			"propagationTime",
			"flushTime",
			"mergeTime",
			"mergePropagationTime",
			"mergeFlushTime",
			"outcome",
			"excluded",
			"phase",
			"step",
			"tag"
	));


	@Parameter(names = {"-runs", "-r"}, description = "Number of runs per configuration (default: 1)")
	public void setRuns(int runs) {
		this.runs = runs;
	}

	@Parameter(names = {"-steps", "-c"}, description = "Number of steps per run (default: 1)")
	public void setSteps(int steps) {
		this.steps = steps;
	}

	@Parameter(names = {"-size", "-s"}, description = "The size of the model (default: 2)")
	public void setSize(int size) {
		this.size = size;
	}

	@Parameter(names = {"-domain", "-d"}, description = "The measurement domain")
	public void setDomain(String domain) {
		this.domain = MeasurementDomain.valueOf(domain.toUpperCase());
	}

	@Parameter(names = {"-scenario", "-sc"}, description = "The measurement scenario")
	public void setScenario(String scenario) {
		this.scenario = MeasurementScenario.valueOf(scenario.toUpperCase());
	}

	@Parameter(names = {"-abstraction", "-a"}, description = "The measurement abstraction")
	public void setAbstraction(String abstraction) {
		this.abstraction = Abstraction.valueOf(abstraction.toUpperCase());
	}

	@Parameter(names = {"-concretereasoning", "-cr"}, arity = 1, description = "Use concrete reasoning (true/false; " +
			"default: false)")
	public void setConcreteReasoning(boolean concreteReasoning) {
		this.concreteReasoning = concreteReasoning;
	}

	@Parameter(names = {"-transitionsonly", "-to"}, arity = 1, description = "Build the reasoning adapter with " +
			"transitionsOnly (true/false; default: false)")
	public void setTransitionsOnly(boolean transitionsOnly) {
		this.transitionsOnly = transitionsOnly;
	}

	@Parameter(names = {"-warmuptime", "-w"}, description = "Minimum warmup time in seconds, on top of the minimum " +
			"number of warmup iterations (default: 0)")
	public void setWarmupTime(int warmupTime) {
		this.warmupTime = warmupTime;
	}

	@Parameter(names = {"-warmupiterations", "-wi"}, description = "Minimum number of discarded warmup iterations " +
			"(default: 5)")
	public void setWarmupIterations(int warmupIterations) {
		this.warmupIterations = warmupIterations;
	}

	@Parameter(names = {"-warmupsize", "-ws"}, description = "Model size used for warmup iterations " +
			"(default: same as -size)")
	public void setWarmupSize(int warmupSize) {
		this.warmupSize = warmupSize;
	}

	@Parameter(names = {"-output", "-o"}, description = "Output folder", required = true)
	public void setOutputFolder(String outputFolder) {
		this.outputFolder = outputFolder;
	}

	@Override
	public int run() throws IOException {
		if (concreteReasoning && !abstraction.isConcrete()) {
			// Concrete reasoning reads every UNKNOWN value as its candidate value (mostly FALSE), so it would
			// measure one guessed concretization of the abstract model instead of the abstract model itself.
			throw new IllegalArgumentException("Concrete reasoning (-cr true) needs the concrete abstraction, but " +
					"got " + abstraction.name().toLowerCase());
		}
		String timestamp = LocalDateTime.now().format(formatter);
		injector = new ProblemStandaloneSetup().createInjectorAndDoEMFRegistration();

		var config = new RunConfiguration(domain, scenario, abstraction, concreteReasoning, transitionsOnly, size,
				steps, runs);
		// Warm up on the measured configuration itself (by default also at the measured size), so that the JIT
		// compiles the same code paths with the same profile as in the measured iterations.
		var warmupConfig = new RunConfiguration(domain, scenario, abstraction, concreteReasoning, transitionsOnly,
				warmupSize > 0 ? warmupSize : size, steps, 1);

		String csvPathInitializationWarmup = outputFolder + "/measurement_warmup_" + VERSION + "_" + timestamp +
				"_init.csv";
		String csvPathInitialization = outputFolder + "/measurement_" + VERSION + "_" + timestamp + "_init.csv";
		String csvPathTransitionsWarmup = outputFolder + "/measurement_warmup_" + VERSION + "_" + timestamp +
				"_transitions.csv";
		String csvPathTransitions = outputFolder + "/measurement_" + VERSION + "_" + timestamp + "_transitions.csv";

		Files.createDirectories(Paths.get(outputFolder));

		if (csvPathInitializationWarmup != null && !(new File(csvPathInitializationWarmup).exists() && new File(csvPathInitializationWarmup).length() > 0)) {
			printHeaderToCsv(initializationHeader, csvPathInitializationWarmup);
		}

		if (csvPathInitialization != null && !(new File(csvPathInitialization).exists() && new File(csvPathInitialization).length() > 0)) {
			printHeaderToCsv(initializationHeader, csvPathInitialization);
		}

		if (csvPathTransitionsWarmup != null && !(new File(csvPathTransitionsWarmup).exists() && new File(csvPathTransitionsWarmup).length() > 0)) {
			printHeaderToCsv(transitionsHeader, csvPathTransitionsWarmup);
		}

		if (csvPathTransitions != null && !(new File(csvPathTransitions).exists() && new File(csvPathTransitions).length() > 0)) {
			printHeaderToCsv(transitionsHeader, csvPathTransitions);
		}

		// Results are written out immediately and never kept, so that each iteration's model can be collected
		// before the next one is built.
		var warmupStart = System.currentTimeMillis();
		for (int i = 0; i < warmupIterations ||
				System.currentTimeMillis() - warmupStart < TimeUnit.SECONDS.toMillis(warmupTime); i++) {
			var result = runMeasurement(warmupConfig, i);
			printInitializationToCsv(i, result, MeasurementType.WARMUP, csvPathInitializationWarmup);
			printInitializationToConsole(i, result, MeasurementType.WARMUP);
			printTransitionsToCsv(i, result, MeasurementType.WARMUP, csvPathTransitionsWarmup);
			printTransitionsToConsole(i, result, MeasurementType.WARMUP);
		}
		for (int i = 0; i < config.runs(); i++) {
			var result = runMeasurement(config, i);
			printInitializationToCsv(i, result, MeasurementType.MEASUREMENT, csvPathInitialization);
			printInitializationToConsole(i, result, MeasurementType.MEASUREMENT);
			printTransitionsToCsv(i, result, MeasurementType.MEASUREMENT, csvPathTransitions);
			printTransitionsToConsole(i, result, MeasurementType.MEASUREMENT);
		}
		return RefineryCli.EXIT_SUCCESS;
	}

	/**
	 * Runs a full garbage collection and returns the heap still in use afterwards. Called before every iteration:
	 * if this value grows from iteration to iteration, something still references the model of an earlier one.
	 */
	static long heapUsedAfterGc() {
		var memoryBean = ManagementFactory.getMemoryMXBean();
		long used = Long.MAX_VALUE;
		// Repeat until the used heap stops shrinking (bounded), as one System.gc() may not clear everything.
		for (int i = 0; i < 5; i++) {
			System.gc();
			long current = memoryBean.getHeapMemoryUsage().getUsed();
			if (current >= used) {
				return current;
			}
			used = current;
		}
		return used;
	}

	private MeasurementResult runMeasurement(RunConfiguration config, int randomSeed) throws IOException {
		var heapUsedBeforeRun = heapUsedAfterGc();
		System.out.printf("Heap in use after GC before run: %d MiB%n", heapUsedBeforeRun / (1024 * 1024));
		var timestamp = LocalDateTime.now().format(formatter);
		MeasurementCase measurement;
		switch (config.domain()) {
			case STATECHART -> measurement =
					injector.getInstance(StatechartMeasurement.class);
			case TRAINBENCHMARK -> measurement =
					injector.getInstance(TrainBenchmarkMeasurement.class);
			default -> throw new IllegalArgumentException("Unknown domain: " + config.domain());
		}
		// Load the model
		measurement.init(config.size(), config.scenario(), config.abstraction(), config.concreteReasoning(),
				config.transitionsOnly(), false);
		var loadingTime = measurement.getInitTime();

		// Run the transformation + recheck loop
		measurement.transformAndRecheck(config.steps());

		measurement.finish();

		return new MeasurementResult(
				timestamp,
				config,
				measurement.getActualSteps(),
				loadingTime,
				measurement.getTransitionStats(),
				heapUsedBeforeRun);
	}

	private void printHeaderToCsv(List<String> header, String csvPath) throws IOException {
		File csvOutputFile = new File(csvPath);
		try (FileWriter fw = new FileWriter(csvOutputFile, true)) {
			fw.write(String.join(",", header));
			fw.write("\n");
		}
	}

	private void printInitializationToCsv(int iteration, MeasurementResult result, MeasurementType measurementType, String csvPath) throws IOException {
		File csvOutputFile = new File(csvPath);
		try (FileWriter fw = new FileWriter(csvOutputFile, true)) {
			fw.write(initializationResultToString(iteration, result, measurementType));
			fw.write("\n");
		}
	}

	private void printTransitionsToCsv(int iteration, MeasurementResult result, MeasurementType measurementType, String csvPath) throws IOException {
		File csvOutputFile = new File(csvPath);
		try (FileWriter fw = new FileWriter(csvOutputFile, true)) {
			fw.write(transitionsResultToString(iteration, result, measurementType));
			fw.write("\n");
		}
	}

	private void printInitializationToConsole(int iteration, MeasurementResult result,
											  MeasurementType measurementType) {
		System.out.println(initializationResultToString(iteration, result, measurementType));
	}

	private void printTransitionsToConsole(int iteration, MeasurementResult result, MeasurementType measurementType) {
		System.out.println(transitionsResultToString(iteration, result, measurementType));
	}

	private String initializationResultToString(int iteration, MeasurementResult result,
											  MeasurementType measurementType) {
		var config = result.config();

		return  String.join(",",
						result.timestamp(),
						measurementType.name(),
						config.domain().name(),
						config.scenario().name(),
						config.abstraction().name(),
						String.valueOf(config.concreteReasoning()),
						String.valueOf(config.transitionsOnly()),
						String.valueOf(config.size()),
						String.valueOf(config.steps()),
						String.valueOf(result.actualSteps()),
						String.valueOf(iteration),
						String.valueOf(result.initializationTime()),
						String.valueOf(result.heapUsedAfterGcBeforeRun())
				);
	}

	private String transitionsResultToString(int iteration, MeasurementResult result, MeasurementType measurementType) {
		var config = result.config();

		return String.join("\n",
				result.transitionStats().stream().map(stats -> String.join(",",
						result.timestamp(),
						measurementType.name(),
						config.domain().name(),
						config.scenario().name(),
						config.abstraction().name(),
						String.valueOf(config.concreteReasoning()),
						String.valueOf(config.transitionsOnly()),
						String.valueOf(config.size()),
						String.valueOf(config.steps()),
						String.valueOf(result.actualSteps()),
						String.valueOf(iteration),
						stats.transitionName(),
						String.valueOf(stats.modelSize()),
						String.valueOf(stats.activationCountBefore()),
						String.valueOf(stats.activationCountAfter()),
						String.valueOf(stats.changeSize()),
						String.valueOf(stats.transitionTimes().transitionTime()),
						String.valueOf(stats.transitionTimes().propagationTime()),
						String.valueOf(stats.transitionTimes().flushTime()),
						String.valueOf(stats.transitionTimes().mergeTime()),
						String.valueOf(stats.transitionTimes().mergePropagationTime()),
						String.valueOf(stats.transitionTimes().mergeFlushTime()),
						stats.outcome().name(),
						String.valueOf(stats.excluded()),
						stats.context().phase(),
						String.valueOf(stats.context().step()),
						stats.context().tag()
				)).toList());
	}
}

