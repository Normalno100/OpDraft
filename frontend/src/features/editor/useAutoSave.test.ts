import { act, renderHook } from '@testing-library/react';
import { afterEach, describe, expect, it, vi } from 'vitest';
import type { BlankDto, EditorOperation } from './editorTypes';
import { AUTOSAVE_INTERVAL_MS, useAutoSave } from './useAutoSave';

const OPERATION: EditorOperation = {
  id: 'op-1',
  type: 'DISCONNECT',
  targetDeviceId: 'dev:Ввод 1',
  groundingId: null,
  controlPlace: 'REMOTE',
  groupName: 'Основные операции',
  state: 'OPEN',
  source: 'HUMAN',
  note: 'Исходное примечание',
};

const EDITED_OPERATION: EditorOperation = {
  ...OPERATION,
  note: 'Изменённое примечание',
};

function makeBlank(version: number): BlankDto {
  return {
    id: 10,
    taskId: 100,
    substationId: 1,
    status: 'DRAFT',
    version,
    operations: [],
    requiresManualEdit: false,
    createdBy: 'operator',
    createdAt: '2026-01-15T08:00:00Z',
    updatedAt: '2026-01-15T08:00:00Z',
  };
}

describe('useAutoSave', () => {
  afterEach(() => {
    vi.useRealTimers();
  });

  it('автосохраняет изменения каждые 15 секунд', async () => {
    vi.useFakeTimers();
    const save = vi.fn().mockResolvedValue(makeBlank(2));
    const { result, rerender } = renderHook(
      ({ operations }) => useAutoSave({ enabled: true, operations, version: 1, save }),
      { initialProps: { operations: [OPERATION] } },
    );

    expect(result.current.status).toBe('idle');

    rerender({ operations: [EDITED_OPERATION] });
    expect(result.current.status).toBe('dirty');

    await act(async () => {
      await vi.advanceTimersByTimeAsync(AUTOSAVE_INTERVAL_MS - 1);
    });
    expect(save).not.toHaveBeenCalled();

    await act(async () => {
      await vi.advanceTimersByTimeAsync(1);
    });

    expect(save).toHaveBeenCalledTimes(1);
    expect(save).toHaveBeenCalledWith({ version: 1, operations: [EDITED_OPERATION] });
    expect(result.current.status).toBe('saved');
    expect(result.current.lastSavedAt).not.toBeNull();

    await act(async () => {
      await vi.advanceTimersByTimeAsync(AUTOSAVE_INTERVAL_MS * 2);
    });
    expect(save).toHaveBeenCalledTimes(1);
  });

  it('сохраняет несохранённые изменения при уходе со страницы', async () => {
    vi.useFakeTimers();
    const save = vi.fn().mockResolvedValue(makeBlank(2));
    const { rerender, unmount } = renderHook(
      ({ operations }) => useAutoSave({ enabled: true, operations, version: 1, save }),
      { initialProps: { operations: [OPERATION] } },
    );

    rerender({ operations: [EDITED_OPERATION] });
    unmount();

    await act(async () => {
      await Promise.resolve();
      await Promise.resolve();
    });

    expect(save).toHaveBeenCalledTimes(1);
    expect(save).toHaveBeenCalledWith({ version: 1, operations: [EDITED_OPERATION] });
  });

  it('не сохраняет, если изменений нет', async () => {
    vi.useFakeTimers();
    const save = vi.fn().mockResolvedValue(makeBlank(1));
    const { unmount } = renderHook(() =>
      useAutoSave({ enabled: true, operations: [OPERATION], version: 1, save }),
    );

    await act(async () => {
      await vi.advanceTimersByTimeAsync(AUTOSAVE_INTERVAL_MS * 3);
    });
    unmount();
    await act(async () => {
      await Promise.resolve();
    });

    expect(save).not.toHaveBeenCalled();
  });

  it('показывает конфликт версий при ответе 409', async () => {
    vi.useFakeTimers();
    const save = vi
      .fn()
      .mockRejectedValue({ status: 409, code: 'VERSION_CONFLICT', detail: 'Версия устарела' });
    const { result, rerender } = renderHook(
      ({ operations }) => useAutoSave({ enabled: true, operations, version: 1, save }),
      { initialProps: { operations: [OPERATION] } },
    );

    rerender({ operations: [EDITED_OPERATION] });
    await act(async () => {
      await vi.advanceTimersByTimeAsync(AUTOSAVE_INTERVAL_MS);
    });

    expect(result.current.status).toBe('conflict');
    expect(result.current.isDirty).toBe(true);
  });
});
