import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import type { BlankListItemDto, NotificationDto, TaskDto } from '../api/client';
import { DashboardPage } from './DashboardPage';

const { getMock } = vi.hoisted(() => ({ getMock: vi.fn() }));

vi.mock('../api/client', () => ({
  api: {
    GET: (...args: unknown[]) => getMock(...args),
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

interface GetOptions {
  params?: {
    query?: Record<string, unknown>;
  };
}

interface ApiResponse {
  data?: unknown;
  error?: unknown;
}

const SUBSTATIONS = [
  { id: 1, name: 'ПС Северная', voltageKv: 110 },
  { id: 2, name: 'ПС Южная', voltageKv: 220 },
];

const BLANKS: BlankListItemDto[] = [
  {
    id: 10,
    taskId: 100,
    substationId: 1,
    substationName: 'ПС Северная',
    title: 'Вывод линии 110 кВ',
    status: 'DRAFT',
    requiresManualEdit: true,
    createdBy: 'ivanov',
    createdAt: '2026-01-15T08:00:00Z',
    updatedAt: '2026-01-15T09:00:00Z',
  },
  {
    id: 11,
    taskId: 101,
    substationId: 2,
    substationName: 'ПС Южная',
    title: 'План ремонта шин 220 кВ',
    status: 'ON_APPROVAL',
    requiresManualEdit: false,
    createdBy: 'petrov',
    createdAt: '2026-01-16T08:00:00Z',
    updatedAt: '2026-01-16T09:00:00Z',
  },
];

const TASKS: TaskDto[] = [
  {
    id: 100,
    substationId: 1,
    text: 'Вывести линию 110 кВ в ремонт',
    blankId: 10,
    createdBy: 'ivanov',
    createdAt: '2026-01-15T07:30:00Z',
  },
  {
    id: 101,
    substationId: 2,
    text: 'Заявка на ремонт сборных шин 220 кВ',
    blankId: null,
    createdBy: 'petrov',
    createdAt: '2026-01-16T07:30:00Z',
  },
];

const NOTIFICATIONS: NotificationDto[] = [
  {
    id: 'approval:11',
    type: 'APPROVAL_REQUIRED',
    title: 'Бланк ждёт утверждения',
    message: 'Бланк №11 ждёт вашего утверждения',
    blankId: 11,
    taskId: 101,
    createdAt: '2026-01-16T09:00:00Z',
  },
  {
    id: 'draft:10',
    type: 'DRAFT_READY',
    title: 'Черновик OpDraft готов',
    message: 'Черновик бланка №10 готов к редактированию',
    blankId: 10,
    taskId: 100,
    createdAt: '2026-01-15T08:00:00Z',
  },
];

function filterBlanksByQuery(query: Record<string, unknown>): BlankListItemDto[] {
  return BLANKS.filter((blank) => {
    if (query.mine === true && blank.createdBy !== 'ivanov') {
      return false;
    }
    if (query.substationId !== undefined && blank.substationId !== query.substationId) {
      return false;
    }
    if (query.status !== undefined && blank.status !== query.status) {
      return false;
    }
    const createdDate = blank.createdAt.slice(0, 10);
    if (typeof query.dateFrom === 'string' && createdDate < query.dateFrom) {
      return false;
    }
    if (typeof query.dateTo === 'string' && createdDate > query.dateTo) {
      return false;
    }
    return true;
  });
}

function filterTasksByQuery(query: Record<string, unknown>): TaskDto[] {
  return TASKS.filter((task) => {
    if (query.mine === true && task.createdBy !== 'ivanov') {
      return false;
    }
    if (query.substationId !== undefined && task.substationId !== query.substationId) {
      return false;
    }
    return true;
  });
}

function defaultResponse(path: string, options?: GetOptions): Promise<ApiResponse> {
  const query = options?.params?.query ?? {};
  switch (path) {
    case '/config':
      return Promise.resolve({
        data: { aiAvailable: true, manualMode: false, scadaAvailable: false },
      });
    case '/substations':
      return Promise.resolve({
        data: { content: SUBSTATIONS, totalElements: SUBSTATIONS.length },
      });
    case '/blanks':
      return Promise.resolve({ data: filterBlanksByQuery(query) });
    case '/tasks':
      return Promise.resolve({ data: filterTasksByQuery(query) });
    case '/notifications':
      return Promise.resolve({ data: NOTIFICATIONS });
    default:
      return Promise.resolve({ data: undefined });
  }
}

function installApi(
  custom?: (path: string, options?: GetOptions) => Promise<ApiResponse> | undefined,
) {
  getMock.mockImplementation((path: string, options?: GetOptions) => {
    const customResponse = custom?.(path, options);
    if (customResponse) {
      return customResponse;
    }
    return defaultResponse(path, options);
  });
}

function renderDashboard() {
  const queryClient = new QueryClient({
    defaultOptions: {
      queries: { retry: false },
      mutations: { retry: false },
    },
  });
  return render(
    <MemoryRouter>
      <QueryClientProvider client={queryClient}>
        <DashboardPage />
      </QueryClientProvider>
    </MemoryRouter>,
  );
}

function lastBlanksQuery(): Record<string, unknown> | undefined {
  const blankCalls = getMock.mock.calls.filter(([path]) => path === '/blanks');
  const lastCall = blankCalls[blankCalls.length - 1];
  const options = lastCall?.[1] as GetOptions | undefined;
  return options?.params?.query;
}

describe('DashboardPage', () => {
  beforeEach(() => {
    getMock.mockReset();
  });

  it('показывает состояние загрузки списка бланков, задач и уведомлений', () => {
    installApi(() => new Promise<ApiResponse>(() => {}));
    renderDashboard();

    expect(screen.getByText('Загрузка списка бланков…')).toBeInTheDocument();
    expect(screen.getByText('Загрузка задач…')).toBeInTheDocument();
    expect(screen.getByText('Загрузка уведомлений…')).toBeInTheDocument();
  });

  it('загружает список бланков, карточки задач с индикатором черновика и уведомления', async () => {
    installApi();
    renderDashboard();

    expect(await screen.findByText('Вывод линии 110 кВ')).toBeInTheDocument();
    expect(screen.getByText('План ремонта шин 220 кВ')).toBeInTheDocument();
    expect(screen.getByText('Черновик')).toBeInTheDocument();
    expect(screen.getByText('На утверждении')).toBeInTheDocument();
    expect(screen.getByText('Ручной режим')).toBeInTheDocument();

    expect(screen.getByText('Вывести линию 110 кВ в ремонт')).toBeInTheDocument();
    expect(screen.getByText('Заявка на ремонт сборных шин 220 кВ')).toBeInTheDocument();
    expect(screen.getByText('Черновик готов')).toBeInTheDocument();
    expect(screen.getByText('Черновик не создан')).toBeInTheDocument();

    expect(screen.getByText('Бланк ждёт утверждения')).toBeInTheDocument();
    expect(screen.getByText('Бланк №11 ждёт вашего утверждения')).toBeInTheDocument();
    expect(screen.getByText('Черновик OpDraft готов')).toBeInTheDocument();
    expect(screen.getByText('Черновик бланка №10 готов к редактированию')).toBeInTheDocument();

    expect(getMock).toHaveBeenCalledWith('/blanks', { params: { query: {} } });
    expect(getMock).toHaveBeenCalledWith('/tasks', { params: { query: {} } });
    expect(getMock).toHaveBeenCalledWith('/notifications');
    expect(getMock).toHaveBeenCalledWith('/substations', {
      params: { query: { page: 0, size: 100 } },
    });
  });

  it('передаёт фильтры «мои», статус, ПС и дату в запрос списка бланков', async () => {
    installApi();
    renderDashboard();

    expect(await screen.findByText('Вывод линии 110 кВ')).toBeInTheDocument();
    expect(screen.getByText('План ремонта шин 220 кВ')).toBeInTheDocument();

    fireEvent.click(screen.getByRole('checkbox', { name: 'Мои' }));
    await waitFor(() => {
      expect(lastBlanksQuery()).toEqual({ mine: true });
      expect(screen.queryByText('План ремонта шин 220 кВ')).not.toBeInTheDocument();
    });

    fireEvent.click(screen.getByRole('button', { name: 'Сбросить фильтры' }));
    expect(await screen.findByText('План ремонта шин 220 кВ')).toBeInTheDocument();
    expect(await screen.findByText('Заявка на ремонт сборных шин 220 кВ')).toBeInTheDocument();

    fireEvent.mouseDown(screen.getByRole('combobox', { name: 'Статус' }));
    fireEvent.click(await screen.findByTitle('На утверждении'));
    await waitFor(() => {
      expect(lastBlanksQuery()).toEqual({ status: 'ON_APPROVAL' });
      expect(screen.queryByText('Вывод линии 110 кВ')).not.toBeInTheDocument();
    });

    fireEvent.mouseDown(screen.getByRole('combobox', { name: 'Моя ПС' }));
    fireEvent.click(await screen.findByTitle('ПС Северная'));
    await waitFor(() => {
      expect(lastBlanksQuery()).toEqual({ substationId: 1, status: 'ON_APPROVAL' });
    });
    expect(await screen.findByText('По выбранным фильтрам бланков нет')).toBeInTheDocument();

    fireEvent.change(screen.getByLabelText('Дата с'), { target: { value: '2026-01-01' } });
    fireEvent.change(screen.getByLabelText('Дата по'), { target: { value: '2026-01-31' } });
    await waitFor(() => {
      expect(lastBlanksQuery()).toEqual({
        substationId: 1,
        status: 'ON_APPROVAL',
        dateFrom: '2026-01-01',
        dateTo: '2026-01-31',
      });
    });
  });

  it('показывает пустые состояния, если бланков, задач и уведомлений нет', async () => {
    installApi((path) => {
      if (path === '/blanks' || path === '/tasks' || path === '/notifications') {
        return Promise.resolve({ data: [] });
      }
      return undefined;
    });
    renderDashboard();

    expect(await screen.findByText('Бланков пока нет')).toBeInTheDocument();
    expect(await screen.findByText('Задач пока нет')).toBeInTheDocument();
    expect(await screen.findByText('Уведомлений пока нет')).toBeInTheDocument();
  });

  it('показывает ошибки загрузки бланков и уведомлений', async () => {
    installApi((path) => {
      if (path === '/blanks') {
        return Promise.resolve({
          error: {
            title: 'Internal Server Error',
            status: 500,
            detail: 'Сервис бланков недоступен',
          },
        });
      }
      if (path === '/notifications') {
        return Promise.resolve({
          error: {
            title: 'Internal Server Error',
            status: 500,
            detail: 'Сервис уведомлений недоступен',
          },
        });
      }
      return undefined;
    });
    renderDashboard();

    expect(await screen.findByText('Не удалось загрузить список бланков')).toBeInTheDocument();
    expect(screen.getByText('Сервис бланков недоступен')).toBeInTheDocument();
    expect(await screen.findByText('Не удалось загрузить уведомления')).toBeInTheDocument();
    expect(screen.getByText('Сервис уведомлений недоступен')).toBeInTheDocument();
  });
});
