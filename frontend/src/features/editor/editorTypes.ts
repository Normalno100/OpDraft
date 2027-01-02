import type { components } from '../../api/opdraft-api';

export type BlankDto = components['schemas']['BlankDto'];
export type BlankOperationDto = components['schemas']['BlankOperationDto'];
export type BlankOperationRequest = components['schemas']['BlankOperationRequest'];
export type OperationType = BlankOperationDto['type'];
export type OperationSource = BlankOperationDto['source'];
export type ControlPlace = NonNullable<BlankOperationDto['controlPlace']>;
export type OperationState = NonNullable<BlankOperationDto['state']>;
export type VerificationReport = components['schemas']['VerificationReportDto'];
export type VerificationIssue = components['schemas']['VerificationIssueDto'];
export type DeviceStateChange = components['schemas']['DeviceStateChangeDto'];
export type IssueSeverity = VerificationIssue['severity'];
export type GuardrailResult = components['schemas']['GuardrailResultDto'];
export type GuardrailIssue = components['schemas']['GuardrailIssueDto'];
export type GuardrailAmbiguousEntity = components['schemas']['GuardrailAmbiguousEntityDto'];

export interface EditorOperation {
  id: string;
  type: OperationType;
  targetDeviceId: string;
  groundingId: string | null;
  controlPlace: ControlPlace | null;
  groupName: string;
  state: OperationState;
  source: OperationSource;
  note: string;
}

export interface OperationGroup {
  key: string;
  groupName: string;
  items: Array<{
    operation: EditorOperation;
    number: number;
  }>;
}

export const DEFAULT_OPERATION_GROUP = 'Основные операции';

export const OPERATION_TYPE_ORDER: OperationType[] = [
  'DISCONNECT',
  'CONNECT',
  'GROUND',
  'UNGROUND',
  'CHECK_ABSENT_VOLTAGE',
  'CHECK_LOCKOUT',
  'HANG_SIGN',
  'NOTIFY_DISPATCHER',
  'CHECK_POSITION',
];

export const OPERATION_TYPE_LABELS: Record<OperationType, string> = {
  DISCONNECT: 'Отключить',
  CONNECT: 'Включить',
  GROUND: 'Заземлить',
  UNGROUND: 'Снять заземление',
  CHECK_ABSENT_VOLTAGE: 'Проверить отсутствие напряжения',
  CHECK_LOCKOUT: 'Проверить блокировку',
  HANG_SIGN: 'Вывесить плакат',
  NOTIFY_DISPATCHER: 'Уведомить диспетчера',
  CHECK_POSITION: 'Проверить положение',
};

export const OPERATION_STATE_ORDER: OperationState[] = ['OPEN', 'CLOSED', 'UNKNOWN'];

export const OPERATION_STATE_LABELS: Record<OperationState, string> = {
  OPEN: 'Отключено',
  CLOSED: 'Включено',
  UNKNOWN: 'Не определено',
};

export const CONTROL_PLACE_ORDER: ControlPlace[] = ['LOCAL', 'REMOTE'];

export const CONTROL_PLACE_LABELS: Record<ControlPlace, string> = {
  LOCAL: 'Местное',
  REMOTE: 'Дистанционное',
};

export const OPERATION_SOURCE_LABELS: Record<OperationSource, string> = {
  AI: 'ИИ',
  HUMAN: 'человек',
};

export function defaultStateForType(type: OperationType): OperationState {
  switch (type) {
    case 'DISCONNECT':
      return 'OPEN';
    case 'CONNECT':
      return 'CLOSED';
    default:
      return 'UNKNOWN';
  }
}

export function toEditorOperation(dto: BlankOperationDto): EditorOperation {
  return {
    id: dto.id,
    type: dto.type,
    targetDeviceId: dto.targetDeviceId,
    groundingId: dto.groundingId ?? null,
    controlPlace: dto.controlPlace ?? null,
    groupName: dto.groupName?.trim() || DEFAULT_OPERATION_GROUP,
    state: dto.state ?? defaultStateForType(dto.type),
    source: dto.source,
    note: dto.note ?? '',
  };
}

export function toRequestOperation(operation: EditorOperation): BlankOperationRequest {
  return {
    id: operation.id,
    type: operation.type,
    targetDeviceId: operation.targetDeviceId.trim(),
    groundingId: operation.groundingId?.trim() || null,
    controlPlace: operation.controlPlace,
    groupName: operation.groupName.trim() || DEFAULT_OPERATION_GROUP,
    state: operation.state,
    source: operation.source,
    note: operation.note.trim() ? operation.note : null,
  };
}

export function serializeOperations(operations: EditorOperation[]): string {
  return JSON.stringify(operations.map(toRequestOperation));
}

export function groupOperations(operations: EditorOperation[]): OperationGroup[] {
  const groups: OperationGroup[] = [];
  operations.forEach((operation, index) => {
    const groupName = operation.groupName.trim() || DEFAULT_OPERATION_GROUP;
    const last = groups[groups.length - 1];
    if (!last || last.groupName !== groupName) {
      groups.push({
        key: `${index}-${groupName}`,
        groupName,
        items: [{ operation, number: index + 1 }],
      });
    } else {
      last.items.push({ operation, number: index + 1 });
    }
  });
  return groups;
}

let nextOperationId = 1;

export function createEditorOperation(
  existingIds: Set<string>,
  groupName?: string,
): EditorOperation {
  let id = `op-${nextOperationId++}`;
  while (existingIds.has(id)) {
    id = `op-${nextOperationId++}`;
  }
  return {
    id,
    type: 'DISCONNECT',
    targetDeviceId: 'dev:новый-аппарат',
    groundingId: null,
    controlPlace: 'REMOTE',
    groupName: groupName?.trim() || DEFAULT_OPERATION_GROUP,
    state: defaultStateForType('DISCONNECT'),
    source: 'HUMAN',
    note: '',
  };
}

export function isEditableStatus(status: BlankDto['status']): boolean {
  return status === 'DRAFT' || status === 'NEEDS_CORRECTION' || status === 'UNDER_VERIFICATION';
}

export const ISSUE_SEVERITY_LABELS: Record<IssueSeverity, string> = {
  ERROR: 'Ошибка',
  WARNING: 'Предупреждение',
};

export const GUARDRAIL_ISSUE_TYPE_LABELS: Record<GuardrailIssue['type'], string> = {
  SCHEMA_VIOLATION: 'Нарушение JSON-схемы',
  DUPLICATE_OPERATION_ID: 'Повтор идентификатора операции',
  UNKNOWN_DEVICE: 'Неизвестный аппарат',
  AMBIGUOUS_DEVICE: 'Неоднозначный аппарат',
  UNKNOWN_GROUNDING: 'Неизвестное заземление',
  AMBIGUOUS_GROUNDING: 'Неоднозначное заземление',
  MISSING_GROUNDING: 'Не указано заземление',
  CONTROL_PLACE_NOT_ALLOWED_FOR_DEVICE: 'Место управления недопустимо для аппарата',
  CONTROL_PLACE_NOT_ALLOWED_FOR_ROLE: 'Место управления недопустимо для роли',
  MISSING_REQUIRED_OPERATION: 'Пропущена обязательная операция',
  LOW_CONFIDENCE: 'Низкая уверенность ИИ',
  AMBIGUOUS_ENTITIES: 'Неоднозначные сущности',
};

export function groupIssuesByOperation(
  issues: VerificationIssue[],
): Map<string, VerificationIssue[]> {
  const grouped = new Map<string, VerificationIssue[]>();
  issues.forEach((issue) => {
    const existing = grouped.get(issue.operationId);
    if (existing) {
      existing.push(issue);
    } else {
      grouped.set(issue.operationId, [issue]);
    }
  });
  grouped.forEach((operationIssues) => {
    operationIssues.sort((a, b) => {
      if (a.severity === b.severity) {
        return 0;
      }
      return a.severity === 'ERROR' ? -1 : 1;
    });
  });
  return grouped;
}

export function worstSeverity(issues: VerificationIssue[]): IssueSeverity | null {
  if (issues.some((issue) => issue.severity === 'ERROR')) {
    return 'ERROR';
  }
  if (issues.some((issue) => issue.severity === 'WARNING')) {
    return 'WARNING';
  }
  return null;
}
