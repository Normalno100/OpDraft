import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import { MemoryRouter, Route, Routes } from 'react-router-dom';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import type { BlankDto, BlankOperationRequest } from '../features/editor/editorTypes';
import { BlankEditorPage } from './BlankEditorPage';

const { getMock, putMock } = vi.hoisted(() => ({
  getMock: vi.fn(),
  putMock: vi.fn(),
}));

vi.mock('../api/client', () => ({
  api: {
    GET: (...args: unknown[]) => getMock(...args),
    PUT: (...args: unknown[]) => putMock(...args),
  },
  problemMessage: (error: unknown, fallback: string) => {
    if (typeof error === 'object' && error !== null && 'detail' in error) {
      const detail = (error as { detail?: unknown }).detail;
      if (typeof detail === 'string' && detail.trim()) {
        return detail;
      }
    }
    return fallback;
  },
}));

interface PutOptions {
  params?: {
    path?: {
      id?: number;
    };
  };
  body?: {
    version?: number | null;
    operations: BlankOperationRequest[];
  };
}

function makeBlank(version = 1, operations: BlankDto['operations'] = []): BlankDto {
  return {
    id: 10,
    taskId: 100,
    substationId: 1,
    status: 'DRAFT',
    version,
    operations,
    requiresManualEdit: false,
    createdBy: 'operator',
    createdAt: '2026-01-15T08:00:00Z',
    updatedAt: '2026-01-15T08:00:00Z',
  };
}

const INITIAL_OPERATIONS: BlankDto['operations'] = [
  {
    id: 'op-1',
    type: 'DISCONNECT',
    targetDeviceId: 'dev:Ввод 1',
    groundingId: null,
    controlPlace: 'REMOTE',
    groupName: 'Подготовка',
    state: 'OPEN',
    source: 'AI',
    note: 'Черновик ИИ',
    executed: false,
    executedAt: null,
    executedBy: null,
  },
  {
    id: 'op-2',
    type: 'CONNECT',
    targetDeviceId: 'dev:Ввод 2',
    groundingId: null,
    controlPlace: 'LOCAL',
    groupName: 'Основные операции',
    state: 'CLOSED',
    source: 'HUMAN',
    note: 'Правка оператора',
    executed: false,
    executedAt: null,
    executedBy: null,
  },
];

function renderEditor() {
  const queryClient = new QueryClient({
    defaultOptions: {
      queries: { retry: false },
      mutations: { retry: false },
    },
  });
  return render(
    <MemoryRouter initialEntries={['/blanks/10']}>
      <QueryClientProvider client={queryClient}>
        <Routes>
          <Route path="/blanks/:blankId" element={<BlankEditorPage />} />
        </Routes>
      </QueryClientProvider>
    </MemoryRouter>,
  );
}

function operationRows(): HTMLElement[] {
  return screen
    .getAllByRole('treeitem')
    .filter((element) => element.getAttribute('aria-level') === '2');
}

describe('BlankEditorPage', () => {
  beforeEach(() => {
    getMock.mockReset();
    putMock.mockReset();
    getMock.mockImplementation((path: string) => {
      if (path === '/blanks/{id}') {
        return Promise.resolve({ data: makeBlank(1, INITIAL_OPERATIONS) });
      }
      return Promise.resolve({ data: undefined });
    });
    putMock.mockImplementation((_path: string, options: PutOptions) => {
      const body = options.body;
      const savedOperations = (body?.operations ?? []).map((operation) => ({
        ...operation,
        groundingId: operation.groundingId ?? null,
        controlPlace: operation.controlPlace ?? null,
        groupName: operation.groupName ?? null,
        state: operation.state ?? null,
        note: operation.note ?? null,
        executed: false,
        executedAt: null,
        executedBy: null,
      }));
      return Promise.resolve({ data: makeBlank((body?.version ?? 0) + 1, savedOperations) });
    });
  });

  it('загружает бланк и показывает дерево операций с группами, нумерацией и метками источника', async () => {
    renderEditor();

    expect(await screen.findByRole('heading', { name: 'Редактор бланка №10' })).toBeInTheDocument();
    expect(screen.getByText('Группа: Подготовка')).toBeInTheDocument();
    expect(screen.getByText('Группа: Основные операции')).toBeInTheDocument();

    expect(
      screen.getByRole('treeitem', {
        name: '1. Отключить, аппарат dev:Ввод 1, состояние Отключено, место управления Дистанционное, источник ИИ',
      }),
    ).toBeInTheDocument();
    expect(
      screen.getByRole('treeitem', {
        name: '2. Включить, аппарат dev:Ввод 2, состояние Включено, место управления Местное, источник человек',
      }),
    ).toBeInTheDocument();
    expect(screen.getByTestId('save-status')).toHaveTextContent('Нет изменений');
  });

  it('перекрашивает метку ИИ в «человек» при правке и поддерживает undo/redo', async () => {
    renderEditor();
    await screen.findByRole('heading', { name: 'Редактор бланка №10' });

    const noteInput = screen.getByLabelText('Примечание');
    expect(noteInput).toHaveValue('Черновик ИИ');

    fireEvent.change(noteInput, { target: { value: 'Исправлено человеком' } });
    expect(screen.getByLabelText('Примечание')).toHaveValue('Исправлено человеком');
    expect(
      screen.getByRole('treeitem', {
        name: '1. Отключить, аппарат dev:Ввод 1, состояние Отключено, место управления Дистанционное, источник человек',
      }),
    ).toBeInTheDocument();
    expect(screen.getByTestId('save-status')).toHaveTextContent('Есть несохранённые изменения');

    fireEvent.click(screen.getByRole('button', { name: /Отменить/ }));
    expect(screen.getByLabelText('Примечание')).toHaveValue('Черновик ИИ');
    expect(
      screen.getByRole('treeitem', {
        name: '1. Отключить, аппарат dev:Ввод 1, состояние Отключено, место управления Дистанционное, источник ИИ',
      }),
    ).toBeInTheDocument();

    fireEvent.click(screen.getByRole('button', { name: /Повторить/ }));
    expect(screen.getByLabelText('Примечание')).toHaveValue('Исправлено человеком');
    expect(
      screen.getByRole('treeitem', {
        name: '1. Отключить, аппарат dev:Ввод 1, состояние Отключено, место управления Дистанционное, источник человек',
      }),
    ).toBeInTheDocument();
  });

  it('добавляет, сдвигает и удаляет операции клавиатурой с возможностью undo/redo', async () => {
    renderEditor();
    await screen.findByRole('heading', { name: 'Редактор бланка №10' });
    const tree = screen.getByRole('tree', { name: 'Дерево операций' });

    fireEvent.keyDown(tree, { key: 'Insert' });
    expect(operationRows()).toHaveLength(3);
    expect(operationRows()[1]).toHaveTextContent('dev:новый-аппарат');

    fireEvent.keyDown(tree, { key: 'ArrowDown', altKey: true });
    expect(operationRows()[2]).toHaveTextContent('dev:новый-аппарат');

    fireEvent.keyDown(tree, { key: 'Delete' });
    expect(operationRows()).toHaveLength(2);
    expect(screen.queryByText('dev:новый-аппарат')).not.toBeInTheDocument();

    fireEvent.keyDown(tree, { key: 'z', ctrlKey: true });
    expect(operationRows()).toHaveLength(3);
    expect(operationRows()[2]).toHaveTextContent('dev:новый-аппарат');

    fireEvent.keyDown(tree, { key: 'z', ctrlKey: true, shiftKey: true });
    expect(operationRows()).toHaveLength(2);
  });

  it('сохраняет изменения по кнопке и показывает индикатор сохранения', async () => {
    renderEditor();
    await screen.findByRole('heading', { name: 'Редактор бланка №10' });

    fireEvent.change(screen.getByLabelText('Примечание'), {
      target: { value: 'Сохранено вручную' },
    });
    fireEvent.click(screen.getByRole('button', { name: /Сохранить/ }));

    await waitFor(() => {
      expect(putMock).toHaveBeenCalledTimes(1);
    });
    const [, options] = putMock.mock.calls[0] as [string, PutOptions];
    expect(options.params?.path?.id).toBe(10);
    expect(options.body?.version).toBe(1);
    expect(options.body?.operations[0]).toMatchObject({
      id: 'op-1',
      note: 'Сохранено вручную',
      source: 'HUMAN',
      groupName: 'Подготовка',
      state: 'OPEN',
    });

    await waitFor(() => {
      expect(screen.getByTestId('save-status')).toHaveTextContent('Сохранено');
    });
  });

  it('сохраняет изменения при уходе со страницы', async () => {
    const { unmount } = renderEditor();
    await screen.findByRole('heading', { name: 'Редактор бланка №10' });

    fireEvent.change(screen.getByLabelText('Примечание'), {
      target: { value: 'Сохранено при уходе' },
    });
    unmount();

    await waitFor(() => {
      expect(putMock).toHaveBeenCalledTimes(1);
    });
    const [, options] = putMock.mock.calls[0] as [string, PutOptions];
    expect(options.params?.path?.id).toBe(10);
    expect(options.body?.version).toBe(1);
    expect(options.body?.operations[0]).toMatchObject({
      id: 'op-1',
      note: 'Сохранено при уходе',
      source: 'HUMAN',
    });
  });
});
