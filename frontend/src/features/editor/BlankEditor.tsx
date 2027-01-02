import {
  ArrowDownOutlined,
  ArrowLeftOutlined,
  ArrowUpOutlined,
  DeleteOutlined,
  PlusOutlined,
  RedoOutlined,
  SaveOutlined,
  UndoOutlined,
} from '@ant-design/icons';
import { useQueryClient } from '@tanstack/react-query';
import { Alert, Button, Card, Col, Row, Space, Tag, Typography } from 'antd';
import { useCallback, useEffect, useMemo, useState, type KeyboardEvent } from 'react';
import { Link } from 'react-router-dom';
import { problemMessage } from '../../api/client';
import { BlankStatusTag } from '../dashboard/BlankStatusTag';
import { ApprovalPanel } from './ApprovalPanel';
import { GuardrailPanel } from './GuardrailPanel';
import { IssueDetailPanel } from './IssueDetailPanel';
import { OperationEditorPanel } from './OperationEditorPanel';
import { OperationTree } from './OperationTree';
import { SaveStatusIndicator } from './SaveStatusIndicator';
import { VerificationReportPanel } from './VerificationReportPanel';
import { getBlankById, saveBlankOperations, submitBlank, verifyBlank } from './blankApi';
import {
  DEFAULT_OPERATION_GROUP,
  createEditorOperation,
  groupIssuesByOperation,
  isEditableStatus,
  toEditorOperation,
  type BlankDto,
  type EditorOperation,
  type VerificationIssue,
  type VerificationReport,
} from './editorTypes';
import { useAutoSave } from './useAutoSave';
import { useOperationHistory } from './useOperationHistory';

interface BlankEditorProps {
  blank: BlankDto;
}

export function BlankEditor({ blank }: BlankEditorProps) {
  const queryClient = useQueryClient();
  const initialOperations = useMemo(
    () => blank.operations.map(toEditorOperation),
    [blank.operations],
  );
  const history = useOperationHistory(initialOperations);
  const { operations } = history;
  const [selectedId, setSelectedId] = useState<string | null>(initialOperations[0]?.id ?? null);
  const [status, setStatus] = useState<BlankDto['status']>(blank.status);
  const [version, setVersion] = useState(blank.version);
  const [report, setReport] = useState<VerificationReport | null>(blank.verification ?? null);
  const [selectedIssue, setSelectedIssue] = useState<VerificationIssue | null>(null);
  const [explanation, setExplanation] = useState('');
  const [isVerifying, setIsVerifying] = useState(false);
  const [verifyError, setVerifyError] = useState<unknown>(null);
  const [isSubmitting, setIsSubmitting] = useState(false);
  const [submitError, setSubmitError] = useState<unknown>(null);
  const editable = isEditableStatus(status);

  const save = useCallback(
    (input: { version: number; operations: EditorOperation[] }) =>
      saveBlankOperations(blank.id, input.version, input.operations),
    [blank.id],
  );

  const autoSave = useAutoSave({
    enabled: editable,
    operations,
    version,
    save,
    onSaved: (saved) => {
      setVersion(saved.version);
      setStatus(saved.status);
      setReport(saved.verification ?? null);
      setSelectedIssue(null);
      queryClient.setQueryData(['blank', blank.id], saved);
    },
  });

  useEffect(() => {
    if (selectedId && operations.some((operation) => operation.id === selectedId)) {
      return;
    }
    setSelectedId(operations[0]?.id ?? null);
  }, [operations, selectedId]);

  const selectedOperation = operations.find((operation) => operation.id === selectedId) ?? null;
  const selectedNumber = selectedOperation
    ? operations.findIndex((operation) => operation.id === selectedOperation.id) + 1
    : 0;

  const issues = useMemo(() => report?.issues ?? [], [report]);
  const issuesByOperation = useMemo(() => groupIssuesByOperation(issues), [issues]);
  const errorCount = useMemo(
    () => issues.filter((issue) => issue.severity === 'ERROR').length,
    [issues],
  );
  const warningCount = useMemo(
    () => issues.filter((issue) => issue.severity === 'WARNING').length,
    [issues],
  );
  const hasErrors = errorCount > 0;
  const hasWarnings = warningCount > 0;

  const handleAdd = useCallback(() => {
    if (!editable) {
      return;
    }
    const base =
      operations.find((operation) => operation.id === selectedId) ??
      operations[operations.length - 1];
    const newOperation = createEditorOperation(
      new Set(operations.map((operation) => operation.id)),
      base?.groupName ?? DEFAULT_OPERATION_GROUP,
    );
    history.addOperation(newOperation, base?.id);
    setSelectedId(newOperation.id);
  }, [editable, history, operations, selectedId]);

  const handleDelete = useCallback(
    (id: string) => {
      if (!editable) {
        return;
      }
      const index = operations.findIndex((operation) => operation.id === id);
      if (index < 0) {
        return;
      }
      const nextSelected = operations[index + 1] ?? operations[index - 1] ?? null;
      history.deleteOperation(id);
      setSelectedId(nextSelected?.id ?? null);
    },
    [editable, history, operations],
  );

  const handleMove = useCallback(
    (id: string, delta: -1 | 1) => {
      if (!editable) {
        return;
      }
      history.moveOperation(id, delta);
    },
    [editable, history],
  );

  const handleKeyDown = (event: KeyboardEvent<HTMLDivElement>) => {
    const target = event.target as HTMLElement | null;
    if (
      target &&
      (target.tagName === 'INPUT' ||
        target.tagName === 'TEXTAREA' ||
        target.tagName === 'SELECT' ||
        target.isContentEditable)
    ) {
      return;
    }
    if (!editable) {
      return;
    }
    const key = event.key.toLowerCase();
    if ((event.ctrlKey || event.metaKey) && key === 'z') {
      event.preventDefault();
      if (event.shiftKey) {
        history.redo();
      } else {
        history.undo();
      }
      return;
    }
    if ((event.ctrlKey || event.metaKey) && key === 'y') {
      event.preventDefault();
      history.redo();
      return;
    }
    if (event.key === 'Insert') {
      event.preventDefault();
      handleAdd();
      return;
    }
    if ((event.key === 'Delete' || event.key === 'Backspace') && selectedId) {
      event.preventDefault();
      handleDelete(selectedId);
      return;
    }
    if (event.altKey && event.key === 'ArrowUp' && selectedId) {
      event.preventDefault();
      handleMove(selectedId, -1);
      return;
    }
    if (event.altKey && event.key === 'ArrowDown' && selectedId) {
      event.preventDefault();
      handleMove(selectedId, 1);
    }
  };

  const refreshBlankMetadata = useCallback(async () => {
    const fresh = await getBlankById(blank.id);
    setStatus(fresh.status);
    setVersion(fresh.version);
    queryClient.setQueryData(['blank', blank.id], fresh);
    return fresh;
  }, [blank.id, queryClient]);

  const handleVerify = useCallback(async () => {
    if (!editable || isVerifying) {
      return;
    }
    setIsVerifying(true);
    setVerifyError(null);
    try {
      if (autoSave.isDirty) {
        const savedOk = await autoSave.saveNow();
        if (!savedOk) {
          return;
        }
      }
      const nextReport = await verifyBlank(blank.id);
      setReport(nextReport);
      setSelectedIssue(null);
      const fresh = await refreshBlankMetadata();
      if (fresh.verification) {
        setReport(fresh.verification);
      }
    } catch (error) {
      setVerifyError(error);
    } finally {
      setIsVerifying(false);
    }
  }, [autoSave, blank.id, editable, isVerifying, refreshBlankMetadata]);

  const handleSubmit = useCallback(async () => {
    if (!editable || isSubmitting || isVerifying || hasErrors) {
      return;
    }
    if (hasWarnings && !explanation.trim()) {
      return;
    }
    setIsSubmitting(true);
    setSubmitError(null);
    try {
      if (autoSave.isDirty) {
        const savedOk = await autoSave.saveNow();
        if (!savedOk) {
          return;
        }
      }
      const freshReport = await verifyBlank(blank.id);
      setReport(freshReport);
      setSelectedIssue(null);
      await refreshBlankMetadata();

      if (freshReport.issues.some((issue) => issue.severity === 'ERROR')) {
        setSubmitError(
          new Error(
            'Бланк содержит замечания ERROR. Исправьте операции и отправьте бланк повторно.',
          ),
        );
        return;
      }
      if (freshReport.issues.some((issue) => issue.severity === 'WARNING') && !explanation.trim()) {
        return;
      }
      const submitted = await submitBlank(blank.id, explanation);
      setStatus(submitted.status);
      setVersion(submitted.version);
      setReport(submitted.verification ?? freshReport);
      setExplanation('');
      setSelectedIssue(null);
      queryClient.setQueryData(['blank', blank.id], submitted);
    } catch (error) {
      setSubmitError(error);
    } finally {
      setIsSubmitting(false);
    }
  }, [
    autoSave,
    blank.id,
    editable,
    explanation,
    hasErrors,
    hasWarnings,
    isSubmitting,
    isVerifying,
    queryClient,
    refreshBlankMetadata,
  ]);

  const handleSelectOperation = useCallback(
    (id: string) => {
      setSelectedId(id);
      const operationIssues = issuesByOperation.get(id);
      if (operationIssues && operationIssues.length > 0) {
        setSelectedIssue(operationIssues[0]);
      } else {
        setSelectedIssue(null);
      }
    },
    [issuesByOperation],
  );

  return (
    <div onKeyDown={handleKeyDown}>
      <Space direction="vertical" size="large" style={{ width: '100%' }}>
        <Space wrap align="center" size="middle">
          <Link to="/">
            <Button icon={<ArrowLeftOutlined />}>К дашборду</Button>
          </Link>
          <Typography.Title level={2} style={{ margin: 0 }}>
            Редактор бланка №{blank.id}
          </Typography.Title>
          <BlankStatusTag status={status} />
          <Tag>Версия {version}</Tag>
          <SaveStatusIndicator status={autoSave.status} lastSavedAt={autoSave.lastSavedAt} />
          <Link to={`/blanks/${blank.id}/approval`}>
            <Button>Согласование</Button>
          </Link>
        </Space>

        {!editable && (
          <Alert
            type="info"
            showIcon
            message="Редактор доступен только для чтения"
            description={`Бланк в статусе «${status}» нельзя редактировать.`}
          />
        )}

        {blank.requiresManualEdit && (
          <Alert
            type="warning"
            showIcon
            data-testid="blank-manual-edit-alert"
            message="Черновик ИИ требует ручной правки"
            description="Проверьте замечания guardrails и исправьте операции перед отправкой на согласование."
          />
        )}

        {autoSave.status === 'conflict' && (
          <Alert
            type="error"
            showIcon
            message="Конфликт версий"
            description="Бланк уже изменён другим пользователем. Обновите страницу, чтобы загрузить актуальную версию."
          />
        )}

        {autoSave.status === 'error' && (
          <Alert
            type="error"
            showIcon
            message="Не удалось сохранить бланк"
            description={problemMessage(
              autoSave.error,
              'Проверьте соединение с сервером. Изменения останутся в редакторе до следующей попытки.',
            )}
            action={
              <Button size="small" onClick={() => void autoSave.saveNow()}>
                Повторить
              </Button>
            }
          />
        )}

        <Card size="small">
          <Space wrap size="small">
            <Button type="primary" icon={<PlusOutlined />} onClick={handleAdd} disabled={!editable}>
              Добавить операцию
            </Button>
            <Button
              icon={<DeleteOutlined />}
              onClick={() => selectedId && handleDelete(selectedId)}
              disabled={!editable || !selectedOperation}
            >
              Удалить
            </Button>
            <Button
              icon={<ArrowUpOutlined />}
              onClick={() => selectedId && handleMove(selectedId, -1)}
              disabled={!editable || !selectedOperation}
            >
              Выше
            </Button>
            <Button
              icon={<ArrowDownOutlined />}
              onClick={() => selectedId && handleMove(selectedId, 1)}
              disabled={!editable || !selectedOperation}
            >
              Ниже
            </Button>
            <Button
              icon={<UndoOutlined />}
              onClick={history.undo}
              disabled={!editable || !history.canUndo}
            >
              Отменить
            </Button>
            <Button
              icon={<RedoOutlined />}
              onClick={history.redo}
              disabled={!editable || !history.canRedo}
            >
              Повторить
            </Button>
            <Button
              icon={<SaveOutlined />}
              onClick={() => void autoSave.saveNow()}
              disabled={!editable || !autoSave.isDirty}
            >
              Сохранить
            </Button>
          </Space>
          <Typography.Paragraph type="secondary" style={{ margin: '8px 0 0' }}>
            Клавиши: Insert — добавить операцию, Delete — удалить, Alt+↑/↓ — сдвинуть, Ctrl+Z —
            отменить, Ctrl+Y / Ctrl+Shift+Z — повторить. Автосохранение каждые 15 секунд и при уходе
            со страницы.
          </Typography.Paragraph>
        </Card>

        <ApprovalPanel
          editable={editable}
          hasErrors={hasErrors}
          hasWarnings={hasWarnings}
          errorCount={errorCount}
          warningCount={warningCount}
          explanation={explanation}
          onExplanationChange={setExplanation}
          onSubmit={() => void handleSubmit()}
          isSubmitting={isSubmitting}
          submitError={submitError}
        />

        <Row gutter={[16, 16]}>
          <Col xs={24} xl={15}>
            <Card size="small" title="Дерево операций">
              <OperationTree
                operations={operations}
                selectedId={selectedId}
                onSelect={handleSelectOperation}
                issuesByOperation={issuesByOperation}
              />
            </Card>
          </Col>
          <Col xs={24} xl={9}>
            <Space direction="vertical" size="middle" style={{ width: '100%' }}>
              <OperationEditorPanel
                operation={selectedOperation}
                readOnly={!editable}
                onChange={(patch) => {
                  if (selectedId) {
                    history.updateOperation(selectedId, patch);
                  }
                }}
              />
              {selectedOperation && (
                <Typography.Text type="secondary">
                  Выбрана операция №{selectedNumber}
                </Typography.Text>
              )}
              <IssueDetailPanel issue={selectedIssue} onClose={() => setSelectedIssue(null)} />
              <GuardrailPanel guardrail={blank.guardrail} />
              <VerificationReportPanel
                report={report}
                isVerifying={isVerifying}
                verifyError={verifyError}
                canVerify={editable}
                onVerify={() => void handleVerify()}
                onSelectIssue={setSelectedIssue}
              />
            </Space>
          </Col>
        </Row>
      </Space>
    </div>
  );
}
