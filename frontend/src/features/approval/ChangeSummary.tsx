import { Alert, Card, Empty, List, Space, Statistic, Tag, Typography } from 'antd';
import {
  OPERATION_SOURCE_LABELS,
  OPERATION_TYPE_LABELS,
  toEditorOperation,
  type BlankDto,
} from '../editor/editorTypes';

interface ChangeSummaryProps {
  blank: BlankDto;
}

export function ChangeSummary({ blank }: ChangeSummaryProps) {
  const operations = blank.operations.map(toEditorOperation);
  const aiOperations = operations.filter((operation) => operation.source === 'AI');
  const humanOperations = operations.filter((operation) => operation.source === 'HUMAN');
  const hasAiDraft = aiOperations.length > 0;

  return (
    <Card size="small" title="Сводка изменений от черновика" data-testid="change-summary">
      <Space direction="vertical" size="middle" style={{ width: '100%' }}>
        <Space wrap size="large">
          <Statistic title="Всего операций" value={operations.length} />
          <Statistic title="Из черновика ИИ без изменений" value={aiOperations.length} />
          <Statistic title="Изменено / добавлено человеком" value={humanOperations.length} />
        </Space>

        {hasAiDraft ? (
          <Typography.Text type="secondary">
            Операции с меткой «{OPERATION_SOURCE_LABELS.HUMAN}» изменены или добавлены пользователем
            относительно черновика ИИ.
          </Typography.Text>
        ) : (
          <Alert
            type="info"
            showIcon
            message="Черновик создан вручную"
            description="В бланке нет операций из ИИ-черновика: все операции внесены человеком."
          />
        )}

        {humanOperations.length === 0 ? (
          <Empty
            image={Empty.PRESENTED_IMAGE_SIMPLE}
            description="Изменений относительно черновика ИИ нет"
          />
        ) : (
          <List
            size="small"
            header={<Typography.Text strong>Изменения человека</Typography.Text>}
            dataSource={humanOperations}
            rowKey="id"
            renderItem={(operation) => {
              const number = operations.findIndex((item) => item.id === operation.id) + 1;
              return (
                <List.Item key={operation.id} data-testid={`change-summary-op-${operation.id}`}>
                  <Space wrap size="small">
                    <Typography.Text strong>{number}.</Typography.Text>
                    <Typography.Text>{OPERATION_TYPE_LABELS[operation.type]}</Typography.Text>
                    <Typography.Text>{operation.targetDeviceId}</Typography.Text>
                    <Tag color="blue">{OPERATION_SOURCE_LABELS[operation.source]}</Tag>
                    {operation.note && (
                      <Typography.Text type="secondary">
                        Примечание: {operation.note}
                      </Typography.Text>
                    )}
                  </Space>
                </List.Item>
              );
            }}
          />
        )}
      </Space>
    </Card>
  );
}
