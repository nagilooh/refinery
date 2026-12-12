/*
 * SPDX-FileCopyrightText: 2026 The Refinery Authors <https://refinery.tools/>
 *
 * SPDX-License-Identifier: EPL-2.0
 */

import type {
  Completion,
  CompletionContext,
  CompletionResult,
} from '@codemirror/autocomplete';
import type { EditorState } from '@codemirror/state';
import type { TraceActivation } from '@tools.refinery/client';

import { findTraceBody } from './TraceStore';

/**
 * Text of a partially typed trace step, such as `foo(car1, `.
 */
const STEP_PREFIX_REGEXP = /^[\w:]*(?:\([\w:,\s]*)?$/;

/**
 * Boost trace steps above the cross-reference proposals of the server, because
 * a whole enabled step is more useful than a single rule name.
 */
const TRACE_STEP_BOOST = 20;

export interface TraceStepPosition {
  /** Start of the step being typed. */
  from: number;
  /** The text typed so far. */
  prefix: string;
}

/**
 * Finds the trace step being typed at `pos`, if suggesting the enabled
 * activations makes sense there.
 *
 * The enabled activations are computed after the last step of the trace, so we
 * only offer them when the cursor is on a new step after all existing steps.
 *
 * @param state The current editor state.
 * @param pos The cursor position.
 * @returns The position of the step being typed, or `undefined` if the cursor
 * is not at the end of the `trace` block.
 */
export function findTraceStepPosition(
  state: EditorState,
  pos: number,
): TraceStepPosition | undefined {
  const traceBody = findTraceBody(state);
  if (traceBody === undefined) {
    return undefined;
  }
  const openBrace = traceBody.getChild('{');
  const closeBrace = traceBody.getChild('}');
  if (openBrace === null || closeBrace === null) {
    return undefined;
  }
  if (pos < openBrace.to || pos > closeBrace.from) {
    return undefined;
  }
  let from = openBrace.to;
  const steps = traceBody.getChildren('TraceStep');
  for (const step of steps) {
    if (step.to <= pos) {
      // Steps end with a `.`, so the step being typed starts after it.
      from = Math.max(from, step.to);
    } else if (step.from >= pos) {
      // There is a step after the cursor, so the enabled activations
      // computed after the last step are not the ones enabled here.
      return undefined;
    }
  }
  const before = state.doc.sliceString(from, pos);
  const leadingSpace = /^\s*/.exec(before)?.[0].length ?? 0;
  from += leadingSpace;
  const prefix = before.slice(leadingSpace);
  if (!STEP_PREFIX_REGEXP.test(prefix)) {
    return undefined;
  }
  return { from, prefix };
}

function createTraceCompletion(activation: TraceActivation): Completion {
  const details: string[] = [];
  if (activation.kind === 'decision') {
    details.push('decision');
  }
  if (!activation.certain) {
    details.push('may');
  }
  const completion: Completion = {
    label: activation.text,
    type: 'method',
    boost: TRACE_STEP_BOOST,
    info: 'Enabled after the previous step',
  };
  if (details.length > 0) {
    completion.detail = `\u00a0${details.join(', ')}`;
  }
  return completion;
}

/**
 * Suggests the activations enabled after the last step of the trace when typing
 * a new step at the end of the `trace` block.
 *
 * @param context The completion context.
 * @param activations The enabled activations from the last semantics result.
 * @returns The completions, or `null` if there is nothing to suggest.
 */
export default function traceCompletion(
  context: CompletionContext,
  activations: readonly TraceActivation[] | undefined,
): CompletionResult | null {
  if (activations === undefined || activations.length === 0) {
    return null;
  }
  const position = findTraceStepPosition(context.state, context.pos);
  if (position === undefined) {
    return null;
  }
  if (!context.explicit && position.prefix === '') {
    return null;
  }
  return {
    from: position.from,
    options: activations.map(createTraceCompletion),
    validFor: STEP_PREFIX_REGEXP,
  };
}
