import { Card, Empty, Input, Select, Space, Tag, Typography } from 'antd';
import {
  CONTROL_PLACE_LABELS,
  CONTROL_PLACE_ORDER,
  OPERATION_SOURCE_LABELS,
  OPERATION_STATE_LABELS,
  OPERATION_STATE_ORDER,
  OPERATION_TYPE_LABELS,
  OPERATION_TYPE_ORDER,
  defaultStateForType,
  type ControlPlace,
  type EditorOperation,
  type OperationState,
  type OperationType,
} from './editorTypes';

interface OperationEditorPanelProps {
  operation: EditorOperation | null;
  readOnly: boolean;
  onChange: (patch: Partial<EditorOperation>) => void;
}

const TYPE_OPTIONS = OPERATION_TYPE_ORDER.map((type) => ({
  value: type,
  label: OPERATION_TYPE_LABELS[type],
}));

const STATE_OPTIONS = OPERATION_STATE_ORDER.map((state) => ({
  value: state,
  label: OPERATION_STATE_LABELS[state],
}));

const CONTROL_PLACE_OPTIONS = CONTROL_PLACE_ORDER.map((place) => ({
  value: place,
  label: CONTROL_PLACE_LABELS[place],
}));

export function OperationEditorPanel({ operation, readOnly, onChange }: OperationEditorPanelProps) {
  if (!operation) {
    return (
      <Card size="small" title="Свойства операции">
        <Empty description="Выберите операцию в дереве" />
      </Card>
    );
  }

  const needsGrounding = operation.type === 'GROUND' || operation.type === 'UNGROUND';

  return (
    <Card
      size="small"
      title="Свойства операции"
      extra={
        <Tag color={operation.source === 'AI' ? 'purple' : 'blue'}>
          {OPERATION_SOURCE_LABELS[operation.source]}
        </Tag>
      }
    >
      <Space direction="vertical" size="small" style={{ width: '100%' }}>
        <Typography.Text type="secondary">
          Источник правки: {OPERATION_SOURCE_LABELS[operation.source]}. При правке ИИ-операции метка
          меняется на «человек».
        </Typography.Text>

        <div>
          <Typography.Text>Группа</Typography.Text>
          <Input
            aria-label="Группа операции"
            value={operation.groupName}
            disabled={readOnly}
            onChange={(event) => onChange({ groupName: event.target.value })}
          />
        </div>

        <div>
          <Typography.Text>Тип операции</Typography.Text>
          <Select<OperationType>
            aria-label="Тип операции"
            style={{ width: '100%' }}
            value={operation.type}
            disabled={readOnly}
            options={TYPE_OPTIONS}
            onChange={(value) => onChange({ type: value, state: defaultStateForType(value) })}
          />
        </div>

        <div>
          <Typography.Text>Аппарат</Typography.Text>
          <Input
            aria-label="Аппарат"
            value={operation.targetDeviceId}
            disabled={readOnly}
            onChange={(event) => onChange({ targetDeviceId: event.target.value })}
          />
        </div>

        {needsGrounding && (
          <div>
            <Typography.Text>Заземление</Typography.Text>
            <Input
              aria-label="Заземление"
              value={operation.groundingId ?? ''}
              disabled={readOnly}
              onChange={(event) => onChange({ groundingId: event.target.value || null })}
            />
          </div>
        )}

        <div>
          <Typography.Text>Состояние</Typography.Text>
          <Select<OperationState>
            aria-label="Состояние"
            style={{ width: '100%' }}
            value={operation.state}
            disabled={readOnly}
            options={STATE_OPTIONS}
            onChange={(value) => onChange({ state: value })}
          />
        </div>

        <div>
          <Typography.Text>Место управления</Typography.Text>
          <Select<ControlPlace>
            aria-label="Место управления"
            style={{ width: '100%' }}
            value={operation.controlPlace ?? undefined}
            disabled={readOnly}
            allowClear
            options={CONTROL_PLACE_OPTIONS}
            onChange={(value) => onChange({ controlPlace: value ?? null })}
          />
        </div>

        <div>
          <Typography.Text>Примечание</Typography.Text>
          <Input.TextArea
            aria-label="Примечание"
            rows={3}
            value={operation.note}
            disabled={readOnly}
            onChange={(event) => onChange({ note: event.target.value })}
          />
        </div>
      </Space>
    </Card>
  );
}
