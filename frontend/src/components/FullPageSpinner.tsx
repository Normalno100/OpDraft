import { Flex, Spin, Typography } from 'antd';

interface FullPageSpinnerProps {
  tip?: string;
}

export function FullPageSpinner({ tip = 'Загрузка…' }: FullPageSpinnerProps) {
  return (
    <Flex
      vertical
      align="center"
      justify="center"
      gap={16}
      style={{ minHeight: '100vh', width: '100%' }}
    >
      <Spin size="large" />
      <Typography.Text type="secondary">{tip}</Typography.Text>
    </Flex>
  );
}
