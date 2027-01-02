import { Alert, Card, Space, Tag, Typography } from 'antd';
import {
  GUARDRAIL_ISSUE_TYPE_LABELS,
  ISSUE_SEVERITY_LABELS,
  type GuardrailResult,
} from './editorTypes';

interface GuardrailPanelProps {
  guardrail: GuardrailResult | null | undefined;
}

export function GuardrailPanel({ guardrail }: GuardrailPanelProps) {
  if (!guardrail) {
    return null;
  }
  const issues = guardrail.issues ?? [];
  const ambiguousEntities = guardrail.ambiguousEntities ?? [];
  const confidence =
    typeof guardrail.confidence === 'number' ? `${Math.round(guardrail.confidence * 100)}%` : null;

  return (
    <Card size="small" title="Проверка черновика ИИ" data-testid="guardrail-panel">
      <Space direction="vertical" size="middle" style={{ width: '100%' }}>
        {guardrail.requiresManualEdit && (
          <Alert
            type="warning"
            showIcon
            data-testid="guardrail-manual-edit"
            message="Черновик требует ручной правки"
            description="Скорректируйте операции с учётом замечаний guardrails перед отправкой на согласование."
          />
        )}

        <Space wrap size="small">
          <Tag color={guardrail.accepted ? 'success' : 'error'} data-testid="guardrail-accepted">
            {guardrail.accepted ? 'Проверка пройдена' : 'Черновик отклонён'}
          </Tag>
          {confidence !== null && (
            <Tag data-testid="guardrail-confidence">Уверенность ИИ: {confidence}</Tag>
          )}
        </Space>

        <div>
          <Typography.Text strong>Замечания guardrails</Typography.Text>
          {issues.length === 0 ? (
            <Typography.Paragraph type="secondary" style={{ margin: '4px 0 0' }}>
              Замечаний нет.
            </Typography.Paragraph>
          ) : (
            <ul
              aria-label="Замечания guardrails"
              style={{ listStyle: 'none', padding: 0, margin: '6px 0 0' }}
            >
              {issues.map((issue, index) => (
                <li
                  key={`${issue.ruleId}-${issue.operationId ?? 'blank'}-${index}`}
                  data-testid={`guardrail-issue-${index}`}
                  style={{
                    padding: '8px 10px',
                    marginBottom: 6,
                    border: issue.severity === 'ERROR' ? '1px solid #ffa39e' : '1px solid #ffe58f',
                    background: issue.severity === 'ERROR' ? '#fff1f0' : '#fffbe6',
                    borderRadius: 6,
                  }}
                >
                  <Space direction="vertical" size={2} style={{ width: '100%' }}>
                    <Space wrap size="small">
                      <Tag color={issue.severity === 'ERROR' ? 'error' : 'warning'}>
                        {ISSUE_SEVERITY_LABELS[issue.severity]}
                      </Tag>
                      <Typography.Text type="secondary">
                        {GUARDRAIL_ISSUE_TYPE_LABELS[issue.type]}
                      </Typography.Text>
                    </Space>
                    <Typography.Text>{issue.message}</Typography.Text>
                    <Typography.Text type="secondary">Правило: {issue.ruleId}</Typography.Text>
                    <Typography.Text type="secondary">
                      Норматив: {issue.normativeRef}
                    </Typography.Text>
                    {(issue.operationId || issue.deviceId) && (
                      <Typography.Text type="secondary">
                        {issue.operationId ? `Операция: ${issue.operationId}` : ''}
                        {issue.operationId && issue.deviceId ? ' · ' : ''}
                        {issue.deviceId ? `Аппарат: ${issue.deviceId}` : ''}
                      </Typography.Text>
                    )}
                  </Space>
                </li>
              ))}
            </ul>
          )}
        </div>

        {ambiguousEntities.length > 0 && (
          <div>
            <Typography.Text strong>Неоднозначные сущности</Typography.Text>
            <ul
              aria-label="Неоднозначные сущности"
              style={{ listStyle: 'none', padding: 0, margin: '6px 0 0' }}
            >
              {ambiguousEntities.map((entity, index) => (
                <li key={`${entity.text}-${index}`} data-testid={`guardrail-ambiguous-${index}`}>
                  <Space direction="vertical" size={2}>
                    <Typography.Text strong>{entity.text}</Typography.Text>
                    <Typography.Text>{entity.reason}</Typography.Text>
                    {entity.operationId && (
                      <Typography.Text type="secondary">
                        Операция: {entity.operationId}
                      </Typography.Text>
                    )}
                  </Space>
                </li>
              ))}
            </ul>
          </div>
        )}
      </Space>
    </Card>
  );
}
