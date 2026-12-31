import type { components } from '../../api/opdraft-api';

export type BlankHistoryDto = components['schemas']['BlankHistoryDto'];
export type BlankStatusHistoryDto = components['schemas']['BlankStatusHistoryDto'];
export type BlankVerificationHistoryDto = components['schemas']['BlankVerificationHistoryDto'];
export type ApproveBlankRequest = components['schemas']['ApproveBlankRequest'];
export type RejectBlankRequest = components['schemas']['RejectBlankRequest'];

export const TRANSITION_LABELS: Record<string, string> = {
  SAVE_OPERATIONS: 'Сохранение операций',
  VERIFY_PASSED: 'Верификация пройдена',
  VERIFY_FAILED: 'Верификация с замечаниями',
  SUBMIT: 'Отправка на согласование',
  SUBMIT_FAILED: 'Отправка заблокирована верификатором',
  APPROVE: 'Утверждение бланка',
  REJECT: 'Отклонение бланка',
  CANCEL: 'Отмена бланка',
  START_EXECUTION: 'Начало исполнения',
  COMPLETE: 'Завершение исполнения',
};

export function transitionLabel(transition: string): string {
  return TRANSITION_LABELS[transition] ?? transition;
}

export const STUB_SIGNATURE = 'STUB-ELECTRONIC-SIGNATURE: заглушка ЭП';

export interface ReportVerdict {
  label: string;
  color: string;
}

export function reportVerdict(report: {
  valid: boolean;
  issues: Array<{ severity: 'ERROR' | 'WARNING' }>;
}): ReportVerdict {
  const errors = report.issues.filter((issue) => issue.severity === 'ERROR').length;
  const warnings = report.issues.filter((issue) => issue.severity === 'WARNING').length;
  if (errors > 0) {
    return { label: `Ошибки (${errors})`, color: 'error' };
  }
  if (warnings > 0) {
    return { label: `Предупреждения (${warnings})`, color: 'warning' };
  }
  return { label: 'Замечаний нет', color: 'success' };
}
