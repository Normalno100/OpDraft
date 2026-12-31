import { useCallback, useState } from 'react';
import type { EditorOperation } from './editorTypes';

interface HistoryState {
  past: EditorOperation[][];
  present: EditorOperation[];
  future: EditorOperation[][];
}

export function useOperationHistory(initialOperations: EditorOperation[]) {
  const [history, setHistory] = useState<HistoryState>(() => ({
    past: [],
    present: initialOperations,
    future: [],
  }));

  const commit = useCallback((updater: (operations: EditorOperation[]) => EditorOperation[]) => {
    setHistory((previous) => {
      const next = updater(previous.present);
      if (next === previous.present) {
        return previous;
      }
      return {
        past: [...previous.past, previous.present],
        present: next,
        future: [],
      };
    });
  }, []);

  const updateOperation = useCallback(
    (id: string, patch: Partial<EditorOperation>) => {
      commit((operations) => {
        let changed = false;
        const next = operations.map((operation) => {
          if (operation.id !== id) {
            return operation;
          }
          const hasChanges = Object.entries(patch).some(
            ([key, value]) => operation[key as keyof EditorOperation] !== value,
          );
          if (!hasChanges) {
            return operation;
          }
          changed = true;
          const updated: EditorOperation = { ...operation, ...patch };
          if (operation.source === 'AI') {
            updated.source = 'HUMAN';
          }
          return updated;
        });
        return changed ? next : operations;
      });
    },
    [commit],
  );

  const addOperation = useCallback(
    (operation: EditorOperation, afterId?: string | null) => {
      commit((operations) => {
        const next = [...operations];
        const index = afterId ? next.findIndex((item) => item.id === afterId) : -1;
        if (index >= 0) {
          next.splice(index + 1, 0, operation);
        } else {
          next.push(operation);
        }
        return next;
      });
    },
    [commit],
  );

  const deleteOperation = useCallback(
    (id: string) => {
      commit((operations) => {
        if (!operations.some((operation) => operation.id === id)) {
          return operations;
        }
        return operations.filter((operation) => operation.id !== id);
      });
    },
    [commit],
  );

  const moveOperation = useCallback(
    (id: string, delta: -1 | 1) => {
      commit((operations) => {
        const index = operations.findIndex((operation) => operation.id === id);
        const target = index + delta;
        if (index < 0 || target < 0 || target >= operations.length) {
          return operations;
        }
        const next = [...operations];
        [next[index], next[target]] = [next[target], next[index]];
        return next;
      });
    },
    [commit],
  );

  const undo = useCallback(() => {
    setHistory((previous) => {
      if (previous.past.length === 0) {
        return previous;
      }
      const restored = previous.past[previous.past.length - 1];
      return {
        past: previous.past.slice(0, -1),
        present: restored,
        future: [previous.present, ...previous.future],
      };
    });
  }, []);

  const redo = useCallback(() => {
    setHistory((previous) => {
      if (previous.future.length === 0) {
        return previous;
      }
      const [restored, ...rest] = previous.future;
      return {
        past: [...previous.past, previous.present],
        present: restored,
        future: rest,
      };
    });
  }, []);

  return {
    operations: history.present,
    canUndo: history.past.length > 0,
    canRedo: history.future.length > 0,
    updateOperation,
    addOperation,
    deleteOperation,
    moveOperation,
    undo,
    redo,
  };
}
