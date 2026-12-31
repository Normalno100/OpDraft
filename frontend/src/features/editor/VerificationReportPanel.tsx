import { ReloadOutlined } from '@ant-design/icons';
import { Alert, Button, Card, Empty, Space, Tag, Typography } from 'antd';
import { problemMessage } from '../../api/client';
import {
  ISSUE_SEVERITY_LABELS,
  OPERATION_STATE_LABELS,
  type VerificationIssue,
  type VerificationReport,
} from './editorTypes';

interface VerificationReportPanelProps {
  report: VerificationReport | null;
  isVerifying: boolean;
  verifyError: unknown;
  canVerify: boolean;
  onVerify: () => void;
  onSelectIssue: (issue: VerificationIssue) => void;
}

export function VerificationReportPanel({
  report,
  isVerifying,
  verifyError,
  canVerify,
  onVerify,
  onSelectIssue,
}: VerificationReportPanelProps) {
  const issues = report?.issues ?? [];
  const errorCount = issues.filter((issue) => issue.severity === 'ERROR').length;
  const warningCount = issues.filter((issue) => issue.severity === 'WARNING').length;
  const predictedState = report?.predictedState ?? [];

  let verdict = 'Вердикт: замечаний нет';
  let verdictColor = 'success';
  if (errorCount > 0) {
    verdict = `Вердикт: ошибки (${errorCount})`;
    verdictColor = 'error';
  } else if (warningCount > 0) {
    verdict = `Вердикт: предупреждения (${warningCount})`;
    verdictColor = 'warning';
  }

  return (
    <Card
      size="small"
      title="Отчёт верификатора"
      extra={
        <Button
          size="small"
          icon={<ReloadOutlined />}
          loading={isVerifying}
          disabled={!canVerify || isVerifying}
          onClick={onVerify}
        >
          Перепроверить
        </Button>
      }
    >
      <Space direction="vertical" size="middle" style={{ width: '100%' }}>
        {verifyError !== null && (
          <Alert
            type="error"
            showIcon
            message="Не удалось выполнить проверку"
            description={problemMessage(
              verifyError,
              'Проверьте соединение с сервером и повторите попытку.',
            )}
          />
        )}

        {!report ? (
          <Empty description="Отчёт ещё не сформирован. Нажмите «Перепроверить»." />
        ) : (
          <>
            <Tag color={verdictColor} data-testid="verification-verdict">
              {verdict}
            </Tag>

            <div>
              <Typography.Text strong>Замечания</Typography.Text>
              {issues.length === 0 ? (
                <Typography.Paragraph type="secondary" style={{ margin: '4px 0 0' }}>
                  Замечаний нет.
                </Typography.Paragraph>
              ) : (
                <ul
                  aria-label="Список замечаний верификатора"
                  style={{ listStyle: 'none', padding: 0, margin: '6px 0 0' }}
                >
                  {issues.map((issue, index) => (
                    <li key={`${issue.operationId}-${issue.ruleId}-${index}`}>
                      <button
                        type="button"
                        data-testid={`verification-issue-${index}`}
                        onClick={() => onSelectIssue(issue)}
                        style={{
                          display: 'block',
                          width: '100%',
                          textAlign: 'left',
                          cursor: 'pointer',
                          padding: '8px 10px',
                          marginBottom: 6,
                          border:
                            issue.severity === 'ERROR' ? '1px solid #ffa39e' : '1px solid #ffe58f',
                          background: issue.severity === 'ERROR' ? '#fff1f0' : '#fffbe6',
                          borderRadius: 6,
                        }}
                      >
                        <Space wrap size="small">
                          <Tag color={issue.severity === 'ERROR' ? 'error' : 'warning'}>
                            {ISSUE_SEVERITY_LABELS[issue.severity]}
                          </Tag>
                          <Typography.Text>{issue.message}</Typography.Text>
                          <Typography.Text type="secondary">
                            Операция: {issue.operationId}
                          </Typography.Text>
                        </Space>
                      </button>
                    </li>
                  ))}
                </ul>
              )}
            </div>

            <div>
              <Typography.Text strong>Предсказанное конечное состояние сети</Typography.Text>
              {predictedState.length === 0 ? (
                <Typography.Paragraph type="secondary" style={{ margin: '4px 0 0' }}>
                  Изменённых аппаратов нет.
                </Typography.Paragraph>
              ) : (
                <ul
                  aria-label="Предсказанное конечное состояние сети"
                  style={{ listStyle: 'none', padding: 0, margin: '6px 0 0' }}
                >
                  {predictedState.map((change) => (
                    <li
                      key={change.deviceId}
                      data-testid={`predicted-state-${change.deviceId}`}
                      style={{ marginBottom: 4 }}
                    >
                      <Space size="small">
                        <Typography.Text>{change.deviceId}</Typography.Text>
                        <Tag>{OPERATION_STATE_LABELS[change.state]}</Tag>
                      </Space>
                    </li>
                  ))}
                </ul>
              )}
            </div>
          </>
        )}
      </Space>
    </Card>
  );
}
