import { useCallback, useEffect, useMemo, useRef, useState } from 'react';
import { serializeOperations, type BlankDto, type EditorOperation } from './editorTypes';

export const AUTOSAVE_INTERVAL_MS = 15_000;

export type SaveStatus = 'idle' | 'dirty' | 'saving' | 'saved' | 'error' | 'conflict';

export type SaveBlankOperationsHandler = (input: {
  version: number;
  operations: EditorOperation[];
}) => Promise<BlankDto>;

interface UseAutoSaveOptions {
  enabled: boolean;
  operations: EditorOperation[];
  version: number;
  save: SaveBlankOperationsHandler;
  onSaved?: (blank: BlankDto) => void;
  intervalMs?: number;
}

function isVersionConflict(error: unknown): boolean {
  if (typeof error !== 'object' || error === null) {
    return false;
  }
  const candidate = error as { code?: unknown; status?: unknown };
  return candidate.code === 'VERSION_CONFLICT' || candidate.status === 409;
}

export function useAutoSave({
  enabled,
  operations,
  version,
  save,
  onSaved,
  intervalMs = AUTOSAVE_INTERVAL_MS,
}: UseAutoSaveOptions) {
  const [savedSignature, setSavedSignature] = useState(() => serializeOperations(operations));
  const [status, setStatus] = useState<SaveStatus>('idle');
  const [lastSavedAt, setLastSavedAt] = useState<Date | null>(null);
  const [error, setError] = useState<unknown>(null);

  const signature = useMemo(() => serializeOperations(operations), [operations]);
  const operationsRef = useRef(operations);
  const versionRef = useRef(version);
  const saveRef = useRef(save);
  const onSavedRef = useRef(onSaved);
  const enabledRef = useRef(enabled);
  const savedSignatureRef = useRef(savedSignature);
  const savingRef = useRef(false);
  const mountedRef = useRef(true);

  operationsRef.current = operations;
  versionRef.current = version;
  saveRef.current = save;
  onSavedRef.current = onSaved;
  enabledRef.current = enabled;
  savedSignatureRef.current = savedSignature;

  const isDirty = enabled && signature !== savedSignature;

  useEffect(() => {
    mountedRef.current = true;
    return () => {
      mountedRef.current = false;
    };
  }, []);

  const performSave = useCallback(async (): Promise<boolean> => {
    if (!enabledRef.current || savingRef.current) {
      return false;
    }
    const snapshotOperations = operationsRef.current;
    const snapshotSignature = serializeOperations(snapshotOperations);
    if (snapshotSignature === savedSignatureRef.current) {
      return true;
    }

    savingRef.current = true;
    if (mountedRef.current) {
      setStatus('saving');
      setError(null);
    }

    try {
      const saved = await saveRef.current({
        version: versionRef.current,
        operations: snapshotOperations,
      });
      savedSignatureRef.current = snapshotSignature;
      versionRef.current = saved.version;
      if (mountedRef.current) {
        setSavedSignature(snapshotSignature);
        setLastSavedAt(new Date());
        setStatus('saved');
        setError(null);
        onSavedRef.current?.(saved);
      }
      return true;
    } catch (saveError) {
      if (mountedRef.current) {
        setStatus(isVersionConflict(saveError) ? 'conflict' : 'error');
        setError(saveError);
      }
      return false;
    } finally {
      savingRef.current = false;
    }
  }, []);

  useEffect(() => {
    if (!enabled) {
      return;
    }
    const timer = window.setInterval(() => {
      void performSave();
    }, intervalMs);
    return () => {
      window.clearInterval(timer);
      if (serializeOperations(operationsRef.current) !== savedSignatureRef.current) {
        void performSave();
      }
    };
  }, [enabled, intervalMs, performSave]);

  useEffect(() => {
    if (!enabled) {
      return;
    }
    const handleBeforeUnload = () => {
      if (serializeOperations(operationsRef.current) !== savedSignatureRef.current) {
        void performSave();
      }
    };
    window.addEventListener('beforeunload', handleBeforeUnload);
    return () => {
      window.removeEventListener('beforeunload', handleBeforeUnload);
    };
  }, [enabled, performSave]);

  const saveNow = useCallback(() => performSave(), [performSave]);

  let effectiveStatus: SaveStatus;
  if (status === 'saving' || status === 'conflict' || status === 'error') {
    effectiveStatus = status;
  } else if (isDirty) {
    effectiveStatus = 'dirty';
  } else {
    effectiveStatus = status;
  }

  return {
    status: effectiveStatus,
    isDirty,
    lastSavedAt,
    error,
    saveNow,
  };
}
