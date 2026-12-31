import { Alert, Button, Card, Input, Space, Typography } from 'antd';
import { problemMessage } from '../../api/client';

interface ApprovalPanelProps {
  editable: boolean;
  hasErrors: boolean;
  hasWarnings: boolean;
  errorCount: number;
  warningCount: number;
  explanation: string;
  onExplanationChange: (value: string) => void;
  onSubmit: () => void;
  isSubmitting: boolean;
  submitError: unknown;
}

export function ApprovalPanel({
  editable,
  hasErrors,
  hasWarnings,
  errorCount,
  warningCount,
  explanation,
  onExplanationChange,
  onSubmit,
  isSubmitting,
  submitError,
}: ApprovalPanelProps) {
  const explanationRequired = hasWarnings && explanation.trim().length === 0;
  const submitDisabled = !editable || hasErrors || explanationRequired || isSubmitting;

  return (
    <Card size="small" title="Отправка на согласование">
      <Space direction="vertical" size="small" style={{ width: '100%' }}>
        {hasErrors && (
          <Alert
            type="error"
            showIcon
            message="Отправка на согласование заблокирована"
            description={`Исправьте замечания ERROR (${errorCount}) и запустите проверку повторно.`}
          />
        )}

        {hasWarnings && (
          <>
            <Alert
              type="warning"
              showIcon
              message="Есть предупреждения верификатора"
              description={`Для отправки на согласование укажите пояснение к предупреждениям (${warningCount}).`}
            />
            <div>
              <Typography.Text>Пояснение к предупреждениям</Typography.Text>
              <Input.TextArea
                aria-label="Пояснение к предупреждениям"
                rows={3}
                value={explanation}
                disabled={!editable || isSubmitting}
                status={explanationRequired ? 'error' : undefined}
                placeholder="Опишите, почему бланк можно отправить с предупреждениями"
                onChange={(event) => onExplanationChange(event.target.value)}
              />
              {explanationRequired && (
                <Typography.Text
                  type="danger"
                  role="alert"
                  data-testid="warning-explanation-required"
                  style={{ display: 'block', marginTop: 4 }}
                >
                  Для отправки бланка с предупреждениями необходимо указать пояснение.
                </Typography.Text>
              )}
            </div>
          </>
        )}

        {submitError !== null && (
          <Alert
            type="error"
            showIcon
            message="Не удалось отправить бланк на согласование"
            description={problemMessage(
              submitError,
              'Проверьте соединение с сервером и повторите попытку.',
            )}
          />
        )}

        <Button type="primary" onClick={onSubmit} loading={isSubmitting} disabled={submitDisabled}>
          Отправить на согласование
        </Button>
      </Space>
    </Card>
  );
}
