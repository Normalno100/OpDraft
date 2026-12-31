import { Alert, Button, Card, Empty, List, Space, Tag, Typography } from 'antd';
import { problemMessage } from '../../api/client';
import { formatDateTime } from '../dashboard/dashboardConstants';
import { ISSUE_SEVERITY_LABELS, OPERATION_STATE_LABELS } from '../editor/editorTypes';
import { reportVerdict, type BlankVerificationHistoryDto } from './approvalTypes';

interface VerificationHistoryPanelProps {
  items: BlankVerificationHistoryDto[];
  isPending: boolean;
  isError: boolean;
  error: unknown;
  onRetry: () => void;
}

export function VerificationHistoryPanel({
  items,
  isPending,
  isError,
  error,
  onRetry,
}: VerificationHistoryPanelProps) {
  if (isPending) {
    return (
      <Card size="small" title="История проверок верификатора">
        <div role="status">
          <Typography.Text type="secondary">Загрузка истории проверок…</Typography.Text>
        </div>
      </Card>
    );
  }

  if (isError) {
    return (
      <Card size="small" title="История проверок верификатора">
        <Alert
          type="error"
          showIcon
          message="Не удалось загрузить историю проверок"
          description={problemMessage(
            error,
            'Проверьте соединение с сервером и попробуйте ещё раз.',
          )}
          action={
            <Button size="small" onClick={onRetry}>
              Повторить
            </Button>
          }
        />
      </Card>
    );
  }

  const ordered = [...items].reverse();

  return (
    <Card size="small" title="История проверок верификатора">
      {ordered.length === 0 ? (
        <Empty description="Проверок верификатора пока не было" />
      ) : (
        <List
          dataSource={ordered}
          rowKey={(item) => item.id}
          renderItem={(item, index) => {
            const verdict = reportVerdict(item.report);
            return (
              <List.Item
                key={item.id}
                data-testid={`verification-history-item-${index}`}
                style={{ display: 'block' }}
              >
                <Space direction="vertical" size="small" style={{ width: '100%' }}>
                  <Space wrap size="small">
                    <Tag color={verdict.color}>{verdict.label}</Tag>
                    <Typography.Text type="secondary">
                      {formatDateTime(item.verifiedAt)}
                    </Typography.Text>
                    <Typography.Text>Проверил: {item.verifiedBy}</Typography.Text>
                  </Space>

                  {item.report.issues.length > 0 ? (
                    <ul
                      aria-label="Замечания проверки"
                      style={{ listStyle: 'none', padding: 0, margin: 0 }}
                    >
                      {item.report.issues.map((issue, issueIndex) => (
                        <li
                          key={`${issue.operationId}-${issue.ruleId}-${issueIndex}`}
                          data-testid={`verification-history-issue-${index}-${issueIndex}`}
                          style={{
                            padding: '6px 8px',
                            marginBottom: 4,
                            borderRadius: 6,
                            border:
                              issue.severity === 'ERROR'
                                ? '1px solid #ffa39e'
                                : '1px solid #ffe58f',
                            background: issue.severity === 'ERROR' ? '#fff1f0' : '#fffbe6',
                          }}
                        >
                          <Space wrap size="small">
                            <Tag color={issue.severity === 'ERROR' ? 'error' : 'warning'}>
                              {ISSUE_SEVERITY_LABELS[issue.severity]}
                            </Tag>
                            <Typography.Text>{issue.message}</Typography.Text>
                          </Space>
                          <Typography.Paragraph style={{ margin: '4px 0 0' }}>
                            Код правила: {issue.ruleId}; норматив: {issue.normativeRef}; операция:{' '}
                            {issue.operationId}
                          </Typography.Paragraph>
                        </li>
                      ))}
                    </ul>
                  ) : (
                    <Typography.Text type="secondary">Замечаний нет.</Typography.Text>
                  )}

                  {item.report.predictedState && item.report.predictedState.length > 0 && (
                    <div>
                      <Typography.Text type="secondary">
                        Предсказанное конечное состояние сети:
                      </Typography.Text>
                      <Space wrap size="small" style={{ marginLeft: 8 }}>
                        {item.report.predictedState.map((change) => (
                          <Tag key={change.deviceId}>
                            {change.deviceId}: {OPERATION_STATE_LABELS[change.state]}
                          </Tag>
                        ))}
                      </Space>
                    </div>
                  )}
                </Space>
              </List.Item>
            );
          }}
        />
      )}
    </Card>
  );
}
