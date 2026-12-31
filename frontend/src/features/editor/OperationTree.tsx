import { Empty, Space, Tag, Typography } from 'antd';
import {
  CONTROL_PLACE_LABELS,
  ISSUE_SEVERITY_LABELS,
  OPERATION_SOURCE_LABELS,
  OPERATION_STATE_LABELS,
  OPERATION_TYPE_LABELS,
  groupOperations,
  worstSeverity,
  type EditorOperation,
  type VerificationIssue,
} from './editorTypes';

interface OperationTreeProps {
  operations: EditorOperation[];
  selectedId: string | null;
  onSelect: (id: string) => void;
  issuesByOperation: Map<string, VerificationIssue[]>;
}

function operationAriaLabel(operation: EditorOperation, number: number): string {
  const state = OPERATION_STATE_LABELS[operation.state];
  const controlPlace = operation.controlPlace
    ? CONTROL_PLACE_LABELS[operation.controlPlace]
    : 'не указано';
  const source = OPERATION_SOURCE_LABELS[operation.source];
  return `${number}. ${OPERATION_TYPE_LABELS[operation.type]}, аппарат ${operation.targetDeviceId}, состояние ${state}, место управления ${controlPlace}, источник ${source}`;
}

export function OperationTree({
  operations,
  selectedId,
  onSelect,
  issuesByOperation,
}: OperationTreeProps) {
  if (operations.length === 0) {
    return <Empty description="Операций пока нет. Добавьте первую операцию (Insert)." />;
  }

  const groups = groupOperations(operations);

  return (
    <div role="tree" aria-label="Дерево операций" tabIndex={0} style={{ outline: 'none' }}>
      {groups.map((group) => (
        <div
          key={group.key}
          role="treeitem"
          aria-level={1}
          aria-expanded
          aria-selected={false}
          style={{ marginBottom: 12 }}
        >
          <div
            style={{
              padding: '6px 8px',
              background: '#fafafa',
              border: '1px solid #f0f0f0',
              borderRadius: 6,
              marginBottom: 4,
            }}
          >
            <Typography.Text strong>Группа: {group.groupName}</Typography.Text>
          </div>
          <div role="group">
            {group.items.map(({ operation, number }) => {
              const selected = operation.id === selectedId;
              const operationIssues = issuesByOperation.get(operation.id) ?? [];
              const severity = worstSeverity(operationIssues);
              const severityStyle =
                severity === 'ERROR'
                  ? {
                      border: '2px solid #ff4d4f',
                      background: selected ? '#ffd8d6' : '#fff1f0',
                    }
                  : severity === 'WARNING'
                    ? {
                        border: '2px solid #faad14',
                        background: selected ? '#fff1b8' : '#fffbe6',
                      }
                    : {
                        border: selected ? '1px solid #1677ff' : '1px solid #f0f0f0',
                        background: selected ? '#e6f4ff' : '#fff',
                      };
              return (
                <div
                  key={operation.id}
                  role="treeitem"
                  aria-level={2}
                  aria-selected={selected}
                  aria-label={operationAriaLabel(operation, number)}
                  data-testid={`operation-row-${operation.id}`}
                  data-severity={severity ?? undefined}
                  tabIndex={selected ? 0 : -1}
                  onClick={() => onSelect(operation.id)}
                  onFocus={() => onSelect(operation.id)}
                  style={{
                    cursor: 'pointer',
                    padding: '8px 10px',
                    marginBottom: 4,
                    borderRadius: 6,
                    ...severityStyle,
                    boxShadow: selected && severity ? '0 0 0 1px #1677ff' : undefined,
                  }}
                >
                  <Space wrap size="small">
                    <Typography.Text strong>{number}.</Typography.Text>
                    <Typography.Text>{OPERATION_TYPE_LABELS[operation.type]}</Typography.Text>
                    <Typography.Text>{operation.targetDeviceId}</Typography.Text>
                    <Tag>{OPERATION_STATE_LABELS[operation.state]}</Tag>
                    <Tag>
                      {operation.controlPlace
                        ? CONTROL_PLACE_LABELS[operation.controlPlace]
                        : 'Место не указано'}
                    </Tag>
                    <Tag color={operation.source === 'AI' ? 'purple' : 'blue'}>
                      {OPERATION_SOURCE_LABELS[operation.source]}
                    </Tag>
                    {severity && (
                      <Tag
                        color={severity === 'ERROR' ? 'error' : 'warning'}
                        data-testid={`operation-severity-${operation.id}`}
                      >
                        {ISSUE_SEVERITY_LABELS[severity]}
                        {operationIssues.length > 1 ? ` (${operationIssues.length})` : ''}
                      </Tag>
                    )}
                    {operation.note && (
                      <Typography.Text type="secondary">
                        Примечание: {operation.note}
                      </Typography.Text>
                    )}
                  </Space>
                </div>
              );
            })}
          </div>
        </div>
      ))}
    </div>
  );
}
