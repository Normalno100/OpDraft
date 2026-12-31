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
import { OperationEditorPanel } from './OperationEditorPanel';
import { OperationTree } from './OperationTree';
import { SaveStatusIndicator } from './SaveStatusIndicator';
import { saveBlankOperations } from './blankApi';
import {
  DEFAULT_OPERATION_GROUP,
  createEditorOperation,
  isEditableStatus,
  toEditorOperation,
  type BlankDto,
  type EditorOperation,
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
  const [version, setVersion] = useState(blank.version);
  const editable = isEditableStatus(blank.status);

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
          <BlankStatusTag status={blank.status} />
          <Tag>Версия {version}</Tag>
          <SaveStatusIndicator status={autoSave.status} lastSavedAt={autoSave.lastSavedAt} />
        </Space>

        {!editable && (
          <Alert
            type="info"
            showIcon
            message="Редактор доступен только для чтения"
            description={`Бланк в статусе «${blank.status}» нельзя редактировать.`}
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

        <Row gutter={[16, 16]}>
          <Col xs={24} xl={15}>
            <Card size="small" title="Дерево операций">
              <OperationTree
                operations={operations}
                selectedId={selectedId}
                onSelect={setSelectedId}
              />
            </Card>
          </Col>
          <Col xs={24} xl={9}>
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
              <Typography.Text type="secondary" style={{ display: 'block', marginTop: 8 }}>
                Выбрана операция №{selectedNumber}
              </Typography.Text>
            )}
          </Col>
        </Row>
      </Space>
    </div>
  );
}
