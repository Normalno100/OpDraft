import { ArrowLeftOutlined, EditOutlined } from '@ant-design/icons';
import { useQueryClient } from '@tanstack/react-query';
import { Alert, Button, Card, Col, Row, Skeleton, Space, Tag, Typography } from 'antd';
import { useMemo, useState } from 'react';
import { Link, useParams } from 'react-router-dom';
import { problemMessage } from '../api/client';
import { ApprovalActionsPanel } from '../features/approval/ApprovalActionsPanel';
import { ChangeSummary } from '../features/approval/ChangeSummary';
import { StatusHistoryTimeline } from '../features/approval/StatusHistoryTimeline';
import { VerificationHistoryPanel } from '../features/approval/VerificationHistoryPanel';
import { useBlankHistory } from '../features/approval/useBlankHistory';
import { BlankStatusTag } from '../features/dashboard/BlankStatusTag';
import { IssueDetailPanel } from '../features/editor/IssueDetailPanel';
import { OperationTree } from '../features/editor/OperationTree';
import {
  groupIssuesByOperation,
  toEditorOperation,
  type BlankDto,
  type VerificationIssue,
} from '../features/editor/editorTypes';
import { useBlank } from '../features/editor/useBlank';
import { useAuthStore } from '../stores/authStore';

interface ApprovalContentProps {
  blank: BlankDto;
  canApprove: boolean;
}

function ApprovalContent({ blank, canApprove }: ApprovalContentProps) {
  const queryClient = useQueryClient();
  const [selectedId, setSelectedId] = useState<string | null>(blank.operations[0]?.id ?? null);
  const [selectedIssue, setSelectedIssue] = useState<VerificationIssue | null>(null);
  const historyQuery = useBlankHistory(blank.id);

  const operations = useMemo(() => blank.operations.map(toEditorOperation), [blank.operations]);
  const issuesByOperation = useMemo(
    () => groupIssuesByOperation(blank.verification?.issues ?? []),
    [blank.verification],
  );

  const handleSelectOperation = (id: string) => {
    setSelectedId(id);
    const operationIssues = issuesByOperation.get(id);
    setSelectedIssue(operationIssues?.[0] ?? null);
  };

  const handleCompleted = (updated: BlankDto) => {
    queryClient.setQueryData(['blank', blank.id], updated);
    void queryClient.invalidateQueries({ queryKey: ['blank-history', blank.id] });
  };

  return (
    <Space direction="vertical" size="large" style={{ width: '100%' }}>
      <Space wrap align="center" size="middle">
        <Link to="/">
          <Button icon={<ArrowLeftOutlined />}>К дашборду</Button>
        </Link>
        <Typography.Title level={2} style={{ margin: 0 }}>
          Согласование бланка №{blank.id}
        </Typography.Title>
        <BlankStatusTag status={blank.status} />
        <Tag>Версия {blank.version}</Tag>
        <Link to={`/blanks/${blank.id}`}>
          <Button icon={<EditOutlined />}>Открыть редактор</Button>
        </Link>
      </Space>

      <Alert
        type="info"
        showIcon
        message="Режим чтения"
        description="На странице согласования операции бланка доступны только для просмотра."
      />

      <Row gutter={[16, 16]}>
        <Col xs={24} xl={15}>
          <Space direction="vertical" size="large" style={{ width: '100%' }}>
            <ChangeSummary blank={blank} />

            <Card size="small" title="Операции бланка">
              <OperationTree
                operations={operations}
                selectedId={selectedId}
                onSelect={handleSelectOperation}
                issuesByOperation={issuesByOperation}
              />
            </Card>

            <IssueDetailPanel issue={selectedIssue} onClose={() => setSelectedIssue(null)} />
          </Space>
        </Col>

        <Col xs={24} xl={9}>
          <Space direction="vertical" size="large" style={{ width: '100%' }}>
            <ApprovalActionsPanel
              blankId={blank.id}
              status={blank.status}
              canApprove={canApprove}
              onCompleted={handleCompleted}
            />
            <VerificationHistoryPanel
              items={historyQuery.data?.verificationHistory ?? []}
              isPending={historyQuery.isPending}
              isError={historyQuery.isError}
              error={historyQuery.error}
              onRetry={() => void historyQuery.refetch()}
            />
            <StatusHistoryTimeline
              items={historyQuery.data?.statusHistory ?? []}
              isPending={historyQuery.isPending}
              isError={historyQuery.isError}
              error={historyQuery.error}
              onRetry={() => void historyQuery.refetch()}
            />
          </Space>
        </Col>
      </Row>
    </Space>
  );
}

export function ApprovalPage() {
  const params = useParams<{ blankId: string }>();
  const rawId = params.blankId ?? '';
  const blankId = /^\d+$/.test(rawId) ? Number(rawId) : null;
  const blankQuery = useBlank(blankId);
  const roles = useAuthStore((state) => state.roles);
  const canApprove = roles.includes('DISPATCHER') || roles.includes('ADMIN');

  if (blankId === null) {
    return (
      <Alert
        type="error"
        showIcon
        message="Некорректный идентификатор бланка"
        description="Проверьте адрес страницы и вернитесь к списку бланков."
        action={
          <Link to="/">
            <Button size="small">К дашборду</Button>
          </Link>
        }
      />
    );
  }

  if (blankQuery.isPending) {
    return (
      <div role="status">
        <Space direction="vertical" style={{ width: '100%' }}>
          <Skeleton active paragraph={{ rows: 6 }} />
        </Space>
      </div>
    );
  }

  if (blankQuery.isError) {
    return (
      <Alert
        type="error"
        showIcon
        message="Не удалось загрузить бланк"
        description={problemMessage(
          blankQuery.error,
          'Проверьте соединение с сервером и попробуйте ещё раз.',
        )}
        action={
          <Space>
            <Button size="small" onClick={() => void blankQuery.refetch()}>
              Повторить
            </Button>
            <Link to="/">
              <Button size="small">К дашборду</Button>
            </Link>
          </Space>
        }
      />
    );
  }

  return (
    <ApprovalContent key={blankQuery.data.id} blank={blankQuery.data} canApprove={canApprove} />
  );
}
