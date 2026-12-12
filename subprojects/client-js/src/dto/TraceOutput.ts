/*
 * SPDX-FileCopyrightText: 2026 The Refinery Authors <https://refinery.tools/>
 *
 * SPDX-License-Identifier: EPL-2.0
 */

import z from 'zod/v4';

export const TraceStepStatus = z.enum([
  'fired',
  'not_enabled',
  'rejected',
  'invalid',
  'skipped',
]);

export type TraceStepStatus = z.infer<typeof TraceStepStatus>;

export const TraceStepResult = z.object({
  index: z.number().int().nonnegative(),
  status: TraceStepStatus,
  message: z.string().nullish(),
});

export type TraceStepResult = z.infer<typeof TraceStepResult>;

export const TraceActivation = z.object({
  rule: z.string(),
  kind: z.enum(['transition', 'decision']),
  arguments: z.string().array(),
  text: z.string(),
  certain: z.boolean(),
});

export type TraceActivation = z.infer<typeof TraceActivation>;

export const TraceOutput = z.object({
  steps: TraceStepResult.array(),
  activations: TraceActivation.array(),
  truncated: z.boolean(),
});

export type TraceOutput = z.infer<typeof TraceOutput>;
