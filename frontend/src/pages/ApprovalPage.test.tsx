import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { fireEvent, render, screen, waitFor, within } from '@testing-library/react';
import { MemoryRouter, Route, Routes } from 'react-router-dom';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import type { BlankHistoryDto } from '../features/approval/approvalTypes';
import { formatDateTime } from '../features/dashboard/dashboardConstants';
import type { BlankDto, VerificationReport } from '../features/editor/editorTypes';
import { useAuthStore } from '../stores/authStore';
import { ApprovalPage } from './ApprovalPage';

const { getMock, postMock } = vi.hoisted(() => ({
  getMock: vi.fn(),
  postMock: vi.fn(),
}));

vi.mock('../api/client', () => ({
  api: {
    GET: (...args: unknown[]) => getMock(...args),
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

const WARNING_REPORT: VerificationReport = {
  valid: false,
  issues: [
    {
      type: 'BLOCKING_RULE_VIOLATION',
      operationId: 'op-human',
      deviceId: 'dev:Ввод 2',
      message: 'Операция требует подтверждения диспетчера',
      ruleId: 'PILOT-PR-001',
      normativeRef: 'Правила переключений п. 2.3',
      severity: 'WARNING',
    },
  ],
  predictedState: [{ deviceId: 'dev:Ввод 1', state: 'OPEN' }],
};

const VALID_REPORT: VerificationReport = {
  valid: true,
  issues: [],
  predictedState: [{ deviceId: 'dev:Ввод 1', state: 'OPEN' }],
};

function makeBlank(overrides: Partial<BlankDto> = {}): BlankDto {
  return {
    id: 10,
    taskId: 100,
    substationId: 1,
    status: 'ON_APPROVAL',
    version: 3,
    operations: [
      {
        id: 'op-ai',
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
        id: 'op-human',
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
    ],
    verification: WARNING_REPORT,
    requiresManualEdit: false,
    createdBy: 'operator',
    createdAt: '2026-01-15T08:00:00Z',
    updatedAt: '2026-01-15T10:00:00Z',
    ...overrides,
  };
}

const HISTORY: BlankHistoryDto = {
  statusHistory: [
    {
      id: 1,
      fromStatus: 'DRAFT',
      toStatus: 'UNDER_VERIFICATION',
      transition: 'VERIFY_PASSED',
      comment: null,
      changedBy: 'engineer',
      changedAt: '2026-01-15T09:00:00Z',
    },
    {
      id: 2,
      fromStatus: 'UNDER_VERIFICATION',
      toStatus: 'ON_APPROVAL',
      transition: 'SUBMIT',
      comment: 'На согласование',
      changedBy: 'operator',
      changedAt: '2026-01-15T10:00:00Z',
    },
  ],
  verificationHistory: [
    {
      id: 1,
      verifiedBy: 'engineer',
      verifiedAt: '2026-01-15T09:00:00Z',
      report: WARNING_REPORT,
    },
    {
      id: 2,
      verifiedBy: 'operator',
      verifiedAt: '2026-01-15T10:00:00Z',
      report: VALID_REPORT,
    },
  ],
};

function renderApprovalPage() {
  const queryClient = new QueryClient({
    defaultOptions: {
      queries: { retry: false },
      mutations: { retry: false },
    },
  });
  return render(
    <MemoryRouter initialEntries={['/blanks/10/approval']}>
      <QueryClientProvider client={queryClient}>
        <Routes>
          <Route path="/blanks/:blankId/approval" element={<ApprovalPage />} />
        </Routes>
      </QueryClientProvider>
    </MemoryRouter>,
  );
}

describe('ApprovalPage', () => {
  beforeEach(() => {
    getMock.mockReset();
    postMock.mockReset();
    useAuthStore.setState({ roles: ['DISPATCHER'] });
    getMock.mockImplementation((path: string) => {
      if (path === '/blanks/{id}') {
        return Promise.resolve({ data: makeBlank() });
      }
      if (path === '/blanks/{id}/history') {
        return Promise.resolve({ data: HISTORY });
      }
      return Promise.resolve({ data: undefined });
    });
    postMock.mockImplementation((path: string) => {
      if (path === '/blanks/{id}/approve') {
        return Promise.resolve({
          data: makeBlank({ status: 'APPROVED', version: 4 }),
        });
      }
      if (path === '/blanks/{id}/reject') {
        return Promise.resolve({
          data: makeBlank({ status: 'NEEDS_CORRECTION', version: 4 }),
        });
      }
      return Promise.resolve({ data: undefined });
    });
  });

  afterEach(() => {
    useAuthStore.setState({ roles: [] });
  });

  it('показывает бланк в режиме чтения, сводку изменений, историю проверок и ленту статусов', async () => {
    renderApprovalPage();
    await screen.findByRole('heading', { name: 'Согласование бланка №10' });

    expect(screen.getByText('Режим чтения')).toBeInTheDocument();

    const summary = screen.getByTestId('change-summary');
    expect(within(summary).getByText('Изменено / добавлено человеком')).toBeInTheDocument();
    expect(screen.getByTestId('change-summary-op-op-human')).toHaveTextContent('dev:Ввод 2');
    expect(screen.getByTestId('change-summary-op-op-human')).toHaveTextContent(
      'Примечание: Правка оператора',
    );
    expect(screen.queryByTestId('change-summary-op-op-ai')).not.toBeInTheDocument();

    expect(screen.getByTestId('operation-row-op-ai')).toHaveTextContent('dev:Ввод 1');
    expect(screen.getByTestId('operation-row-op-human')).toHaveTextContent('dev:Ввод 2');
    expect(screen.getByTestId('operation-row-op-human')).toHaveAttribute(
      'data-severity',
      'WARNING',
    );

    const warningCheck = await screen.findByTestId('verification-history-item-1');
    expect(warningCheck).toHaveTextContent('Предупреждения (1)');
    expect(warningCheck).toHaveTextContent('Проверил: engineer');
    expect(warningCheck).toHaveTextContent(formatDateTime('2026-01-15T09:00:00Z'));
    expect(warningCheck).toHaveTextContent('Операция требует подтверждения диспетчера');
    expect(warningCheck).toHaveTextContent('PILOT-PR-001');
    expect(warningCheck).toHaveTextContent('Правила переключений п. 2.3');
    expect(warningCheck).toHaveTextContent('dev:Ввод 1: Отключено');

    const validCheck = screen.getByTestId('verification-history-item-0');
    expect(validCheck).toHaveTextContent('Замечаний нет');
    expect(validCheck).toHaveTextContent('Проверил: operator');
    expect(validCheck).toHaveTextContent(formatDateTime('2026-01-15T10:00:00Z'));

    const firstStatus = screen.getByTestId('status-history-item-0');
    expect(firstStatus).toHaveTextContent('Верификация пройдена');
    expect(firstStatus).toHaveTextContent('Автор: engineer');
    expect(firstStatus).toHaveTextContent(formatDateTime('2026-01-15T09:00:00Z'));
    expect(firstStatus).toHaveTextContent('Черновик');
    expect(firstStatus).toHaveTextContent('На верификации');

    const submitStatus = screen.getByTestId('status-history-item-1');
    expect(submitStatus).toHaveTextContent('Отправка на согласование');
    expect(submitStatus).toHaveTextContent('Автор: operator');
    expect(submitStatus).toHaveTextContent(formatDateTime('2026-01-15T10:00:00Z'));
    expect(submitStatus).toHaveTextContent('На согласование');
    expect(submitStatus).toHaveTextContent('На утверждении');
  });

  it('утверждает бланк с ЭП-заглушкой', async () => {
    renderApprovalPage();
    await screen.findByRole('heading', { name: 'Согласование бланка №10' });

    fireEvent.change(screen.getByLabelText('Комментарий утверждающего'), {
      target: { value: 'Согласовано после проверки' },
    });
    fireEvent.click(screen.getByRole('button', { name: 'Утвердить с ЭП' }));

    await waitFor(() => {
      expect(postMock).toHaveBeenCalledWith('/blanks/{id}/approve', {
        params: { path: { id: 10 } },
        body: {
          comment: 'Согласовано после проверки',
          signature: expect.stringContaining('заглушка'),
        },
      });
    });
    expect(await screen.findByTestId('approval-success')).toHaveTextContent(
      'Бланк утверждён с ЭП (заглушка)',
    );
    expect(screen.getByText('Действия согласования недоступны')).toBeInTheDocument();
    expect(screen.getAllByText('Утверждён').length).toBeGreaterThan(0);
  });

  it('требует комментарий для отклонения и отправляет причину', async () => {
    renderApprovalPage();
    await screen.findByRole('heading', { name: 'Согласование бланка №10' });

    const rejectButton = screen.getByRole('button', { name: 'Отклонить с комментарием' });
    expect(rejectButton).toBeDisabled();
    fireEvent.click(rejectButton);
    expect(postMock).not.toHaveBeenCalled();

    fireEvent.change(screen.getByLabelText('Причина отклонения'), {
      target: { value: 'Исправить порядок операций' },
    });
    expect(rejectButton).toBeEnabled();
    fireEvent.click(rejectButton);

    await waitFor(() => {
      expect(postMock).toHaveBeenCalledWith('/blanks/{id}/reject', {
        params: { path: { id: 10 } },
        body: { reason: 'Исправить порядок операций' },
      });
    });
    expect(await screen.findByTestId('approval-success')).toHaveTextContent(
      'Бланк отклонён, комментарий передан автору',
    );
    expect(screen.getAllByText('Требует доработки').length).toBeGreaterThan(0);
  });

  it('блокирует действия согласования без роли утверждающего', async () => {
    useAuthStore.setState({ roles: ['OPERATOR'] });
    renderApprovalPage();
    await screen.findByRole('heading', { name: 'Согласование бланка №10' });

    expect(screen.getByText('Недостаточно прав для согласования')).toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Утвердить с ЭП' })).toBeDisabled();
    expect(screen.getByRole('button', { name: 'Отклонить с комментарием' })).toBeDisabled();
  });
});
