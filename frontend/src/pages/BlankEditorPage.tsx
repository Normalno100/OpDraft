import { Alert, Button, Skeleton, Space } from 'antd';
import { Link, useParams } from 'react-router-dom';
import { problemMessage } from '../api/client';
import { BlankEditor } from '../features/editor/BlankEditor';
import { useBlank } from '../features/editor/useBlank';

export function BlankEditorPage() {
  const params = useParams<{ blankId: string }>();
  const rawId = params.blankId ?? '';
  const blankId = /^\d+$/.test(rawId) ? Number(rawId) : null;
  const blankQuery = useBlank(blankId);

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

  return <BlankEditor key={blankQuery.data.id} blank={blankQuery.data} />;
}
