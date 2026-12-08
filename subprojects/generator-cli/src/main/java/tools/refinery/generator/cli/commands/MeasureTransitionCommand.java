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
import tools.refinery.measurement.Abstraction;
import tools.refinery.measurement.MeasurementCase;
import tools.refinery.measurement.MeasurementDomain;
import tools.refinery.measurement.MeasurementScenario;

import java.io.File;
import java.io.FileWriter;
import java.io.IOException;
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
	String VERSION = "v2026-12-08-13-48";

	DateTimeFormatter formatter = DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss");

	private int runs = 1;
	private int warmupTime = 5;
	private int steps = 1;
	private int size = 2;

	private String outputFolder;
	private MeasurementDomain domain;
	private MeasurementScenario scenario;
	private Abstraction abstraction;

	private Injector injector;

	private final List<String> initializationHeader = new ArrayList<>(Arrays.asList(
			"timestamp",
			"measurement-type",
			"domain",
			"scenario",
			"abstraction",
			"size",
			"steps",
			"iteration",
			"initializationTime"
	));

	private final List<String> transitionsHeader = new ArrayList<>(Arrays.asList(
			"timestamp",
			"measurement-type",
			"domain",
			"scenario",
			"abstraction",
			"size",
			"steps",
			"iteration",
			"transitionName",
			"modelSize",
			"activationCountBefore",
			"activationCountAfter",
			"changeSize",
			"transitionTime",
			"propagationTime",
			"flushTime"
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

	@Parameter(names = {"-warmuptime", "-w"}, description = "Warmup time in seconds (default: 5)")
	public void setWarmupTime(int warmupTime) {
		this.warmupTime = warmupTime;
	}

	@Parameter(names = {"-output", "-o"}, description = "Output folder", required = true)
	public void setOutputFolder(String outputFolder) {
		this.outputFolder = outputFolder;
	}

	@Override
	public int run() throws IOException {
		String timestamp = LocalDateTime.now().format(formatter);
		injector = new ProblemStandaloneSetup().createInjectorAndDoEMFRegistration();

		var config = new RunConfiguration(domain, scenario, abstraction, size, steps, runs);

		var warmupResults = new ArrayList<MeasurementResult>();
		var measurementResults = new ArrayList<MeasurementResult>();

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

		var warmupStart = System.currentTimeMillis();
		var warmupIteration = 0;
		while (System.currentTimeMillis() - warmupStart < TimeUnit.SECONDS.toMillis(warmupTime) || warmupIteration < 5) {

			var warmupConfig = new RunConfiguration(domain, scenario, abstraction, 2, 100, 1);
			var result = runMeasurement(warmupConfig, warmupIteration++);
			warmupResults.add(result);
			printInitializationToCsv(warmupIteration, result, MeasurementType.WARMUP, csvPathInitializationWarmup);
			printInitializationToConsole(warmupIteration, result, MeasurementType.WARMUP);
			printTransitionsToCsv(warmupIteration, result, MeasurementType.WARMUP, csvPathTransitionsWarmup);
			printTransitionsToConsole(warmupIteration, result, MeasurementType.WARMUP);

			System.gc();
			try {
				Thread.sleep(2000);
			} catch (InterruptedException e) {
				throw new RuntimeException(e);
			}
		}
		for (int i = 0; i < config.runs(); i++) {
			var result = runMeasurement(config, i);
			measurementResults.add(result);
			printInitializationToCsv(i, result, MeasurementType.MEASUREMENT, csvPathInitialization);
			printInitializationToConsole(i, result, MeasurementType.MEASUREMENT);
			printTransitionsToCsv(i, result, MeasurementType.MEASUREMENT, csvPathTransitions);
			printTransitionsToConsole(i, result, MeasurementType.MEASUREMENT);

			System.gc();
			try {
				Thread.sleep(2000);
			} catch (InterruptedException e) {
				throw new RuntimeException(e);
			}
		}
		return RefineryCli.EXIT_SUCCESS;
	}

	private MeasurementResult runMeasurement(RunConfiguration config, int randomSeed) throws IOException {
		var timestamp = LocalDateTime.now().format(formatter);
		MeasurementCase measurement;
		switch (config.domain()) {
			case STATECHART -> measurement =
					injector.getInstance(tools.refinery.measurement.StatechartMeasurement.class);
			case TRAINBENCHMARK -> measurement =
					injector.getInstance(tools.refinery.measurement.TrainBenchmarkMeasurement.class);
			default -> throw new IllegalArgumentException("Unknown domain: " + config.domain());
		}
		// Load the model
		var loadingStartTime = System.nanoTime();
		measurement.init(config.size(), config.scenario(), config.abstraction(), false);
		var loadingEndTime = System.nanoTime();
		var loadingTime = loadingEndTime - loadingStartTime;

		// Check the queries
		measurement.check();

		// Run the transformation + recheck loop
		var runStartTime = System.nanoTime();
		measurement.transformAndRecheck(config.steps());
		var runEndTime = System.nanoTime();
		var totalRunTime = runEndTime - runStartTime;

		measurement.finish();

		return new MeasurementResult(
				timestamp,
				config,
				loadingTime,
				measurement.getTransitionStats());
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
						String.valueOf(config.size()),
						String.valueOf(config.steps()),
						String.valueOf(iteration),
						String.valueOf(result.initializationTime())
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
						String.valueOf(config.size()),
						String.valueOf(config.steps()),
						String.valueOf(iteration),
						stats.activation().transition().transition().toString(),
						String.valueOf(stats.modelSize()),
						String.valueOf(stats.activationCountBefore()),
						String.valueOf(stats.activationCountAfter()),
						String.valueOf(stats.changeSize()),
						String.valueOf(stats.transitionTimes().transitionTime()),
						String.valueOf(stats.transitionTimes().propagationTime()),
						String.valueOf(stats.transitionTimes().flushTime())
				)).toList());
	}
}

