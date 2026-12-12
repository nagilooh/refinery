/*
 * SPDX-FileCopyrightText: 2026 The Refinery Authors <https://refinery.tools/>
 *
 * SPDX-License-Identifier: EPL-2.0
 */
package tools.refinery.language.web.api.dto;

/**
 * Requests the results of the {@code trace} steps and the list of enabled activations.
 * <p>
 * Disabled by default, because listing activations has a cost on every request.
 * </p>
 */
public class TraceOutputFormat extends OutputFormat {
	public TraceOutputFormat() {
		setEnabled(false);
	}
}
