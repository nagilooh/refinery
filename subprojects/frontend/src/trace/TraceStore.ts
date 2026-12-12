/*
 * SPDX-FileCopyrightText: 2026 The Refinery Authors <https://refinery.tools/>
 *
 * SPDX-License-Identifier: EPL-2.0
 */

import { getIndentUnit, indentString, syntaxTree } from '@codemirror/language';
import { EditorSelection, type EditorState } from '@codemirror/state';
import type { SyntaxNode } from '@lezer/common';
import type { TraceOutput } from '@tools.refinery/client';
import { makeAutoObservable, observable } from 'mobx';

/**
 * A text change that appends a step to the `trace` block of a problem.
 */
export interface TraceStepInsertion {
  from: number;
  insert: string;
  /** Position of the inserted step text, for selecting it after insertion. */
  stepFrom: number;
}

export function findTraceBody(state: EditorState): SyntaxNode | undefined {
  const tree = syntaxTree(state);
  let traceBody: SyntaxNode | undefined;
  for (
    let child = tree.topNode.firstChild;
    child !== null;
    child = child.nextSibling
  ) {
    if (child.name === 'TraceBlock') {
      traceBody = child.getChild('TraceBody') ?? undefined;
      // Steps go into the first `trace` block, the one the backend replays.
      break;
    }
  }
  return traceBody;
}

/**
 * Computes how to append `stepText` to the `trace` block of the document.
 *
 * If the document has no `trace` block yet, a new one is appended at the end of
 * the document.
 *
 * @param state The current editor state.
 * @param stepText The step to insert, such as `foo(car1, car2).`.
 * @returns The change to apply.
 */
export function computeTraceStepInsertion(
  state: EditorState,
  stepText: string,
): TraceStepInsertion {
  const indent = indentString(state, getIndentUnit(state));
  const traceBody = findTraceBody(state);
  if (traceBody !== undefined) {
    const steps = traceBody.getChildren('TraceStep');
    const lastStep = steps[steps.length - 1];
    const openBrace = traceBody.getChild('{');
    const anchor = lastStep ?? openBrace;
    const closeBrace = traceBody.getChild('}');
    if (anchor !== null && anchor !== undefined && closeBrace !== null) {
      let stepIndent = indent;
      if (lastStep !== undefined) {
        const line = state.doc.lineAt(lastStep.from);
        stepIndent = /^\s*/.exec(line.text)?.[0] ?? indent;
      }
      const prefix = `\n${stepIndent}`;
      // Keep the closing brace on its own line.
      const closeLine = state.doc.lineAt(closeBrace.from);
      const closeOnOwnLine =
        state.doc.sliceString(closeLine.from, closeBrace.from).trim() === '';
      const suffix = closeOnOwnLine ? '' : '\n';
      return {
        from: anchor.to,
        insert: `${prefix}${stepText}${suffix}`,
        stepFrom: anchor.to + prefix.length,
      };
    }
  }
  const { doc } = state;
  const text = doc.toString();
  let separator = '';
  if (text.length > 0) {
    if (text.endsWith('\n\n')) {
      separator = '';
    } else if (text.endsWith('\n')) {
      separator = '\n';
    } else {
      separator = '\n\n';
    }
  }
  const prefix = `${separator}trace {\n${indent}`;
  return {
    from: doc.length,
    insert: `${prefix}${stepText}\n}\n`,
    stepFrom: doc.length + prefix.length,
  };
}

/**
 * Holds the result of replaying the `trace` block, as computed by the model
 * semantics on the server.
 *
 * This store keeps no state of its own about the explored states: the trace is
 * always the text of the problem, so it works the same in the browser and in
 * the desktop app.
 */
export default class TraceStore {
  result: TraceOutput | undefined;

  panelOpen = false;

  constructor(
    private readonly getState: () => EditorState,
    private readonly dispatchChange: (
      insertion: TraceStepInsertion,
      stepLength: number,
    ) => void,
  ) {
    makeAutoObservable<TraceStore, 'getState' | 'dispatchChange'>(this, {
      result: observable.ref,
      getState: false,
      dispatchChange: false,
    });
  }

  setResult(result: TraceOutput | undefined): void {
    this.result = result;
  }

  togglePanel(): void {
    this.panelOpen = !this.panelOpen;
  }

  closePanel(): void {
    this.panelOpen = false;
  }

  get firedCount(): number {
    return (
      this.result?.steps.filter(({ status }) => status === 'fired').length ?? 0
    );
  }

  get stepCount(): number {
    return this.result?.steps.length ?? 0;
  }

  get firstFailure(): TraceOutput['steps'][number] | undefined {
    return this.result?.steps.find(
      ({ status }) => status !== 'fired' && status !== 'skipped',
    );
  }

  insertStep(stepText: string): void {
    const insertion = computeTraceStepInsertion(this.getState(), stepText);
    this.dispatchChange(insertion, stepText.length);
  }
}

export function selectInsertedStep(
  insertion: TraceStepInsertion,
  stepLength: number,
): EditorSelection {
  return EditorSelection.single(
    insertion.stepFrom,
    insertion.stepFrom + stepLength,
  );
}
