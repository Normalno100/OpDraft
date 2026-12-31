import { api } from '../../api/client';
import type { BlankDto } from '../editor/editorTypes';
import type { ApproveBlankRequest, BlankHistoryDto, RejectBlankRequest } from './approvalTypes';

export async function getBlankHistory(id: number): Promise<BlankHistoryDto> {
  const { data, error } = await api.GET('/blanks/{id}/history', {
    params: { path: { id } },
  });
  if (error) {
    throw error;
  }
  if (!data) {
    throw new Error('Сервер вернул пустую историю бланка');
  }
  return data;
}

export async function approveBlank(id: number, request: ApproveBlankRequest): Promise<BlankDto> {
  const { data, error } = await api.POST('/blanks/{id}/approve', {
    params: { path: { id } },
    body: request,
  });
  if (error) {
    throw error;
  }
  if (!data) {
    throw new Error('Сервер вернул пустой ответ при утверждении бланка');
  }
  return data;
}

export async function rejectBlank(id: number, request: RejectBlankRequest): Promise<BlankDto> {
  const { data, error } = await api.POST('/blanks/{id}/reject', {
    params: { path: { id } },
    body: request,
  });
  if (error) {
    throw error;
  }
  if (!data) {
    throw new Error('Сервер вернул пустой ответ при отклонении бланка');
  }
  return data;
}
