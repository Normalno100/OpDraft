import { Alert, Button, Card, Input, Space, Tag, Typography } from 'antd';
import { useState } from 'react';
import { problemMessage } from '../../api/client';
import { BLANK_STATUS_LABELS } from '../dashboard/dashboardConstants';
import type { BlankDto } from '../editor/editorTypes';
import { approveBlank, rejectBlank } from './approvalApi';
import { STUB_SIGNATURE } from './approvalTypes';

interface ApprovalActionsPanelProps {
  blankId: number;
  status: BlankDto['status'];
  canApprove: boolean;
  onCompleted: (updated: BlankDto) => void;
}

export function ApprovalActionsPanel({
  blankId,
  status,
  canApprove,
  onCompleted,
}: ApprovalActionsPanelProps) {
  const [approvalComment, setApprovalComment] = useState('');
  const [rejectionReason, setRejectionReason] = useState('');
  const [isSubmitting, setIsSubmitting] = useState(false);
  const [actionError, setActionError] = useState<unknown>(null);
  const [successMessage, setSuccessMessage] = useState<string | null>(null);

  const onApproval = status === 'ON_APPROVAL';
  const canAct = onApproval && canApprove && !isSubmitting;
  const rejectDisabled = !canAct || rejectionReason.trim().length === 0;

  const handleApprove = async () => {
    if (!canAct) {
      return;
    }
    setIsSubmitting(true);
    setActionError(null);
    setSuccessMessage(null);
    try {
      const updated = await approveBlank(blankId, {
        comment: approvalComment.trim() || null,
        signature: STUB_SIGNATURE,
      });
      setSuccessMessage('Бланк утверждён с ЭП (заглушка)');
      setApprovalComment('');
      onCompleted(updated);
    } catch (error) {
      setActionError(error);
    } finally {
      setIsSubmitting(false);
    }
  };

  const handleReject = async () => {
    if (rejectDisabled) {
      return;
    }
    setIsSubmitting(true);
    setActionError(null);
    setSuccessMessage(null);
    try {
      const updated = await rejectBlank(blankId, {
        reason: rejectionReason.trim(),
      });
      setSuccessMessage('Бланк отклонён, комментарий передан автору');
      setRejectionReason('');
      onCompleted(updated);
    } catch (error) {
      setActionError(error);
    } finally {
      setIsSubmitting(false);
    }
  };

  return (
    <Card size="small" title="Решение согласующего" data-testid="approval-actions">
      <Space direction="vertical" size="small" style={{ width: '100%' }}>
        <Alert
          type="info"
          showIcon
          message="ЭП пока заглушка"
          description="При утверждении передаётся тестовая строка подписи; интеграция с провайдером ЭП будет подключена позже."
        />

        {!onApproval && (
          <Alert
            type="info"
            showIcon
            message="Действия согласования недоступны"
            description={`Бланк находится в статусе «${BLANK_STATUS_LABELS[status]}», а не «На утверждении».`}
          />
        )}

        {onApproval && !canApprove && (
          <Alert
            type="warning"
            showIcon
            message="Недостаточно прав для согласования"
            description="Утверждать и отклонять бланк могут только пользователи с ролью DISPATCHER или ADMIN."
          />
        )}

        {successMessage && (
          <Alert type="success" showIcon message={successMessage} data-testid="approval-success" />
        )}

        {actionError !== null && (
          <Alert
            type="error"
            showIcon
            message="Не удалось выполнить действие согласования"
            description={problemMessage(
              actionError,
              'Проверьте соединение с сервером и повторите попытку.',
            )}
          />
        )}

        <div>
          <Typography.Text>Комментарий утверждающего (необязательно)</Typography.Text>
          <Input.TextArea
            aria-label="Комментарий утверждающего"
            rows={2}
            value={approvalComment}
            disabled={!canAct}
            onChange={(event) => setApprovalComment(event.target.value)}
            placeholder="Например: Согласовано после проверки схемы"
          />
        </div>

        <Button
          type="primary"
          onClick={() => void handleApprove()}
          loading={isSubmitting}
          disabled={!canAct}
        >
          Утвердить с ЭП
        </Button>

        <div>
          <Typography.Text>Причина отклонения</Typography.Text>
          <Input.TextArea
            aria-label="Причина отклонения"
            rows={2}
            value={rejectionReason}
            disabled={!canAct}
            onChange={(event) => setRejectionReason(event.target.value)}
            placeholder="Опишите, что нужно исправить в бланке"
          />
        </div>

        <Space wrap size="small">
          <Button danger onClick={() => void handleReject()} disabled={rejectDisabled}>
            Отклонить с комментарием
          </Button>
          {onApproval && canApprove && rejectionReason.trim().length === 0 && (
            <Tag color="default">Для отклонения укажите комментарий</Tag>
          )}
        </Space>
      </Space>
    </Card>
  );
}
