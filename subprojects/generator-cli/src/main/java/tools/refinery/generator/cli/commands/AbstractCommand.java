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
import java.nio.file.Files;
import java.nio.file.Paths;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

@Parameters(commandDescription = "Measure the generation of a model from a partial model")
public class AbstractCommand implements Command {
	String VERSION = "v2026-12-11-17-41";

	DateTimeFormatter formatter = DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss");

	private int steps = 1;
	private int size = 2;

	private String outputFolder;
	private MeasurementScenario scenario;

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
			"initializationTime",
			"heapUsedAfterGcBeforeRun"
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


	@Parameter(names = {"-steps", "-c"}, description = "Number of steps per run (default: 1)")
	public void setSteps(int steps) {
		this.steps = steps;
	}

	@Parameter(names = {"-size", "-s"}, description = "The size of the model (default: 2)")
	public void setSize(int size) {
		this.size = size;
	}

	@Parameter(names = {"-scenario", "-sc"}, description = "The measurement scenario")
	public void setScenario(String scenario) {
		this.scenario = MeasurementScenario.valueOf(scenario.toUpperCase());
	}

	@Parameter(names = {"-output", "-o"}, description = "Output folder", required = true)
	public void setOutputFolder(String outputFolder) {
		this.outputFolder = outputFolder;
	}

	@Override
	public int run() throws IOException {
		String timestamp = LocalDateTime.now().format(formatter);
		injector = new ProblemStandaloneSetup().createInjectorAndDoEMFRegistration();

		var config = new RunConfiguration(MeasurementDomain.TRAINBENCHMARK, scenario, Abstraction.CONCRETE, size, steps, 1);

		String csvPathInitialization = outputFolder + "/abstraction_" + VERSION + "_" + timestamp + "_init.csv";
		String csvPathTransitions = outputFolder + "/abstraction_" + VERSION + "_" + timestamp + "_transitions.csv";

		Files.createDirectories(Paths.get(outputFolder));

		if (csvPathInitialization != null && !(new File(csvPathInitialization).exists() && new File(csvPathInitialization).length() > 0)) {
			printHeaderToCsv(initializationHeader, csvPathInitialization);
		}

		if (csvPathTransitions != null && !(new File(csvPathTransitions).exists() && new File(csvPathTransitions).length() > 0)) {
			printHeaderToCsv(transitionsHeader, csvPathTransitions);
		}

		// The result is written out immediately and not kept, so that it cannot keep the model reachable.
		var result = runMeasurement(config, 0);
		printInitializationToCsv(0, result, MeasurementType.MEASUREMENT, csvPathInitialization);
		printInitializationToConsole(0, result, MeasurementType.MEASUREMENT);
		printTransitionsToCsv(0, result, MeasurementType.MEASUREMENT, csvPathTransitions);
		printTransitionsToConsole(0, result, MeasurementType.MEASUREMENT);

		return RefineryCli.EXIT_SUCCESS;
	}

	private MeasurementResult runMeasurement(RunConfiguration config, int randomSeed) {
		var heapUsedBeforeRun = MeasureTransitionCommand.heapUsedAfterGc();
		System.out.printf("Heap in use after GC before run: %d MiB%n", heapUsedBeforeRun / (1024 * 1024));
		var timestamp = LocalDateTime.now().format(formatter);
		var measurement = injector.getInstance(TrainBenchmarkAbstractModelCreator.class);

		// Load the model
		measurement.init(config.size(), config.scenario(), config.abstraction(), false);
		var loadingTime = measurement.getInitTime();

		// Run the transformation + recheck loop
		measurement.transformAndRecheck(config.steps());

		measurement.saveModelToFile(outputFolder + "/railway");

		measurement.finish();

		return new MeasurementResult(
				timestamp,
				config,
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
						String.valueOf(config.size()),
						String.valueOf(config.steps()),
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
						String.valueOf(config.size()),
						String.valueOf(config.steps()),
						String.valueOf(iteration),
						stats.transitionName(),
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

