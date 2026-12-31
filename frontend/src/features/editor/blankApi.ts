import { api } from '../../api/client';
import {
  toRequestOperation,
  type BlankDto,
  type EditorOperation,
  type VerificationReport,
} from './editorTypes';

export async function getBlankById(id: number): Promise<BlankDto> {
  const { data, error } = await api.GET('/blanks/{id}', {
    params: { path: { id } },
  });
  if (error) {
    throw error;
  }
  if (!data) {
    throw new Error('Сервер вернул пустой ответ бланка');
  }
  return data;
}

export async function saveBlankOperations(
  id: number,
  version: number,
  operations: EditorOperation[],
): Promise<BlankDto> {
  const { data, error } = await api.PUT('/blanks/{id}/operations', {
    params: { path: { id } },
    body: {
      version,
      operations: operations.map(toRequestOperation),
    },
  });
  if (error) {
    throw error;
  }
  if (!data) {
    throw new Error('Сервер вернул пустой ответ при сохранении бланка');
  }
  return data;
}

export async function verifyBlank(id: number): Promise<VerificationReport> {
  const { data, error } = await api.POST('/blanks/{id}/verify', {
    params: { path: { id } },
  });
  if (error) {
    throw error;
  }
  if (!data) {
    throw new Error('Сервер вернул пустой отчёт верификатора');
  }
  return data;
}

export async function submitBlank(id: number, comment: string): Promise<BlankDto> {
  const trimmed = comment.trim();
  const { data, error } = await api.POST('/blanks/{id}/submit', {
    params: { path: { id } },
    body: {
      comment: trimmed || null,
    },
  });
  if (error) {
    throw error;
  }
  if (!data) {
    throw new Error('Сервер вернул пустой ответ при отправке бланка');
  }
  return data;
}
