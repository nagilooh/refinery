/*
 * SPDX-FileCopyrightText: 2026 The Refinery Authors <https://refinery.tools/>
 *
 * SPDX-License-Identifier: EPL-2.0
 */

import CloseIcon from '@mui/icons-material/Close';
import Box from '@mui/material/Box';
import Chip from '@mui/material/Chip';
import IconButton from '@mui/material/IconButton';
import List from '@mui/material/List';
import ListItemButton from '@mui/material/ListItemButton';
import Stack from '@mui/material/Stack';
import Typography from '@mui/material/Typography';
import { styled } from '@mui/material/styles';
import { observer } from 'mobx-react-lite';

import Tooltip from '../Tooltip';

import type TraceStore from './TraceStore';

const StepText = styled('span', {
  name: 'TraceStepsPanel-StepText',
})(({ theme }) => ({
  ...theme.typography.editor,
  fontSize: '0.875rem',
  whiteSpace: 'pre',
  overflow: 'hidden',
  textOverflow: 'ellipsis',
  flexGrow: 1,
}));

const TraceSummary = observer(function TraceSummary({
  traceStore,
}: {
  traceStore: TraceStore;
}): React.ReactElement {
  const { stepCount, firedCount, firstFailure } = traceStore;
  if (stepCount === 0) {
    return (
      <Typography variant="body2" color="text.secondary">
        Click a step to add it to the <code>trace</code> block.
      </Typography>
    );
  }
  if (firstFailure === undefined) {
    return (
      <Typography variant="body2" color="text.secondary">
        {firedCount} of {stepCount} trace step{stepCount === 1 ? '' : 's'}{' '}
        fired.
      </Typography>
    );
  }
  return (
    <Typography variant="body2" color="error">
      Step {firstFailure.index + 1} did not fire
      {firstFailure.message ? `: ${firstFailure.message}` : '.'}
    </Typography>
  );
});

/**
 * Lists the transition and decision rule activations that may fire after the
 * `trace` block of the problem. Clicking one appends it to the trace.
 *
 * Only reads the semantics result and edits the text, so it works the same in
 * the browser and in the desktop app.
 */
export default observer(function TraceStepsPanel({
  traceStore,
}: {
  traceStore: TraceStore;
}): React.ReactElement {
  const { result } = traceStore;
  const activations = result?.activations ?? [];

  return (
    <Stack
      direction="column"
      sx={(theme) => ({
        borderTop: `1px solid ${theme.palette.outer.border}`,
        maxHeight: '35%',
        minHeight: '120px',
        flexShrink: 0,
      })}
    >
      <Stack
        direction="row"
        sx={{ alignItems: 'center', pl: 2, pr: 1, py: 0.5, gap: 1 }}
      >
        <Typography variant="subtitle2" component="h2">
          Steps
        </Typography>
        <Box sx={{ flexGrow: 1, minWidth: 0 }}>
          <TraceSummary traceStore={traceStore} />
        </Box>
        <Tooltip title="Close">
          <IconButton
            size="small"
            onClick={() => traceStore.closePanel()}
            aria-label="Close steps"
          >
            <CloseIcon fontSize="small" />
          </IconButton>
        </Tooltip>
      </Stack>
      <Box sx={{ overflow: 'auto', flexGrow: 1 }}>
        {result === undefined ? (
          <Typography variant="body2" color="text.secondary" sx={{ px: 2 }}>
            Waiting for the model semantics.
          </Typography>
        ) : activations.length === 0 ? (
          <Typography variant="body2" color="text.secondary" sx={{ px: 2 }}>
            No transition or decision rule can fire in this state.
          </Typography>
        ) : (
          <List dense disablePadding>
            {activations.map((activation) => (
              <ListItemButton
                key={activation.text}
                onClick={() => traceStore.insertStep(activation.text)}
                sx={{ gap: 1, px: 2 }}
              >
                <StepText>{activation.text}</StepText>
                {activation.kind === 'decision' && (
                  <Chip label="decision" size="small" variant="outlined" />
                )}
                {!activation.certain && (
                  <Tooltip title="The precondition may hold, but does not have to. Firing this step assumes it.">
                    <Chip label="may" size="small" variant="outlined" />
                  </Tooltip>
                )}
              </ListItemButton>
            ))}
          </List>
        )}
        {result?.truncated && (
          <Typography variant="body2" color="text.secondary" sx={{ px: 2 }}>
            More steps are enabled than shown.
          </Typography>
        )}
      </Box>
    </Stack>
  );
});
