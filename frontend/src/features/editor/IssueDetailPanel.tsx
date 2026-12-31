import { Button, Card, Space, Tag, Typography } from 'antd';
import { ISSUE_SEVERITY_LABELS, type VerificationIssue } from './editorTypes';

interface IssueDetailPanelProps {
  issue: VerificationIssue | null;
  onClose: () => void;
}

export function IssueDetailPanel({ issue, onClose }: IssueDetailPanelProps) {
  if (!issue) {
    return null;
  }

  return (
    <div data-testid="issue-detail-panel">
      <Card
        size="small"
        title="Замечание верификатора"
        extra={
          <Button size="small" onClick={onClose}>
            Закрыть
          </Button>
        }
      >
        <Space direction="vertical" size="small" style={{ width: '100%' }}>
          <Tag color={issue.severity === 'ERROR' ? 'error' : 'warning'}>
            {ISSUE_SEVERITY_LABELS[issue.severity]}
          </Tag>
          <div>
            <Typography.Text type="secondary">Сообщение</Typography.Text>
            <Typography.Paragraph data-testid="issue-detail-message" style={{ margin: '2px 0 0' }}>
              {issue.message}
            </Typography.Paragraph>
          </div>
          <div>
            <Typography.Text type="secondary">Код правила (ruleId)</Typography.Text>
            <Typography.Paragraph data-testid="issue-detail-rule-id" style={{ margin: '2px 0 0' }}>
              {issue.ruleId}
            </Typography.Paragraph>
          </div>
          <div>
            <Typography.Text type="secondary">Нормативная ссылка (normativeRef)</Typography.Text>
            <Typography.Paragraph
              data-testid="issue-detail-normative-ref"
              style={{ margin: '2px 0 0' }}
            >
              {issue.normativeRef}
            </Typography.Paragraph>
          </div>
          <div>
            <Typography.Text type="secondary">Операция / аппарат</Typography.Text>
            <Typography.Paragraph style={{ margin: '2px 0 0' }}>
              {issue.operationId} / {issue.deviceId}
            </Typography.Paragraph>
          </div>
        </Space>
      </Card>
    </div>
  );
}
