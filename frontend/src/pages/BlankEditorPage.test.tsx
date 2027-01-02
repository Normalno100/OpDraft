import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import { MemoryRouter, Route, Routes } from 'react-router-dom';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import type {
  BlankDto,
  BlankOperationRequest,
  VerificationIssue,
  VerificationReport,
} from '../features/editor/editorTypes';
import { BlankEditorPage } from './BlankEditorPage';

const { getMock, putMock, postMock } = vi.hoisted(() => ({
  getMock: vi.fn(),
  putMock: vi.fn(),
  postMock: vi.fn(),
}));

vi.mock('../api/client', () => ({
  api: {
    GET: (...args: unknown[]) => getMock(...args),
    PUT: (...args: unknown[]) => putMock(...args),
    POST: (...args: unknown[]) => postMock(...args),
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

function makeBlank(
  version = 1,
  operations: BlankDto['operations'] = [],
  verification?: VerificationReport,
  status: BlankDto['status'] = 'DRAFT',
): BlankDto {
  return {
    id: 10,
    taskId: 100,
    substationId: 1,
    status,
    version,
    operations,
    verification,
    requiresManualEdit: false,
    createdBy: 'operator',
    createdAt: '2026-01-15T08:00:00Z',
    updatedAt: '2026-01-15T08:00:00Z',
  };
}

const ERROR_ISSUE: VerificationIssue = {
  type: 'ENERGIZED_GROUNDING',
  operationId: 'op-1',
  deviceId: 'dev:Ввод 1',
  message: 'Заземление наведено на аппарат под напряжением',
  ruleId: 'PILOT-BR-001',
  normativeRef: 'ПУЭ п. 1.7.42',
  severity: 'ERROR',
};

const WARNING_ISSUE: VerificationIssue = {
  type: 'BLOCKING_RULE_VIOLATION',
  operationId: 'op-2',
  deviceId: 'dev:Ввод 2',
  message: 'Операция требует подтверждения диспетчера',
  ruleId: 'PILOT-PR-001',
  normativeRef: 'Правила переключений п. 2.3',
  severity: 'WARNING',
};

function makeReport(issues: VerificationIssue[]): VerificationReport {
  return {
    valid: issues.length === 0,
    issues,
    predictedState: [{ deviceId: 'dev:Ввод 1', state: 'OPEN' }],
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
    postMock.mockReset();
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
    postMock.mockImplementation((path: string) => {
      if (path === '/blanks/{id}/verify') {
        return Promise.resolve({ data: makeReport([]) });
      }
      if (path === '/blanks/{id}/submit') {
        return Promise.resolve({
          data: makeBlank(2, INITIAL_OPERATIONS, makeReport([]), 'ON_APPROVAL'),
        });
      }
      return Promise.resolve({ data: undefined });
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

  it('показывает отчёт, подсвечивает ERROR/WARNING и открывает детали замечания', async () => {
    const report = makeReport([ERROR_ISSUE, WARNING_ISSUE]);
    getMock.mockImplementation((path: string) => {
      if (path === '/blanks/{id}') {
        return Promise.resolve({
          data: makeBlank(1, INITIAL_OPERATIONS, report, 'NEEDS_CORRECTION'),
        });
      }
      return Promise.resolve({ data: undefined });
    });

    renderEditor();
    await screen.findByRole('heading', { name: 'Редактор бланка №10' });

    expect(screen.getByTestId('verification-verdict')).toHaveTextContent('Вердикт: ошибки (1)');
    expect(screen.getByTestId('predicted-state-dev:Ввод 1')).toHaveTextContent('dev:Ввод 1');
    expect(screen.getByTestId('predicted-state-dev:Ввод 1')).toHaveTextContent('Отключено');

    const errorRow = screen.getByTestId('operation-row-op-1');
    const warningRow = screen.getByTestId('operation-row-op-2');
    expect(errorRow).toHaveAttribute('data-severity', 'ERROR');
    expect(errorRow.style.border).toBe('2px solid rgb(255, 77, 79)');
    expect(errorRow.style.background).toBe('rgb(255, 216, 214)');
    expect(warningRow).toHaveAttribute('data-severity', 'WARNING');
    expect(warningRow.style.border).toBe('2px solid rgb(250, 173, 20)');
    expect(warningRow.style.background).toBe('rgb(255, 251, 230)');

    fireEvent.click(errorRow);
    expect(screen.getByTestId('issue-detail-panel')).toBeInTheDocument();
    expect(screen.getByTestId('issue-detail-message')).toHaveTextContent(ERROR_ISSUE.message);
    expect(screen.getByTestId('issue-detail-rule-id')).toHaveTextContent(ERROR_ISSUE.ruleId);
    expect(screen.getByTestId('issue-detail-normative-ref')).toHaveTextContent(
      ERROR_ISSUE.normativeRef,
    );

    fireEvent.click(screen.getByTestId('verification-issue-1'));
    expect(screen.getByTestId('issue-detail-message')).toHaveTextContent(WARNING_ISSUE.message);
    expect(screen.getByTestId('issue-detail-rule-id')).toHaveTextContent(WARNING_ISSUE.ruleId);
  });

  it('повторно проверяет бланк по кнопке «Перепроверить» и обновляет подсветку', async () => {
    const warningReport = makeReport([WARNING_ISSUE]);
    postMock.mockImplementation((path: string) => {
      if (path === '/blanks/{id}/verify') {
        return Promise.resolve({ data: warningReport });
      }
      return Promise.resolve({ data: undefined });
    });

    renderEditor();
    await screen.findByRole('heading', { name: 'Редактор бланка №10' });
    expect(screen.getByText(/Отчёт ещё не сформирован/)).toBeInTheDocument();

    fireEvent.click(screen.getByRole('button', { name: /Перепроверить/ }));

    await waitFor(() => {
      expect(screen.getByTestId('verification-verdict')).toHaveTextContent(
        'Вердикт: предупреждения (1)',
      );
    });
    expect(postMock).toHaveBeenCalledWith('/blanks/{id}/verify', {
      params: { path: { id: 10 } },
    });
    expect(screen.getByTestId('operation-row-op-2')).toHaveAttribute('data-severity', 'WARNING');
  });

  it('блокирует отправку на согласование при наличии ERROR', async () => {
    const report = makeReport([ERROR_ISSUE]);
    getMock.mockImplementation((path: string) => {
      if (path === '/blanks/{id}') {
        return Promise.resolve({
          data: makeBlank(1, INITIAL_OPERATIONS, report, 'NEEDS_CORRECTION'),
        });
      }
      return Promise.resolve({ data: undefined });
    });

    renderEditor();
    await screen.findByRole('heading', { name: 'Редактор бланка №10' });

    expect(screen.getByText('Отправка на согласование заблокирована')).toBeInTheDocument();
    const submitButton = screen.getByRole('button', { name: 'Отправить на согласование' });
    expect(submitButton).toBeDisabled();
    fireEvent.click(submitButton);
    expect(postMock).not.toHaveBeenCalled();
  });

  it('требует пояснение при WARNING и отправляет бланк с ним', async () => {
    const report = makeReport([WARNING_ISSUE]);
    getMock.mockImplementation((path: string) => {
      if (path === '/blanks/{id}') {
        return Promise.resolve({
          data: makeBlank(1, INITIAL_OPERATIONS, report, 'NEEDS_CORRECTION'),
        });
      }
      return Promise.resolve({ data: undefined });
    });
    postMock.mockImplementation((path: string) => {
      if (path === '/blanks/{id}/verify') {
        return Promise.resolve({ data: report });
      }
      if (path === '/blanks/{id}/submit') {
        return Promise.resolve({
          data: makeBlank(3, INITIAL_OPERATIONS, report, 'ON_APPROVAL'),
        });
      }
      return Promise.resolve({ data: undefined });
    });

    renderEditor();
    await screen.findByRole('heading', { name: 'Редактор бланка №10' });

    expect(screen.getByTestId('warning-explanation-required')).toBeInTheDocument();
    const submitButton = screen.getByRole('button', { name: 'Отправить на согласование' });
    expect(submitButton).toBeDisabled();
    fireEvent.click(submitButton);
    expect(postMock).not.toHaveBeenCalled();

    fireEvent.change(screen.getByLabelText('Пояснение к предупреждениям'), {
      target: { value: 'Предупреждение принято оператором' },
    });
    expect(submitButton).toBeEnabled();
    fireEvent.click(submitButton);

    await waitFor(() => {
      expect(postMock).toHaveBeenCalledTimes(2);
    });
    const [verifyCall, submitCall] = postMock.mock.calls as Array<
      [string, { params?: { path?: { id?: number } }; body?: { comment?: string | null } }]
    >;
    expect(verifyCall[0]).toBe('/blanks/{id}/verify');
    expect(verifyCall[1].params?.path?.id).toBe(10);
    expect(submitCall[0]).toBe('/blanks/{id}/submit');
    expect(submitCall[1].params?.path?.id).toBe(10);
    expect(submitCall[1].body?.comment).toBe('Предупреждение принято оператором');
  });

  it('показывает детализацию guardrails и предупреждение о ручной правке', async () => {
    const guardrail: BlankDto['guardrail'] = {
      accepted: true,
      requiresManualEdit: true,
      confidence: 0.5,
      issues: [
        {
          type: 'LOW_CONFIDENCE',
          message: 'Уверенность черновика ниже порога 0.6',
          ruleId: 'GUARDRAIL_CONFIDENCE_THRESHOLD',
          normativeRef: 'ТЗ OpDraft §4 п.5',
          severity: 'WARNING',
        },
        {
          type: 'AMBIGUOUS_DEVICE',
          operationId: 'op-1',
          deviceId: 'Секция',
          message: 'Наименование «Секция» неоднозначно',
          ruleId: 'GUARDRAIL_AMBIGUOUS_DEVICE',
          normativeRef: 'ТЗ OpDraft §4 п.2',
          severity: 'WARNING',
        },
      ],
      ambiguousEntities: [{ text: 'Секция', operationId: 'op-1', reason: 'несколько совпадений' }],
    };
    getMock.mockImplementation((path: string) => {
      if (path === '/blanks/{id}') {
        return Promise.resolve({
          data: {
            ...makeBlank(1, INITIAL_OPERATIONS),
            requiresManualEdit: true,
            guardrail,
          },
        });
      }
      return Promise.resolve({ data: undefined });
    });

    renderEditor();
    await screen.findByRole('heading', { name: 'Редактор бланка №10' });

    expect(screen.getByTestId('blank-manual-edit-alert')).toHaveTextContent(
      'Черновик ИИ требует ручной правки',
    );
    expect(screen.getByTestId('guardrail-panel')).toBeInTheDocument();
    expect(screen.getByTestId('guardrail-accepted')).toHaveTextContent('Проверка пройдена');
    expect(screen.getByTestId('guardrail-confidence')).toHaveTextContent('50%');
    expect(screen.getByTestId('guardrail-manual-edit')).toHaveTextContent(
      'Черновик требует ручной правки',
    );
    expect(screen.getByTestId('guardrail-issue-0')).toHaveTextContent(
      'Уверенность черновика ниже порога 0.6',
    );
    expect(screen.getByTestId('guardrail-issue-0')).toHaveTextContent(
      'GUARDRAIL_CONFIDENCE_THRESHOLD',
    );
    expect(screen.getByTestId('guardrail-issue-0')).toHaveTextContent('ТЗ OpDraft §4 п.5');
    expect(screen.getByTestId('guardrail-issue-1')).toHaveTextContent('Неоднозначный аппарат');
    expect(screen.getByTestId('guardrail-issue-1')).toHaveTextContent('Операция: op-1');
    expect(screen.getByTestId('guardrail-ambiguous-0')).toHaveTextContent('Секция');
    expect(screen.getByTestId('guardrail-ambiguous-0')).toHaveTextContent('несколько совпадений');
  });

  it('не показывает панель guardrails для бланка без детализации', async () => {
    renderEditor();
    await screen.findByRole('heading', { name: 'Редактор бланка №10' });

    expect(screen.queryByTestId('guardrail-panel')).not.toBeInTheDocument();
    expect(screen.queryByTestId('blank-manual-edit-alert')).not.toBeInTheDocument();
  });
});
